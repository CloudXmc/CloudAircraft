package com.cloudxmc.cloudaircraft.command;

import com.cloudxmc.cloudaircraft.config.Settings;
import com.cloudxmc.cloudaircraft.manager.AircraftManager;
import java.util.*;
import org.bukkit.Bukkit;
import org.bukkit.command.*;
import org.bukkit.entity.Player;

public final class AircraftTabCompleter implements TabCompleter {
  private final Settings config;
  private final AircraftManager planes;

  public AircraftTabCompleter(Settings c, AircraftManager p) {
    config = c;
    planes = p;
  }

  public List<String> onTabComplete(
      CommandSender sender, Command command, String label, String[] args) {
    List<String> choices = new ArrayList<>();
    if (args.length == 1) {
      choices.addAll(
          List.of(
              "menu", "help", "catalog", "manage", "engine", "pack", "repair", "cargo", "fuel",
              "upgrade", "lock", "trust", "untrust", "fire", "leave", "seat", "boost", "banner",
              "recover"));
      if (sender.hasPermission("cloudaircraft.admin")) choices.addAll(List.of("give", "reload"));
    } else if (args[0].equalsIgnoreCase("give") && sender.hasPermission("cloudaircraft.admin")) {
      if (args.length == 2) Bukkit.getOnlinePlayers().forEach(p -> choices.add(p.getName()));
      else if (args.length == 3) {
        choices.addAll(config.types().keySet());
        choices.addAll(com.cloudxmc.cloudaircraft.manager.MaintenanceService.UPGRADE_KEYS.keySet());
        choices.addAll(List.of("hull", "engine", "propeller", "sail", "boiler", "telescope"));
      }
    } else if (args.length == 2 && sender instanceof Player p)
      planes.owned(p.getUniqueId()).forEach(d -> choices.add(d.id().toString()));
    if ((args[0].equalsIgnoreCase("trust") || args[0].equalsIgnoreCase("untrust"))
        && args.length >= 2) Bukkit.getOnlinePlayers().forEach(p -> choices.add(p.getName()));
    if (args[0].equalsIgnoreCase("fire") && args.length >= 2)
      choices.addAll(List.of("heavy_crossbow", "rotary_cannon", "bomb_bay"));
    if (args[0].equalsIgnoreCase("seat") && args.length >= 2)
      choices.addAll(List.of("1", "2", "3", "4", "5", "6"));
    String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);
    return choices.stream()
        .filter(s -> s.toLowerCase(Locale.ROOT).startsWith(prefix))
        .distinct()
        .sorted()
        .toList();
  }
}
