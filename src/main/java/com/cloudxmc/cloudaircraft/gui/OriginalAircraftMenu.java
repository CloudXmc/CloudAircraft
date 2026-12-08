package com.cloudxmc.cloudaircraft.gui;

import com.cloudxmc.cloudaircraft.config.Settings;
import com.cloudxmc.cloudaircraft.integration.CraftEngineBridge;
import com.cloudxmc.cloudaircraft.manager.MaintenanceService;
import com.cloudxmc.cloudaircraft.storage.PlaneData;
import com.cloudxmc.cloudaircraft.text.TextService;
import com.cloudxmc.cloudaircraft.util.ItemCodec;
import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** 只展示原模组机载槽位；机主/管理、合成等辅助功能通过原有指令访问。 */
public final class OriginalAircraftMenu {
  private final Settings settings;
  private final TextService text;
  private final CraftEngineBridge items;
  private static final Set<String> WEAPONS = Set.of("heavy_crossbow", "rotary_cannon", "bomb_bay");

  public OriginalAircraftMenu(Settings settings, TextService text, CraftEngineBridge items) {
    this.settings = settings;
    this.text = text;
    this.items = items;
  }

  public void open(Player player, PlaneData data, int page, String inputType) {
    var layout = settings.layout(data.type());
    int capacity = (int) layout.slots().stream().filter(s -> s.type().equals("inventory")).count();
    int pages = Math.max(1, (settings.type(data.type()).cargo() + capacity - 1) / capacity);
    int selected = Math.max(0, Math.min(page, pages - 1));
    var holder = new AircraftMenuHolder(player.getUniqueId(), data.id(), "original", selected);
    holder.inputType = inputType;
    boolean hasBoiler = layout.slots().stream().anyMatch(s -> s.type().equals("boiler"));
    Map<String, String> fuelValues =
        Map.of(
            "name", settings.original("entity.immersive_aircraft." + data.type()),
            "fuel", String.format(Locale.ROOT, "%.0f", data.fuel()),
            "capacity",
                String.format(
                    Locale.ROOT,
                    "%.0f",
                    settings
                        .type(data.type())
                        .fuelCapacity(data.upgrades().getOrDefault("tank", 0))));
    String prefix =
        "<white><font:cloudaircraft:aircraft_gui>\ue000"
            + layout.glyph()
            + "\ue002</font></white><black>";
    var inventory =
        Bukkit.createInventory(
            holder,
            layout.size(),
            text.parse(
                prefix
                    + (hasBoiler ? settings.menu("original-fuel-title") : fuelValues.get("name")),
                fuelValues));
    holder.inventory(inventory);
    List<String> upgrades = installed(data, false), weapons = installed(data, true);
    for (var slot : layout.slots()) {
      String kind = slot.type();
      String label =
          kind.equals("inventory")
              ? settings.menu("titles.cargo")
              : settings.original("immersive_aircraft.slot." + kind);
      ItemStack icon = empty(label);
      String action = "input:" + kind;
      if (kind.equals("boiler")) {
        // 煤图标与提示始终可见；原图集中的锅炉装饰仍保留在原位置。
        icon = new ItemStack(Material.COAL);
        icon.editMeta(
            meta -> {
              meta.displayName(text.parse(label));
              meta.lore(
                  settings.lore("original-fuel-lore").stream()
                      .map(line -> text.parse(line, fuelValues))
                      .toList());
            });
      } else if (kind.equals("inventory")) {
        int index = selected * capacity + slot.index();
        if (index >= settings.type(data.type()).cargo()) continue;
        if (index < data.cargo().size()) {
          ItemStack stored = ItemCodec.decode(data.cargo().get(index));
          if (stored != null) icon = stored;
        }
        action = "withdraw:" + index;
      } else if (kind.equals("upgrade") || kind.equals("weapon")) {
        var equipped = kind.equals("weapon") ? weapons : upgrades;
        if (slot.index() < equipped.size()) {
          String component = equipped.get(slot.index());
          icon = items.item(component);
          action = "installed:" + kind + ":" + component;
        }
      } else if (kind.equals("banner") && !data.banner().isEmpty()) {
        ItemStack banner = ItemCodec.decode(data.banner());
        if (banner != null) icon = banner;
      }
      inventory.setItem(slot.slot(), icon);
      holder.actions.put(slot.slot(), action);
    }
    if (pages > 1) {
      if (selected > 0) navigation(holder, 45, "previous");
      if (selected + 1 < pages) navigation(holder, 53, "next");
    }
    player.openInventory(inventory);
  }

  private List<String> installed(PlaneData data, boolean weapon) {
    List<String> result = new ArrayList<>();
    for (String id : new TreeSet<>(MaintenanceService.UPGRADE_KEYS.keySet()))
      if (WEAPONS.contains(id) == weapon)
        for (int i = 0;
            i < data.upgrades().getOrDefault(MaintenanceService.UPGRADE_KEYS.get(id), 0);
            i++) result.add(id);
    return result;
  }

  private ItemStack empty(String label) {
    var icon = new ItemStack(Material.PAPER);
    icon.editMeta(
        meta -> {
          meta.setItemModel(new NamespacedKey("cloudaircraft", "gui/empty"));
          meta.displayName(text.parse(label));
          meta.lore(List.of());
        });
    return icon;
  }

  private void navigation(AircraftMenuHolder holder, int slot, String key) {
    ItemStack icon = new ItemStack(Material.ARROW);
    icon.editMeta(meta -> meta.displayName(text.parse(settings.menu("buttons." + key + ".name"))));
    holder.getInventory().setItem(slot, icon);
    holder.actions.put(slot, key);
  }
}
