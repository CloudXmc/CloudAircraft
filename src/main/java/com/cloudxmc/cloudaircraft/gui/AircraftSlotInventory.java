package com.cloudxmc.cloudaircraft.gui;

import com.cloudxmc.cloudaircraft.config.Settings;
import com.cloudxmc.cloudaircraft.integration.CraftEngineBridge;
import com.cloudxmc.cloudaircraft.manager.MaintenanceService;
import com.cloudxmc.cloudaircraft.storage.PlaneData;
import com.cloudxmc.cloudaircraft.util.ItemCodec;
import java.util.*;
import org.bukkit.inventory.ItemStack;

/** 原机载槽位与不可变存档之间转换；只在玩家/机体共同拥有者中调用。 */
public final class AircraftSlotInventory {
  private static final Set<String> WEAPONS = Set.of("heavy_crossbow", "rotary_cannon", "bomb_bay");
  private final Settings settings;
  private final CraftEngineBridge items;

  public AircraftSlotInventory(Settings settings, CraftEngineBridge items) {
    this.settings = settings;
    this.items = items;
  }

  public Map<String, String> slots(PlaneData data) {
    Map<String, String> result = new HashMap<>(data.slots());
    for (String family : List.of("upgrade", "weapon")) {
      Map<String, Integer> actual = new HashMap<>();
      result.forEach(
          (key, value) -> {
            if (!key.startsWith(family + ":") || value.isEmpty()) return;
            String component = component(ItemCodec.decode(value));
            if (component != null) actual.merge(component, 1, Integer::sum);
          });
      Map<String, Integer> expected = new TreeMap<>();
      MaintenanceService.UPGRADE_KEYS.forEach(
          (id, key) -> {
            int count = data.upgrades().getOrDefault(key, 0);
            if (count > 0 && WEAPONS.contains(id) == family.equals("weapon"))
              expected.put(id, count);
          });
      // 旧存档与旧指令只保存等级，首次展示时还原为槽位；新存档保留放置位置。
      if (!actual.equals(expected)) {
        result.keySet().removeIf(k -> k.startsWith(family + ":"));
        int index = 0;
        for (var entry : expected.entrySet())
          for (int i = 0; i < entry.getValue(); i++)
            result.put(family + ":" + index++, ItemCodec.encode(items.item(entry.getKey())));
      }
    }
    return result;
  }

  private String component(ItemStack stack) {
    String id = stack == null ? null : items.id(stack);
    return id != null && id.startsWith("cloudaircraft:") ? id.substring(14) : null;
  }

  public ItemStack get(PlaneData data, String kind, int index) {
    if (kind.equals("inventory"))
      return index < data.cargo().size() ? ItemCodec.decode(data.cargo().get(index)) : null;
    if (kind.equals("banner")) return ItemCodec.decode(data.banner());
    return ItemCodec.decode(slots(data).getOrDefault(kind + ":" + index, ""));
  }

  public int limit(String kind, ItemStack stack) {
    return Set.of("upgrade", "weapon", "banner").contains(kind) ? 1 : stack.getMaxStackSize();
  }

  public boolean accepts(String kind, ItemStack stack) {
    if (stack == null || stack.getType().isAir()) return true;
    String component = component(stack);
    return switch (kind) {
      case "inventory" -> true;
      case "boiler" -> items.id(stack) == null && settings.fuelValue(stack.getType().name()) > 0;
      case "upgrade", "weapon" ->
          component != null
              && MaintenanceService.UPGRADE_KEYS.containsKey(component)
              && WEAPONS.contains(component) == kind.equals("weapon");
      case "banner" -> stack.getType().name().endsWith("_BANNER");
      case "dye" -> stack.getType().name().endsWith("_DYE");
      case "booster" ->
          stack.getType() == org.bukkit.Material.FIREWORK_ROCKET && items.id(stack) == null;
      default -> false;
    };
  }

  public boolean accepts(PlaneData data, String kind, int index, ItemStack stack) {
    if (!accepts(kind, stack)) return false;
    if (!kind.equals("upgrade") || stack == null || stack.getType().isAir()) return true;
    String id = component(stack);
    // 原版 UpgradeSlot.mayPlace：同一种升级件不能放入第二个槽位。
    for (var entry : slots(data).entrySet())
      if (entry.getKey().startsWith("upgrade:") && !entry.getKey().equals("upgrade:" + index)
          && Objects.equals(id, component(ItemCodec.decode(entry.getValue())))) return false;
    return true;
  }

  public PlaneData put(PlaneData data, String kind, int index, ItemStack stack) {
    String encoded = ItemCodec.encode(stack);
    if (kind.equals("inventory")) {
      List<String> cargo = new ArrayList<>(data.cargo());
      while (cargo.size() <= index) cargo.add("");
      cargo.set(index, encoded);
      return data.values(
          data.fuel(),
          data.health(),
          data.locked(),
          data.trusted(),
          data.upgrades(),
          cargo,
          data.dye());
    }
    if (kind.equals("banner")) return data.withBanner(encoded);
    Map<String, String> slots = slots(data);
    slots.put(kind + ":" + index, encoded);
    Map<String, Integer> upgrades = new HashMap<>();
    slots.forEach(
        (key, value) -> {
          if (!key.startsWith("upgrade:") && !key.startsWith("weapon:")) return;
          String id = component(ItemCodec.decode(value));
          String stat = id == null ? null : MaintenanceService.UPGRADE_KEYS.get(id);
          if (stat != null) upgrades.merge(stat, 1, Integer::sum);
        });
    String dye = data.dye();
    if (kind.equals("dye"))
      dye =
          stack == null
              ? "white"
              : stack.getType().name().replace("_DYE", "").toLowerCase(Locale.ROOT);
    return data.values(
            data.fuel(),
            data.health(),
            data.locked(),
            data.trusted(),
            upgrades,
            data.cargo(),
            dye)
        .withSlots(slots);
  }
}
