package com.cloudxmc.cloudaircraft.listener;

import com.cloudxmc.cloudaircraft.config.Settings;
import com.cloudxmc.cloudaircraft.gui.MenuService;
import com.cloudxmc.cloudaircraft.integration.CraftEngineBridge;
import com.cloudxmc.cloudaircraft.manager.*;
import com.cloudxmc.cloudaircraft.scheduler.TaskScheduler;
import com.cloudxmc.cloudaircraft.text.TextService;
import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import com.cloudxmc.cloudaircraft.integration.AircraftInteraction;
import com.cloudxmc.cloudaircraft.util.PlayerRateLimits;

public final class AircraftListener implements Listener {
  private final AircraftManager planes;
  private final Settings config;
  private final CraftEngineBridge items;
  private final MenuService menus;
  private final WeaponService weapons;
  private final TaskScheduler scheduler;
  private final TextService text;
  private final AircraftControls controls;
  private final PlayerRateLimits limits;

  public AircraftListener(
      AircraftManager p,
      Settings c,
      CraftEngineBridge i,
      MenuService m,
      WeaponService w,
      TaskScheduler s,
      TextService t,
      AircraftControls controls,
      PlayerRateLimits limits) {
    planes = p;
    config = c;
    items = i;
    menus = m;
    weapons = w;
    scheduler = s;
    text = t;
    this.controls = controls;
    this.limits = limits;
  }

  @EventHandler
  public void input(PlayerInputEvent e) {
    controls.input(e.getPlayer(), e.getInput());
  }

  @EventHandler(ignoreCancelled = true)
  public void swap(PlayerSwapHandItemsEvent e) {
    if (planes.aboard(e.getPlayer().getUniqueId()) == null) return;
    e.setCancelled(true);
    controls.menu(e.getPlayer());
  }

  @EventHandler
  public void chunk(org.bukkit.event.world.ChunkLoadEvent e) {
    planes.chunkLoaded(e.getChunk());
  }

  @EventHandler(ignoreCancelled = true)
  public void move(PlayerMoveEvent e) {
    if (e.getTo() != null
        && (e.getFrom().getYaw() != e.getTo().getYaw()
            || e.getFrom().getPitch() != e.getTo().getPitch())) planes.aim(e.getPlayer());
  }

  @EventHandler
  public void join(PlayerJoinEvent e) {
    planes.returnPendingItems(e.getPlayer());
  }

  @EventHandler
  public void quit(PlayerQuitEvent e) {
    planes.dismount(e.getPlayer());
    limits.forget(e.getPlayer().getUniqueId());
  }

  @EventHandler
  public void death(PlayerDeathEvent e) {
    planes.dismount(e.getEntity());
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  public void dismount(EntityDismountEvent e) {
    if (!(e.getEntity() instanceof Player p) || !planes.dismounting(p)) return;
    if (!e.isCancellable()) {
      // 退出/传送等强制路径在跨区前同步 BM 记录，不在目标区访问旧机体。
      planes.nativeDismount(p);
      return;
    }
    // 潜行键用于下降；下机通过再次右键当前座位或 leave 指令显式走 BM 接口。
    e.setCancelled(true);
  }

  @EventHandler(priority = EventPriority.HIGH)
  public void interact(PlayerInteractEvent e) {
    if (e.getHand() != EquipmentSlot.HAND
        || e.getAction() == Action.RIGHT_CLICK_BLOCK && e.useInteractedBlock() == Event.Result.DENY)
      return;
    Player p = e.getPlayer();
    UUID mounted = planes.aboard(p.getUniqueId());
    if (mounted != null && e.getAction().name().startsWith("RIGHT_CLICK") && !p.isSneaking()) {
      if (controls.fire(p)) e.setCancelled(true);
      return;
    }
    String id = items.id(e.getItem());
    if (id == null || !id.startsWith("cloudaircraft:") || config.type(id.substring(14)) == null)
      return;
    if (e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
    e.setCancelled(true);
    if (!controls.operation(p)) return;
    Location at = e.getClickedBlock().getLocation().add(0.5, 1.1, 0.5);
    at.setYaw(p.getLocation().getYaw());
    planes.place(p, at);
  }

  @EventHandler(ignoreCancelled = true)
  public void entity(PlayerInteractEntityEvent e) {
    UUID id = planes.entityId(e.getRightClicked());
    if (id == null || e.getHand() != EquipmentSlot.HAND) return;
    e.setCancelled(true);
    if (controls.riderInteraction(e.getPlayer(), new AircraftInteraction(id, e.getRightClicked().getEntityId()))) return;
    // 步行入口已在 riderInteraction 消费冷却，不能再次检查而拦住同一次上机。
    if (e.getPlayer().isSneaking()) menus.open(e.getPlayer(), "manage", id, 0);
    else planes.mount(e.getPlayer(), id);
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
  public void damage(EntityDamageEvent e) {
    if (e instanceof EntityDamageByEntityEvent hit
        && hit.getDamager()
            .getPersistentDataContainer()
            .has(weapons.weaponKey, PersistentDataType.STRING)
        && !config.combat()) return;
    UUID id = planes.entityId(e.getEntity());
    if (id != null) {
      e.setCancelled(true);
      double amount = e.getFinalDamage();
      Player attacker =
          e instanceof EntityDamageByEntityEvent hit && hit.getDamager() instanceof Player p
              ? p
              : null;
      planes.incomingDamage(id, amount, attacker);
    }
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
  public void combat(EntityDamageByEntityEvent e) {
    boolean aircraftWeapon =
        e.getDamager()
            .getPersistentDataContainer()
            .has(weapons.weaponKey, PersistentDataType.STRING);
    if (!aircraftWeapon) return;
    if (!config.combat() || !config.pvp() && e.getEntity() instanceof Player) e.setCancelled(true);
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
  public void explosion(EntityExplodeEvent e) {
    if (e.getEntity().getPersistentDataContainer().has(weapons.weaponKey, PersistentDataType.STRING)
        && !config.blockDamage()) e.blockList().clear();
  }

  @EventHandler(ignoreCancelled = true)
  public void craft(CraftItemEvent e) {
    String id = items.id(e.getCurrentItem());
    if (id == null || !id.startsWith("cloudaircraft:") || config.type(id.substring(14)) == null)
      return;
    if (e.isShiftClick() || e.getClick() != ClickType.LEFT) {
      e.setCancelled(true);
      text.send(e.getWhoClicked(), "craft-single");
      return;
    }
    for (ItemStack ingredient : e.getInventory().getMatrix())
      if (items.identity(ingredient) != null) {
        e.setCancelled(true);
        text.send(e.getWhoClicked(), "craft-packed");
        return;
      }
    ItemStack result = e.getCurrentItem().clone();
    items.identify(result, UUID.randomUUID());
    e.setCurrentItem(result);
  }
}
