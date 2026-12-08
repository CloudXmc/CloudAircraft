package com.cloudxmc.cloudaircraft.config;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/** 启动/重载时构建不可变配置快照；事件不裸读 getConfig。 */
public final class Settings {
  private final JavaPlugin plugin;
  private volatile Map<String, AircraftType> types = Map.of();
  private volatile Map<String, String> original = Map.of();
  private volatile Map<String, OriginalGuiLayout> layouts = Map.of();
  private final OriginalAircraftRegistry originalAircraft = new OriginalAircraftRegistry();
  private volatile YamlConfiguration originalConfig;
  private volatile YamlConfiguration config, messages, menus, recipes;

  public Settings(JavaPlugin p) {
    plugin = p;
  }

  public synchronized void reload() {
    for (String name : List.of("config.yml", "messages.yml", "menus.yml", "recipes.yml", "original.yml"))
      if (!new File(plugin.getDataFolder(), name).exists()) plugin.saveResource(name, false);
    var c = YamlConfiguration.loadConfiguration(new File(plugin.getDataFolder(), "config.yml"));
    var m = YamlConfiguration.loadConfiguration(new File(plugin.getDataFolder(), "messages.yml"));
    try (var reader = new java.io.InputStreamReader(plugin.getResource("messages.yml"), StandardCharsets.UTF_8)) {
      m.setDefaults(YamlConfiguration.loadConfiguration(reader));
    } catch (IOException e) { throw new IllegalArgumentException("messages.yml", e); }
    var o = YamlConfiguration.loadConfiguration(new File(plugin.getDataFolder(), "original.yml"));
    var u = YamlConfiguration.loadConfiguration(new File(plugin.getDataFolder(), "menus.yml"));
    for (String locale : List.of("zh_cn", "en_us")) {
      String path = "lang/" + locale + ".json";
      if (!new File(plugin.getDataFolder(), path).exists()) plugin.saveResource(path, false);
    }
    String locale = c.getString("language", "zh_cn");
    if (!Set.of("zh_cn", "en_us").contains(locale)) throw new IllegalArgumentException("language");
    Map<String, String> translations;
    Map<String, OriginalGuiLayout> guiLayouts;
    try {
      translations =
          new Gson()
              .fromJson(
                  Files.readString(
                      new File(plugin.getDataFolder(), "lang/" + locale + ".json").toPath(),
                      StandardCharsets.UTF_8),
                  new TypeToken<Map<String, String>>() {}.getType());
      translations = Map.copyOf(translations);
      try (var stream = plugin.getResource("gui-layouts.json")) {
        if (stream == null) throw new IOException("gui-layouts.json");
        guiLayouts =
            Map.copyOf(
                new Gson()
                    .fromJson(
                        new String(stream.readAllBytes(), StandardCharsets.UTF_8),
                        new TypeToken<Map<String, OriginalGuiLayout>>() {}.getType()));
      }
    } catch (IOException | RuntimeException error) {
      throw new IllegalArgumentException("lang/" + locale + ".json", error);
    }
    var built = new LinkedHashMap<String, AircraftType>();
    var section = c.getConfigurationSection("aircraft");
    if (section == null) throw new IllegalArgumentException("aircraft");
    for (String id : section.getKeys(false)) {
      var s = section.getConfigurationSection(id);
      built.put(
          id,
          new AircraftType(
              id,
              s.getString("name", id),
              s.getString("model", "ca_" + id),
              s.getBoolean("hover"),
              limit(s.getInt("seats", 1), 1, 6),
              limit(s.getInt("cargo", 9), 0, 108),
              positive(s.getDouble("speed", 0.5), 0.1, 1.5),
              positive(s.getDouble("acceleration", 0.008), 0.001, 0.05),
              positive(s.getDouble("turn", 2), 0.1, 6),
              positive(s.getDouble("climb", 0.3), 0.05, 0.8),
              positive(s.getDouble("fuel", 1200), 1, 100000),
              positive(s.getDouble("burn", 0.1), 0, 10),
              positive(s.getDouble("health", 100), 1, 10000),
              positive(s.getDouble("radius", 2), 0.4, 12),
              limit(s.getInt("weapons", 0), 0, 6),
              limit(s.getInt("upgrade-slots", 3), 0, 12),
              limit(s.getInt("banner-slots", 0), 0, 2),
              s.getBoolean("booster"),
              mounts(s.getMapList("weapon-mounts"))));
    }
    var r = YamlConfiguration.loadConfiguration(new File(plugin.getDataFolder(), "recipes.yml"));
    types = Collections.unmodifiableMap(built);
    config = c;
    messages = m;
    menus = u;
    recipes = r;
    original = translations;
    layouts = guiLayouts;
    originalConfig = o;
  }

  private List<Map<String, List<WeaponMount>>> mounts(List<Map<?, ?>> groups) {
    List<Map<String, List<WeaponMount>>> result = new ArrayList<>();
    for (Map<?, ?> group : groups) {
      Map<String, List<WeaponMount>> parsed = new HashMap<>();
      for (var entry : group.entrySet()) {
        List<WeaponMount> positions = new ArrayList<>();
        if (entry.getValue() instanceof List<?> list)
          for (Object value : list)
            if (value instanceof Map<?, ?> m)
              positions.add(
                  new WeaponMount(
                      number(m, "x"),
                      number(m, "y"),
                      number(m, "z"),
                      (float) number(m, "yaw"),
                      (float) number(m, "pitch")));
        parsed.put(entry.getKey().toString(), List.copyOf(positions));
      }
      result.add(Map.copyOf(parsed));
    }
    return List.copyOf(result);
  }

  private double number(Map<?, ?> m, String key) {
    Object v = m.get(key);
    return v instanceof Number n && Double.isFinite(n.doubleValue()) ? n.doubleValue() : 0;
  }

  private static int limit(int v, int a, int b) {
    return Math.max(a, Math.min(b, v));
  }

  private static double positive(double v, double a, double b) {
    return Double.isFinite(v) ? Math.max(a, Math.min(b, v)) : a;
  }

  public Map<String, AircraftType> types() {
    return types;
  }

  public AircraftType type(String id) {
    return types.get(id);
  }

  public Set<String> itemIds() {
    var s = recipes.getConfigurationSection("recipes");
    return s == null ? Set.of() : Set.copyOf(s.getKeys(false));
  }

  public org.bukkit.configuration.ConfigurationSection recipe(String id) {
    return recipes.getConfigurationSection("recipes.cloudaircraft:" + id);
  }

  public String message(String k) {
    // 显式 getString(k,k) 会跳过根配置的 defaults；旧配置缺新增键时应读取 Jar 默认文本。
    String value = messages.getString(k);
    return resolve(value == null ? k : value);
  }

  public String menu(String k) {
    return resolve(menus.getString(k, k));
  }

  public List<String> lore(String k) {
    return menus.getStringList(k).stream().map(this::resolve).toList();
  }

  public String original(String key) {
    return original.getOrDefault(key, key);
  }

  public OriginalGuiLayout layout(String type) {
    return layouts.get(type);
  }

  private String resolve(String value) {
    return value.startsWith("@") ? original(value.substring(1)) : value;
  }

  public int maxActive() {
    return limit(config.getInt("limits.server", 100), 1, 1000);
  }

  public int maxOwned() {
    return limit(config.getInt("limits.player", 8), 1, 100);
  }

  public boolean idleCleanupEnabled() { return config.getBoolean("idle-cleanup.enabled", true); }
  public int idleCleanupDays() { return limit(config.getInt("idle-cleanup.days", 7), 1, 3650); }
  public int idleCleanupInterval() { return limit(config.getInt("idle-cleanup.check-seconds", 300), 10, 86400); }
  public int idleCleanupBatch() { return limit(config.getInt("idle-cleanup.batch-size", 50), 1, 50); }

  public boolean allowed(String world) {
    return !config.getStringList("disabled-worlds").contains(world);
  }

  public int ceiling() {
    return limit(config.getInt("flight.ceiling", 300), 32, 1024);
  }

  public boolean combat() {
    return config.getBoolean("combat.enabled", true);
  }

  public boolean pvp() {
    return config.getBoolean("combat.pvp", false);
  }

  public boolean blockDamage() {
    return config.getBoolean("combat.block-damage", false);
  }

  public int autosave() {
    return limit(config.getInt("autosave-ticks", 100), 20, 1200);
  }

  /** 毫秒配置统一限定边界；0 关闭对应限速，不影响飞行输入。 */
  public int commandInterval() { return rate("command-ms", 300); }
  public int operationInterval() { return rate("operation-ms", 200); }
  public int messageInterval() { return rate("message-ms", 300); }
  public int actionBarInterval() { return rate("actionbar-ms", 1000); }
  public int duplicateInterval() { return rate("duplicate-message-ms", 1500); }
  private int rate(String key, int fallback) {
    return limit(config.getInt("rate-limits." + key, fallback), 0, 60000);
  }

  public int fuelValue(String material) {
    String key = "fuel-list." + material.toLowerCase(Locale.ROOT);
    if (originalConfig.contains(key)) return limit(originalConfig.getInt(key), 0, 100000);
    org.bukkit.Material value = org.bukkit.Material.matchMaterial(material);
    return value != null && originalConfig.getBoolean("accept-vanilla-fuel", true)
        ? VanillaFuelValues.ticks(value) : 0;
  }

  public AircraftProperties properties(String id, Map<String, Integer> upgrades) {
    return originalAircraft.properties(id, upgrades);
  }
  public float fuelConsumption() { return originalNumber("fuel-consumption", 1); }
  public boolean burnCreative() { return originalConfig.getBoolean("burn-fuel-in-creative", false); }
  public float clearWind() { return originalNumber("wind-clear-weather", 1); }
  public float rainWind() { return originalNumber("wind-rain-weather", 3); }
  public float thunderWind() { return originalNumber("wind-thunder-weather", 3); }
  private float originalNumber(String key, double fallback) {
    return (float) positive(originalConfig.getDouble(key, fallback), 0, 100);
  }
}
