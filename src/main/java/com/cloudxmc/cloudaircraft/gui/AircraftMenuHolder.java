package com.cloudxmc.cloudaircraft.gui;

import java.util.*;
import org.bukkit.inventory.*;

/** 路由由菜单身份绑定，不能通过伪造物品名触发操作。 */
public final class AircraftMenuHolder implements InventoryHolder {
  public final UUID viewer, plane;
  public final String page;
  public final int number;
  public final Map<Integer, String> actions = new HashMap<>();
  // 仅由查看者的实体上下文读写，不跨 Region 共享。
  public String inputType = "inventory";
  private Inventory inventory;

  public AircraftMenuHolder(UUID viewer, UUID plane, String page, int number) {
    this.viewer = viewer;
    this.plane = plane;
    this.page = page;
    this.number = number;
  }

  public Inventory getInventory() {
    return inventory;
  }

  public void inventory(Inventory inv) {
    inventory = inv;
  }
}
