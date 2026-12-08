package com.cloudxmc.cloudaircraft.manager;

import com.cloudxmc.cloudaircraft.config.*;
import com.cloudxmc.cloudaircraft.flight.PlaneSession;
import com.cloudxmc.cloudaircraft.integration.CraftEngineBridge;
import com.cloudxmc.cloudaircraft.integration.WeaponSlots;
import com.cloudxmc.cloudaircraft.scheduler.TaskScheduler;
import com.cloudxmc.cloudaircraft.text.TextService;
import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

/** 原版弹药、原始挂点和服务端投射物；扣弹、生成均在同一拥有者上下文。 */
public final class WeaponService {
  private final AircraftManager planes;
  private final Settings settings;
  private final TaskScheduler scheduler;
  private final TextService text;
  private final CraftEngineBridge items;
  private final WeaponSlots weaponSlots;
  public final NamespacedKey weaponKey;

  public WeaponService(
      Plugin p,
      AircraftManager m,
      Settings s,
      TaskScheduler scheduler,
      TextService t,
      CraftEngineBridge i) {
    planes = m;
    settings = s;
    this.scheduler = scheduler;
    text = t;
    items = i;
    weaponSlots = new WeaponSlots(i);
    weaponKey = new NamespacedKey(p, "weapon");
  }

  public void fire(Player p, UUID id, String weapon) {
    if (!List.of("heavy_crossbow", "rotary_cannon", "bomb_bay").contains(weapon)) return;
    PlaneSession s = planes.local(p, id, false);
    if (s == null) return;
    if (!settings.combat() || !p.hasPermission("cloudaircraft.combat")) {
      text.send(p, "combat-disabled");
      return;
    }
    if (!s.occupants.containsKey(p.getUniqueId())) {
      text.send(p, "board-first");
      return;
    }
    if (s.level(weapon) == 0) {
      text.send(p, "weapon-missing");
      return;
    }
    long now = System.nanoTime(),
        delay =
            weapon.equals("rotary_cannon")
                ? 200_000_000L
                : weapon.equals("bomb_bay") ? 3_000_000_000L : 1_000_000_000L;
    if (now - s.lastWeapon < delay) return;
    Material ammo =
        switch (weapon) {
          case "bomb_bay" -> Material.TNT;
          case "rotary_cannon" -> Material.GUNPOWDER;
          default -> Material.ARROW;
        };
    int slot = -1;
    for (int i = 0; i < 36; i++) {
      ItemStack a = p.getInventory().getItem(i);
      if (a != null && a.getType() == ammo && items.id(a) == null) {
        slot = i;
        break;
      }
    }
    if (slot < 0) {
      text.send(p, "no-ammo", Map.of("ammo", settings.menu("ammo." + ammo.name())));
      return;
    }
    String kind =
        weapon.equals("rotary_cannon") ? "rotating" : weapon.equals("bomb_bay") ? "drop" : "front";
    List<Location> locations = new ArrayList<>();
    for (var equipped : weaponSlots.read(s.data).entrySet()) {
        int mountSlot = equipped.getKey();
        if (!equipped.getValue().equals(weapon) || mountSlot >= s.type.mounts().size()) continue;
        for (WeaponMount mount : s.type.mounts().get(mountSlot).getOrDefault(kind, List.of())) {
          double yaw = Math.toRadians(s.flight.yaw());
          double x = mount.x() * Math.cos(yaw) - mount.z() * Math.sin(yaw),
              z = mount.x() * Math.sin(yaw) + mount.z() * Math.cos(yaw);
          locations.add(s.base.getLocation().add(x, mount.y() + 0.2, z));
        }
      }
    if (locations.isEmpty()) {
      text.send(p, "weapon-unsupported");
      return;
    }
    for (Location at : locations)
      if (!scheduler.owned(at)
          || !at.getWorld().isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)) {
        text.send(p, "location-blocked");
        return;
      }
    Vector direction =
        weapon.equals("rotary_cannon")
            ? p.getEyeLocation().getDirection().normalize()
            : new Location(p.getWorld(), 0, 0, 0, s.flight.yaw(), s.flight.pitch()).getDirection();
    s.lastWeapon = now;
    ItemStack stack = p.getInventory().getItem(slot);
    stack.setAmount(stack.getAmount() - 1);
    for (Location at : locations) {
      if (weapon.equals("bomb_bay"))
        at.getWorld()
            .spawn(
                at,
                TNTPrimed.class,
                e -> {
                  e.setFuseTicks(50);
                  e.setYield(3);
                  e.setSource(p);
                  e.setVelocity(s.base.getVelocity());
                  e.getPersistentDataContainer()
                      .set(weaponKey, PersistentDataType.STRING, p.getUniqueId().toString());
                });
      else
        at.getWorld()
            .spawn(
                at,
                Arrow.class,
                e -> {
                  e.setVelocity(
                      direction.clone().multiply(weapon.equals("rotary_cannon") ? 3 : 2.5));
                  e.setDamage(weapon.equals("rotary_cannon") ? 5 : 10);
                  e.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
                  e.getPersistentDataContainer()
                      .set(weaponKey, PersistentDataType.STRING, p.getUniqueId().toString());
                  e.setShooter(p);
                });
    }
  }
}
