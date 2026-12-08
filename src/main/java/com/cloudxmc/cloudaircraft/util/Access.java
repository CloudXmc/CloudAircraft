package com.cloudxmc.cloudaircraft.util;

import com.cloudxmc.cloudaircraft.text.TextService;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class Access {
  private final TextService text;

  public Access(TextService t) {
    text = t;
  }

  public boolean permission(CommandSender s, String node) {
    if (s.hasPermission(node)) return true;
    text.send(s, "no-permission");
    return false;
  }

  public Player player(CommandSender s) {
    if (s instanceof Player p) return p;
    text.send(s, "player-only");
    return null;
  }
}
