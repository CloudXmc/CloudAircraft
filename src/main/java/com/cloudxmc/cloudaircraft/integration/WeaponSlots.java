package com.cloudxmc.cloudaircraft.integration;

import com.cloudxmc.cloudaircraft.storage.PlaneData;
import com.cloudxmc.cloudaircraft.util.ItemCodec;
import java.util.*;

/** 模型与射击共用真实槽位；只有尚无槽位字段的旧记录才从等级迁移。 */
public final class WeaponSlots {
  private static final List<String> LEGACY_ORDER = List.of("bomb_bay", "heavy_crossbow", "rotary_cannon");
  private final CraftEngineBridge items;

  public WeaponSlots(CraftEngineBridge items) { this.items = items; }

  public Map<Integer, String> read(PlaneData data) {
    Map<Integer, String> result = new TreeMap<>();
    boolean explicit = false;
    for (var entry : data.slots().entrySet()) {
      if (!entry.getKey().startsWith("weapon:")) continue;
      explicit = true;
      var stack = ItemCodec.decode(entry.getValue());
      String id = stack == null ? null : items.id(stack);
      if (id == null || !id.startsWith("cloudaircraft:")) continue;
      String weapon = id.substring(14);
      if (LEGACY_ORDER.contains(weapon))
        result.put(Integer.parseInt(entry.getKey().substring(7)), weapon);
    }
    if (!explicit) {
      int slot = 0;
      // 与 AircraftSlotInventory 的旧记录 TreeMap 迁移顺序一致。
      for (String weapon : LEGACY_ORDER)
        for (int n = 0; n < data.upgrades().getOrDefault(weapon, 0); n++) result.put(slot++, weapon);
    }
    return Map.copyOf(result);
  }
}
