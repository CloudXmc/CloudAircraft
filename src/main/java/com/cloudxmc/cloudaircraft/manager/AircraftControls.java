package com.cloudxmc.cloudaircraft.manager;

import com.cloudxmc.cloudaircraft.gui.MenuService;
import java.util.UUID;
import org.bukkit.Input;
import org.bukkit.entity.Player;
import com.cloudxmc.cloudaircraft.config.Settings;
import com.cloudxmc.cloudaircraft.integration.AircraftInteraction;
import com.cloudxmc.cloudaircraft.util.PlayerRateLimits;

/** 纯服务端输入适配；调用方必须处于玩家拥有者上下文。 */
public final class AircraftControls {
  private final AircraftManager planes;
  private final MenuService menus;
  private final WeaponService weapons;
  private final Settings settings;
  private final PlayerRateLimits limits;

  public AircraftControls(AircraftManager planes, MenuService menus, WeaponService weapons,
      Settings settings, PlayerRateLimits limits) {
    this.planes = planes;
    this.menus = menus;
    this.weapons = weapons;
    this.settings = settings;
    this.limits = limits;
  }

  public void input(Player player, Input input) {
    if (planes.aboard(player.getUniqueId()) == null) return;
    planes.input(player, input);
  }

  public boolean menu(Player player) {
    UUID id = planes.aboard(player.getUniqueId());
    if (id == null) return false;
    if (!operation(player)) return true;
    menus.open(player, "manage", id, 0);
    return true;
  }

  public boolean fire(Player player) {
    UUID id = planes.aboard(player.getUniqueId());
    if (id == null) return false;
    String weapon = switch (player.getInventory().getItemInMainHand().getType()) {
      case ARROW -> "heavy_crossbow";
      case GUNPOWDER -> "rotary_cannon";
      case TNT -> "bomb_bay";
      default -> null;
    };
    if (weapon == null) return false;
    if (!operation(player)) return true;
    weapons.fire(player, id, weapon);
    return true;
  }

  /** 机体/命中箱右键与对空气右键共用弹药规则，不把乘客再次上机。 */
  public boolean riderInteraction(Player player, AircraftInteraction target) {
    UUID id = planes.aboard(player.getUniqueId());
    if (id == null) return !operation(player);
    // 当前座位的右键优先下机，即使手持弹药也不射击；其他玩家的座位不触发。
    if (id.equals(target.aircraft()) && planes.currentSeat(player, target.hitBoxId())) {
      if (operation(player)) planes.dismount(player);
      return true;
    }
    fire(player);
    return true;
  }

  public boolean operation(Player player) {
    return limits.allow(player.getUniqueId(), PlayerRateLimits.Channel.OPERATION,
        settings.operationInterval());
  }
}
