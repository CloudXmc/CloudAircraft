package com.cloudxmc.cloudaircraft.listener;

import com.cloudxmc.cloudaircraft.gui.*;
import com.cloudxmc.cloudaircraft.manager.*;
import java.util.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;

public final class MenuListener implements Listener {
  private final MenuService menus;
  private final AircraftManager planes;
  private final MaintenanceService maintenance;
  private final CargoService cargo;
  private final WeaponService weapons;

  public MenuListener(
      MenuService m, AircraftManager p, MaintenanceService s, CargoService c, WeaponService w) {
    menus = m;
    planes = p;
    maintenance = s;
    cargo = c;
    weapons = w;
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void drag(InventoryDragEvent e) {
    if (e.getView().getTopInventory().getHolder() instanceof AircraftMenuHolder)
      e.setCancelled(true);
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void click(InventoryClickEvent e) {
    if (!(e.getView().getTopInventory().getHolder() instanceof AircraftMenuHolder h)) return;
    e.setCancelled(true);
    if (!(e.getWhoClicked() instanceof Player p) || !h.viewer.equals(p.getUniqueId())) return;
    if (e.getClickedInventory() == null) return;
    if (e.isShiftClick()
        && h.page.equals("original")
        && e.getClickedInventory().equals(p.getInventory())
        && menus.shiftFuel(h, e.getCurrentItem())) {
      maintenance.fuel(p, h.plane, e.getSlot());
      return;
    }
    if (e.getClick() != ClickType.LEFT && e.getClick() != ClickType.RIGHT) return;
    if (e.getClickedInventory().equals(p.getInventory())) {
      if (h.page.equals("original")) {
        switch (h.inputType) {
          case "auto" -> {
            // 普通打开界面点击燃料即加油；显式选择货仓后仍可把煤作为货物存入。
            if (menus.shiftFuel(h, e.getCurrentItem())) maintenance.fuel(p, h.plane, e.getSlot());
            else cargo.deposit(p, h.plane, e.getSlot());
          }
          case "inventory" -> cargo.deposit(p, h.plane, e.getSlot());
          case "boiler" -> maintenance.fuel(p, h.plane, e.getSlot());
          case "upgrade" -> maintenance.installFromSlot(p, h.plane, e.getSlot(), false);
          case "weapon" -> maintenance.installFromSlot(p, h.plane, e.getSlot(), true);
          case "dye" -> maintenance.dye(p, h.plane, e.getSlot());
          case "banner" -> maintenance.banner(p, h.plane, e.getSlot());
          case "booster" -> maintenance.boost(p, h.plane);
          default -> {}
        }
      } else if (h.page.equals("cargo")) cargo.deposit(p, h.plane, e.getSlot());
      else if (h.page.equals("fuel")) maintenance.fuel(p, h.plane, e.getSlot());
      else if (h.page.equals("dye")) maintenance.dye(p, h.plane, e.getSlot());
      else return;
      return;
    }
    String action = h.actions.getOrDefault(e.getRawSlot(), "none");
    if (action.equals("none")) return;
    if (action.startsWith("input:")) {
      if (action.equals("input:boiler") && !p.getItemOnCursor().getType().isAir()) {
        maintenance.fuelFromCursor(p, h.plane);
        return;
      }
      menus.selectInput(p, h, action.substring(6));
      return;
    }
    if (action.startsWith("installed:")) {
      String[] parts = action.split(":", 3);
      if (e.getClick() == ClickType.RIGHT) maintenance.uninstall(p, h.plane, parts[2]);
      else menus.selectInput(p, h, parts[1]);
      return;
    }
    if (action.startsWith("plane:")) {
      menus.requestOpen(p, "manage", UUID.fromString(action.substring(6)), 0);
      return;
    }
    if (action.startsWith("recipe:")) {
      menus.recipe(p, action.substring(7));
      return;
    }
    if (action.startsWith("seat:")) {
      planes.switchSeat(p, h.plane, Integer.parseInt(action.substring(5)));
      return;
    }
    if (action.startsWith("upgrade:")) {
      if (e.getClick() == ClickType.RIGHT) maintenance.uninstall(p, h.plane, action.substring(8));
      else maintenance.upgrade(p, h.plane, action.substring(8));
      return;
    }
    if (action.startsWith("withdraw:")) {
      if (h.page.equals("original")) h.inputType = "inventory";
      cargo.withdraw(p, h.plane, Integer.parseInt(action.substring(9)));
      return;
    }
    if (action.startsWith("fire:")) {
      weapons.fire(p, h.plane, action.substring(5));
      return;
    }
    switch (action) {
      case "close" -> p.closeInventory();
      case "engine" -> planes.engine(p, h.plane);
      case "board" -> {
        p.closeInventory();
        planes.mount(p, h.plane);
      }
      case "recover" -> planes.recover(p, h.plane);
      case "boost" -> maintenance.boost(p, h.plane);
      case "banner" -> maintenance.banner(p, h.plane);
      case "lock" -> maintenance.lock(p, h.plane);
      case "repair" -> maintenance.repair(p, h.plane);
      case "pack" -> {
        planes.park(p, h.plane);
        p.closeInventory();
      }
      case "previous" -> menus.requestOpen(p, h.page, h.plane, h.number - 1);
      case "next" -> menus.requestOpen(p, h.page, h.plane, h.number + 1);
      default -> menus.requestOpen(p, action, h.plane, 0);
    }
  }
}
