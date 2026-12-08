package com.cloudxmc.cloudaircraft.manager;

import com.cloudxmc.cloudaircraft.gui.MenuService;
import java.util.UUID;
import org.bukkit.Input;
import org.bukkit.entity.Player;

/** 纯服务端输入适配；调用方必须处于玩家拥有者上下文。 */
public final class AircraftControls {
  private final AircraftManager planes;
  private final MenuService menus;
  private final WeaponService weapons;

  public AircraftControls(AircraftManager planes, MenuService menus, WeaponService weapons) {
    this.planes = planes;
    this.menus = menus;
    this.weapons = weapons;
  }

  public void input(Player player, Input input) {
    if (planes.aboard(player.getUniqueId()) == null) return;
    // 潜行键保留原生下机语义，与空格同时按下时也优先下机。
    if (input.isSneak()) planes.dismount(player);
    else planes.input(player, input);
  }

  public boolean menu(Player player) {
    UUID id = planes.aboard(player.getUniqueId());
    if (id == null) return false;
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
    weapons.fire(player, id, weapon);
    return true;
  }

  /** 机体/命中箱右键与对空气右键共用弹药规则，不把乘客再次上机。 */
  public boolean riderInteraction(Player player) {
    if (planes.aboard(player.getUniqueId()) == null) return false;
    fire(player);
    return true;
  }
}
