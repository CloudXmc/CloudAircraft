package com.cloudxmc.cloudaircraft.command;

import com.cloudxmc.cloudaircraft.config.*;
import com.cloudxmc.cloudaircraft.gui.*;
import com.cloudxmc.cloudaircraft.integration.*;
import com.cloudxmc.cloudaircraft.manager.*;
import com.cloudxmc.cloudaircraft.scheduler.*;
import com.cloudxmc.cloudaircraft.text.*;
import com.cloudxmc.cloudaircraft.util.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** 子指令执行服务，与主指令适配器、Tab 补全分离。 */
public final class AircraftCommands {
  private final Settings settings;
  private final AircraftManager planes;
  private final MaintenanceService maintenance;
  private final WeaponService weapons;
  private final MenuService menus;
  private final CraftEngineBridge items;
  private final TaskScheduler scheduler;
  private final TextService text;
  private final Access access;
  private final PlayerRateLimits limits;
  private final AircraftArchiveCommands archives;

  public AircraftCommands(
      Settings s,
      AircraftManager p,
      MaintenanceService m,
      WeaponService w,
      MenuService menu,
      CraftEngineBridge i,
      TaskScheduler sch,
      TextService t,
      PlayerRateLimits limits) {
    settings = s;
    planes = p;
    maintenance = m;
    weapons = w;
    menus = menu;
    items = i;
    scheduler = sch;
    text = t;
    access = new Access(t);
    this.limits = limits;
    archives = new AircraftArchiveCommands(p, sch, s, t);
  }

  public void execute(CommandSender sender, String[] args) {
    String sub = args.length == 0 ? "menu" : args[0].toLowerCase(Locale.ROOT);
    // 仅限制本插件的玩家命令；leave 不限速，避免异常状态下失去退出通道。
    if (sender instanceof Player player && !sub.equals("leave")
        && !limits.allow(player.getUniqueId(), PlayerRateLimits.Channel.COMMAND,
            settings.commandInterval())) {
      text.send(player, "rate-limited");
      return;
    }
    if (archives.execute(sender, sub, args)) return;
    if (sub.equals("reload")) {
      if (!access.permission(sender, "cloudaircraft.admin")) return;
      scheduler.async(
          () -> {
            String result;
            try {
              settings.reload();
              result = "reloaded";
            } catch (Exception e) {
              result = "config-error";
            }
            String message = result;
            if (sender instanceof Player player)
              scheduler.entity(player, () -> text.send(player, message));
            else scheduler.global(() -> text.send(sender, message));
          });
      return;
    }
    if (sub.equals("give")) {
      if (!access.permission(sender, "cloudaircraft.admin")) return;
      if (args.length != 3) {
        text.send(sender, "give-usage");
        return;
      }
      Player target = Bukkit.getPlayerExact(args[1]);
      if (target == null) {
        text.send(sender, "player-offline");
        return;
      }
      String type = args[2];
      scheduler.entity(
          target,
          () -> {
            try {
              var item =
                  settings.type(type) == null
                      ? items.item(type)
                      : items.token(type, UUID.randomUUID());
              planes.give(target, item);
              text.send(target, "received");
            } catch (Exception e) {
              text.send(target, "item-missing");
            }
          });
      return;
    }
    Player p = access.player(sender);
    if (p == null || !access.permission(sender, "cloudaircraft.use")) return;
    if (sub.equals("leave")) {
      planes.dismount(p);
      return;
    }
    if (sub.equals("menu") || sub.equals("list")) {
      menus.open(p, "hangar", null, 0);
      return;
    }
    if (sub.equals("catalog") || sub.equals("help")) {
      menus.open(p, sub, null, 0);
      return;
    }
    UUID id = planes.aboard(p.getUniqueId());
    int arg = 1;
    if (args.length > 1) {
      try {
        id = UUID.fromString(args[1]);
        arg = 2;
      } catch (IllegalArgumentException ignored) {
      }
    }
    if (id == null) {
      text.send(p, "select-plane");
      return;
    }
    switch (sub) {
      case "recover" -> planes.recover(p, id);
      case "boost" -> maintenance.boost(p, id);
      case "banner" -> maintenance.banner(p, id);
      case "seat" -> {
        if (args.length <= arg) {
          text.send(p, "seat-usage");
          return;
        }
        try {
          planes.switchSeat(p, id, Integer.parseInt(args[arg]) - 1);
        } catch (NumberFormatException ex) {
          text.send(p, "seat-usage");
        }
      }
      case "manage" -> menus.open(p, "manage", id, 0);
      case "engine" -> planes.engine(p, id);
      case "pack" -> planes.park(p, id);
      case "repair" -> maintenance.repair(p, id);
      case "cargo" -> menus.open(p, "cargo", id, 0);
      case "fuel" -> menus.open(p, "fuel", id, 0);
      case "upgrade" -> menus.open(p, "upgrades", id, 0);
      case "lock" -> maintenance.lock(p, id);
      case "fire" -> {
        if (args.length > arg) weapons.fire(p, id, args[arg]);
        else text.send(p, "fire-usage");
      }
      case "trust", "untrust" -> {
        if (args.length <= arg) {
          text.send(p, "trust-usage");
          return;
        }
        Player other = Bukkit.getPlayerExact(args[arg]);
        if (other == null) {
          text.send(p, "player-offline");
          return;
        }
        maintenance.trust(p, id, other.getUniqueId(), sub.equals("trust"));
      }
      default -> text.send(p, "usage");
    }
  }
}
