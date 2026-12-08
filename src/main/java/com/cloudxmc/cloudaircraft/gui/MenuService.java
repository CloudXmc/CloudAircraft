package com.cloudxmc.cloudaircraft.gui;

import com.cloudxmc.cloudaircraft.config.*;
import com.cloudxmc.cloudaircraft.integration.*;
import com.cloudxmc.cloudaircraft.manager.*;
import com.cloudxmc.cloudaircraft.scheduler.TaskScheduler;
import com.cloudxmc.cloudaircraft.storage.*;
import com.cloudxmc.cloudaircraft.text.*;
import com.cloudxmc.cloudaircraft.util.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.*;

/** 沿用 Immersive Aircraft 原始灰色 GUI 图集与译名；以原生六行背包适配分区。 */
public final class MenuService {
  private final Settings config;
  private final TextService text;
  private final AircraftManager planes;
  private final CraftEngineBridge items;
  private final TaskScheduler scheduler;
  private final RecipeMenuService recipes;

  public MenuService(
      Settings c, TextService t, AircraftManager p, CraftEngineBridge i, TaskScheduler s) {
    config = c;
    text = t;
    planes = p;
    items = i;
    scheduler = s;
    recipes = new RecipeMenuService(c, t, i);
  }

  public void open(Player p, String page, UUID plane, int number) {
    if (!planes.ready()) {
      text.send(p, "not-ready");
      return;
    }
    if (!p.hasPermission("cloudaircraft.use")) {
      text.send(p, "no-permission");
      return;
    }
    PlaneData d = plane == null ? null : planes.view(plane);
    if (!page.equals("hangar") && !page.equals("catalog") && !page.equals("help") && d == null) {
      text.send(p, "not-active");
      return;
    }
    if (d != null
        && !d.owner().equals(p.getUniqueId())
        && d.locked()
        && !d.trusted().contains(p.getUniqueId())
        && !p.hasPermission("cloudaircraft.admin")) {
      text.send(p, "locked");
      return;
    }
    Map<String, String> vars = d == null ? Map.of() : variables(d);
    var holder = new AircraftMenuHolder(p.getUniqueId(), plane, page, Math.max(0, number));
    int size = 54;
    Inventory inv =
        Bukkit.createInventory(
            holder,
            size,
            text.parse(config.menu("gui-prefix") + config.menu("titles." + page), vars));
    holder.inventory(inv);
    if (page.equals("hangar")) {
      List<PlaneData> list = planes.owned(p.getUniqueId());
      int[] slots = {
        10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34
      };
      int start = holder.number * slots.length;
      for (int i = 0; i < slots.length && start + i < list.size(); i++) {
        PlaneData entry = list.get(start + i);
        var type = config.type(entry.type());
        ItemStack icon;
        try {
          icon = items.item(entry.type());
        } catch (Exception e) {
          icon = new ItemStack(Material.MINECART);
        }
        var meta = icon.getItemMeta();
        meta.displayName(text.parse(type.name()));
        meta.lore(
            config.lore("plane-lore").stream().map(v -> text.parse(v, variables(entry))).toList());
        icon.setItemMeta(meta);
        inv.setItem(slots[i], icon);
        holder.actions.put(slots[i], "plane:" + entry.id());
      }
      button(
          holder,
          4,
          Material.COMPASS,
          "hangar-info",
          "none",
          Map.of("count", Integer.toString(list.size())));
      button(holder, 47, Material.CRAFTING_TABLE, "catalog", "catalog", Map.of());
      button(holder, 51, Material.BOOK, "help", "help", Map.of());
      nav(holder, start > 0, start + slots.length < list.size());
    } else if (page.equals("catalog")) {
      List<String> ids = config.itemIds().stream().sorted().toList();
      int start = holder.number * 28;
      for (int i = 0; i < 28 && start + i < ids.size(); i++) {
        String id = ids.get(start + i).substring(14);
        int slot = 10 + i / 7 * 9 + i % 7;
        inv.setItem(slot, items.item(id));
        holder.actions.put(slot, "recipe:" + id);
      }
      nav(holder, start > 0, start + 28 < ids.size());
    } else if (page.equals("manage") && !d.status().equals("ACTIVE")) {
      button(holder, 22, Material.CHEST, "recover", "recover", vars);
    } else if (page.equals("manage")) {
      button(holder, 4, Material.WRITABLE_BOOK, "status", "none", vars);
      button(holder, 19, Material.LEVER, "engine", "engine", vars);
      button(holder, 21, Material.COAL, "fuel", "fuel", vars);
      button(holder, 23, Material.CHEST, "cargo", "cargo", vars);
      button(holder, 25, Material.SMITHING_TABLE, "upgrades", "upgrades", vars);
      button(holder, 28, Material.SADDLE, "board", "board", vars);
      button(holder, 16, Material.SADDLE, "board", "seats", vars);
      button(holder, 30, Material.TRIPWIRE_HOOK, "lock", "lock", vars);
      button(holder, 32, Material.ANVIL, "repair", "repair", vars);
      button(holder, 34, Material.CHEST_MINECART, "pack", "confirm-pack", vars);
      button(holder, 37, Material.CROSSBOW, "weapons", "weapons", vars);
      button(holder, 39, Material.LIME_DYE, "dye", "dye", vars);
      button(holder, 41, Material.PLAYER_HEAD, "trust", "none", vars);
      if (config.type(d.type()).booster())
        button(holder, 43, Material.FIREWORK_ROCKET, "booster", "boost", vars);
      if (config.type(d.type()).bannerSlots() > 0)
        button(holder, 46, Material.WHITE_BANNER, "banner", "banner", vars);
    } else if (page.equals("cargo")) {
      int start = holder.number * 28;
      for (int i = 0; i < 28; i++) {
        int slot = 10 + (i / 7) * 9 + i % 7;
        if (start + i >= config.type(d.type()).cargo()) break;
        ItemStack item =
            start + i < d.cargo().size() ? ItemCodec.decode(d.cargo().get(start + i)) : null;
        if (item == null)
          item = card(Material.LIGHT_GRAY_STAINED_GLASS_PANE, "empty-cargo", Map.of());
        inv.setItem(slot, item);
        holder.actions.put(slot, "withdraw:" + (start + i));
      }
      button(holder, 4, Material.CHEST, "cargo-info", "none", vars);
      nav(holder, start > 0, start + 28 < config.type(d.type()).cargo());
    } else if (page.equals("upgrades")) {
      int i = 0;
      for (String id : new TreeSet<>(MaintenanceService.UPGRADE_KEYS.keySet())) {
        int slot = 10 + i / 7 * 9 + i % 7;
        i++;
        String k = MaintenanceService.UPGRADE_KEYS.get(id);
        customButton(
            holder,
            slot,
            id,
            "upgrade",
            "upgrade:" + id,
            Map.of(
                "upgrade",
                config.menu("upgrade-names." + id),
                "level",
                Integer.toString(d.upgrades().getOrDefault(k, 0)),
                "effect",
                config.menu("upgrade-effects." + id)));
      }
    } else if (page.equals("seats")) {
      for (int seat = 0; seat < config.type(d.type()).seats(); seat++)
        button(
            holder,
            19 + seat,
            Material.SADDLE,
            "seat",
            "seat:" + seat,
            Map.of("seat", Integer.toString(seat + 1)));
    } else if (page.equals("weapons")) {
      button(holder, 20, Material.CROSSBOW, "crossbow", "fire:heavy_crossbow", vars);
      button(holder, 22, Material.FIRE_CHARGE, "cannon", "fire:rotary_cannon", vars);
      button(holder, 24, Material.TNT, "bomb", "fire:bomb_bay", vars);
    } else if (page.equals("confirm-pack")) {
      button(holder, 20, Material.LIME_CONCRETE, "confirm", "pack", vars);
      button(holder, 24, Material.RED_CONCRETE, "cancel", "manage", vars);
    } else
      button(
          holder,
          22,
          page.equals("fuel")
              ? Material.COAL
              : page.equals("dye") ? Material.LIME_DYE : Material.BOOK,
          page.equals("fuel") ? "fuel-help" : page.equals("dye") ? "dye-help" : "controls",
          "none",
          vars);
    if (!page.equals("hangar"))
      button(
          holder,
          49,
          Material.ARROW,
          "back",
          Set.of("catalog", "help", "manage").contains(page) ? "hangar" : "manage",
          vars);
    else button(holder, 49, Material.BARRIER, "close", "close", Map.of());
    p.openInventory(inv);
    p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.45f, 1.35f);
  }

  private void nav(AircraftMenuHolder h, boolean before, boolean after) {
    if (before) button(h, 45, Material.ARROW, "previous", "previous", Map.of());
    if (after) button(h, 53, Material.ARROW, "next", "next", Map.of());
  }

  private Map<String, String> variables(PlaneData d) {
    var type = config.type(d.type());
    return Map.of(
        "name",
        type == null ? d.type() : type.name(),
        "id",
        d.id().toString(),
        "fuel",
        String.format(Locale.ROOT, "%.0f", d.fuel()),
        "hp",
        String.format(Locale.ROOT, "%.0f", d.health()),
        "lock",
        config.menu(d.locked() ? "states.locked" : "states.public"),
        "state",
        config.menu("states." + d.status()),
        "world",
        d.world(),
        "x",
        Integer.toString((int) d.x()),
        "z",
        Integer.toString((int) d.z()));
  }

  private ItemStack card(Material m, String key, Map<String, String> vars) {
    var i = new ItemStack(m);
    i.editMeta(
        meta -> {
          meta.displayName(text.parse(config.menu("buttons." + key + ".name"), vars));
          meta.lore(
              config.lore("buttons." + key + ".lore").stream()
                  .map(s -> text.parse(s, vars))
                  .toList());
        });
    return i;
  }

  private void button(
      AircraftMenuHolder holder,
      int slot,
      Material material,
      String key,
      String action,
      Map<String, String> vars) {
    holder.getInventory().setItem(slot, card(material, key, vars));
    holder.actions.put(slot, action);
  }

  public void requestOpen(Player p, String page, UUID plane, int number) {
    scheduler.entity(p, () -> open(p, page, plane, number));
  }

  public void recipe(Player p, String id) {
    scheduler.entity(p, () -> recipes.open(p, id));
  }

  private void customButton(
      AircraftMenuHolder h,
      int slot,
      String id,
      String key,
      String action,
      Map<String, String> vars) {
    ItemStack icon = items.item(id), label = card(Material.PAPER, key, vars);
    var meta = icon.getItemMeta();
    meta.displayName(label.getItemMeta().displayName());
    meta.lore(label.getItemMeta().lore());
    icon.setItemMeta(meta);
    h.getInventory().setItem(slot, icon);
    h.actions.put(slot, action);
  }

  public void refresh(Player p, AircraftMenuHolder h) {
    scheduler.entity(
        p,
        () -> {
          if (p.getOpenInventory().getTopInventory().getHolder() == h)
            open(p, h.page, h.plane, h.number);
        });
  }

  public void refreshCurrent(Player p, UUID id) {
    if (p.getOpenInventory().getTopInventory().getHolder() instanceof AircraftMenuHolder h
        && id.equals(h.plane)) refresh(p, h);
  }
}
