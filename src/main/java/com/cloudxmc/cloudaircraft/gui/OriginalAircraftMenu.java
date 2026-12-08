package com.cloudxmc.cloudaircraft.gui;

import com.cloudxmc.cloudaircraft.config.Settings;
import com.cloudxmc.cloudaircraft.integration.CraftEngineBridge;
import com.cloudxmc.cloudaircraft.storage.PlaneData;
import com.cloudxmc.cloudaircraft.text.TextService;
import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** 只展示原模组机载槽位；机主/管理、合成等辅助功能通过原有指令访问。 */
public final class OriginalAircraftMenu {
  private final Settings settings;
  private final TextService text;
  private final CraftEngineBridge items;
  private final AircraftSlotInventory slotItems;
  private static final Set<String> WEAPONS = Set.of("heavy_crossbow", "rotary_cannon", "bomb_bay");

  public OriginalAircraftMenu(Settings settings, TextService text, CraftEngineBridge items) {
    this.settings = settings;
    this.text = text;
    this.items = items;
    this.slotItems = new AircraftSlotInventory(settings, items);
  }

  public void open(Player player, PlaneData data, int page, String inputType) {
    var layout = settings.layout(data.type());
    int capacity = (int) layout.slots().stream().filter(s -> s.type().equals("inventory")).count();
    int pages = Math.max(1, (settings.type(data.type()).cargo() + capacity - 1) / capacity);
    int selected = Math.max(0, Math.min(page, pages - 1));
    boolean reuse =
        player.getOpenInventory().getTopInventory().getHolder()
                instanceof AircraftMenuHolder current
            && current.page.equals("original")
            && current.plane.equals(data.id())
            && current.number == selected;
    var holder =
        reuse
            ? (AircraftMenuHolder) player.getOpenInventory().getTopInventory().getHolder()
            : new AircraftMenuHolder(player.getUniqueId(), data.id(), "original", selected);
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
        reuse
            ? holder.getInventory()
            : Bukkit.createInventory(
                holder, layout.size(), text.parse(prefix + fuelValues.get("name"), fuelValues));
    holder.inventory(inventory);
    inventory.clear();
    holder.actions.clear();
    for (var slot : layout.slots()) {
      String kind = slot.type();
      int index = kind.equals("inventory") ? selected * capacity + slot.index() : slot.index();
      if (kind.equals("inventory") && index >= settings.type(data.type()).cargo()) continue;
      ItemStack icon = slotItems.get(data, kind, index);
      inventory.setItem(slot.slot(), icon);
      holder.actions.put(slot.slot(), "slot:" + kind + ":" + index);
    }
    if (pages > 1) {
      if (selected > 0) navigation(holder, 45, "previous");
      if (selected + 1 < pages) navigation(holder, 53, "next");
    }
    if (!reuse) player.openInventory(inventory);
  }

  private void navigation(AircraftMenuHolder holder, int slot, String key) {
    ItemStack icon = new ItemStack(Material.ARROW);
    icon.editMeta(meta -> meta.displayName(text.parse(settings.menu("buttons." + key + ".name"))));
    holder.getInventory().setItem(slot, icon);
    holder.actions.put(slot, key);
  }
}
