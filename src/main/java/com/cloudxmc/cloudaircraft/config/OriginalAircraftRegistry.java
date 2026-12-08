package com.cloudxmc.cloudaircraft.config;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** 从随包保存的原版文件加载；原数值不经过旧版 speed/turn/burn 的二次调参。 */
public final class OriginalAircraftRegistry {
  private final Map<String, Float> defaults;
  private final Map<String, JsonObject> types;
  private final Map<String, Map<String, Float>> upgrades;
  private static final Map<String, String> UPGRADE_IDS = Map.ofEntries(
      Map.entry("propeller", "enhanced_propeller"), Map.entry("economy", "eco_engine"),
      Map.entry("engine", "nether_engine"), Map.entry("tank", "steel_boiler"),
      Map.entry("gears", "industrial_gears"), Map.entry("pipes", "sturdy_pipes"),
      Map.entry("gyro", "gyroscope"), Map.entry("hud", "gyroscope_hud"),
      Map.entry("dials", "gyroscope_dials"), Map.entry("armor", "hull_reinforcement"),
      Map.entry("landing", "improved_landing_gear"));

  public OriginalAircraftRegistry() {
    defaults = numbers(read("vehicle-stat-defaults.json"));
    Map<String, JsonObject> loaded = new HashMap<>();
    for (String id : List.of("biplane", "bamboo_hopper", "airship", "cargo_airship", "warship", "gyrodyne", "quadrocopter"))
      loaded.put(id, read("aircraft/" + id + ".json"));
    types = Map.copyOf(loaded);
    Map<String, Map<String, Float>> changes = new HashMap<>();
    UPGRADE_IDS.forEach((key, id) -> changes.put(key, numbers(read("aircraft_upgrades/" + id + ".json"))));
    upgrades = Map.copyOf(changes);
  }

  private static JsonObject read(String path) {
    try (InputStream in = OriginalAircraftRegistry.class.getResourceAsStream("/original/" + path)) {
      if (in == null) throw new IOException(path);
      return new Gson().fromJson(new String(in.readAllBytes(), StandardCharsets.UTF_8), JsonObject.class);
    } catch (IOException e) { throw new IllegalStateException("original/" + path, e); }
  }

  private static Map<String, Float> numbers(JsonObject json) {
    Map<String, Float> result = new TreeMap<>();
    json.entrySet().forEach(e -> result.put(e.getKey(), e.getValue().getAsFloat()));
    return Map.copyOf(result);
  }

  public AircraftProperties properties(String id, Map<String, Integer> installed) {
    JsonObject type = Objects.requireNonNull(types.get(id), id);
    Map<String, Float> base = new HashMap<>(defaults);
    base.putAll(numbers(type.getAsJsonObject("properties")));
    Map<String, Float> result = new HashMap<>();
    for (var entry : base.entrySet()) {
      float multiplier = 1;
      // 原版 InventoryVehicleEntity.getTotalUpgrade：负值逐份相乘，正值最后累加。
      for (int pass = 0; pass < 2; pass++)
        for (var upgrade : new TreeMap<>(installed).entrySet()) {
          float change = upgrades.getOrDefault(upgrade.getKey(), Map.of()).getOrDefault(entry.getKey(), 0f);
          for (int n = 0; n < upgrade.getValue(); n++) {
            if (change < 0 && pass == 0) multiplier *= change + 1;
            else if (change > 0 && pass == 1) multiplier += change;
          }
        }
      multiplier = Math.max(0, multiplier);
      boolean additive = entry.getKey().equals("stabilizer") || entry.getKey().equals("fireResistance");
      result.put(entry.getKey(), additive ? entry.getValue() + multiplier - 1 : entry.getValue() * multiplier);
    }
    int boilers = 0;
    for (var slot : type.getAsJsonArray("inventorySlots"))
      if (slot.getAsJsonObject().get("type").getAsString().equals("boiler")) boilers++;
    float engineSteps = id.equals("warship") ? 100 : id.equals("airship") || id.equals("cargo_airship") ? 50 : 20;
    return new AircraftProperties(id, result, boilers, id.equals("quadrocopter") ? 5 : 10, engineSteps);
  }
}
