package com.cloudxmc.cloudaircraft.command;

import org.bukkit.command.*;

public final class AircraftCommandExecutor implements CommandExecutor {
  private final AircraftCommands commands;

  public AircraftCommandExecutor(AircraftCommands c) {
    commands = c;
  }

  public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
    commands.execute(sender, args);
    return true;
  }
}
