package com.cloudxmc.cloudaircraft.manager;

import com.cloudxmc.cloudaircraft.flight.PlaneSession;
import com.cloudxmc.cloudaircraft.text.TextService;
import com.cloudxmc.cloudaircraft.util.ItemCodec;
import java.util.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** 菜单只展示快照，禁止自由拖拽；存取由单机体事务串行处理。 */
public final class CargoService {
  private final AircraftManager planes;
  private final TextService text;

  public CargoService(AircraftManager p, TextService t) {
    planes = p;
    text = t;
  }

  private PlaneSession check(Player p, UUID id) {
    PlaneSession s = planes.local(p, id, false);
    if (s != null && !planes.ground(s)) {
      text.send(p, "land-first");
      return null;
    }
    return s;
  }

  public void deposit(Player p, UUID id, int slot) {
    PlaneSession s = check(p, id);
    if (s == null) return;
    ItemStack original = p.getInventory().getItem(slot);
    if (original == null || original.getType().isAir()) return;
    var cargo = new ArrayList<>(s.data.cargo());
    int index = -1;
    for (int i = 0; i < cargo.size(); i++)
      if (cargo.get(i).isEmpty()) {
        index = i;
        break;
      }
    if (index < 0) {
      if (cargo.size() >= s.type.cargo()) {
        text.send(p, "cargo-full");
        return;
      }
      index = cargo.size();
      cargo.add("");
    }
    ItemStack cost = original.clone();
    cargo.set(index, ItemCodec.encode(cost));
    p.getInventory().setItem(slot, null);
    var next =
        s.data.values(
            s.data.fuel(),
            s.data.health(),
            s.data.locked(),
            s.data.trusted(),
            s.data.upgrades(),
            cargo,
            s.data.dye());
    planes.transact(p, s, next, () -> text.send(p, "cargo-deposited"), () -> planes.give(p, cost));
  }

  public void withdraw(Player p, UUID id, int index) {
    PlaneSession s = check(p, id);
    if (s == null
        || index < 0
        || index >= s.data.cargo().size()
        || s.data.cargo().get(index).isEmpty()) return;
    if (p.getInventory().firstEmpty() < 0) {
      text.send(p, "inventory-full");
      return;
    }
    ItemStack item = ItemCodec.decode(s.data.cargo().get(index));
    var cargo = new ArrayList<>(s.data.cargo());
    cargo.set(index, "");
    var next =
        s.data.values(
            s.data.fuel(),
            s.data.health(),
            s.data.locked(),
            s.data.trusted(),
            s.data.upgrades(),
            cargo,
            s.data.dye());
    planes.transactWithOutput(
        p,
        s,
        next,
        () -> {
          planes.give(p, item);
          text.send(p, "cargo-withdrawn");
        });
  }
}
