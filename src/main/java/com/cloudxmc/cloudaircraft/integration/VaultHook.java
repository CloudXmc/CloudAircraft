package com.cloudxmc.cloudaircraft.integration;

import org.bukkit.plugin.Plugin;

/** 经济适配扩展入口：当前原模组玩法不收取货币，不在飞行 tick 调用经济插件。 */
public final class VaultHook {
  private final boolean available;

  public VaultHook(Plugin plugin) {
    available = plugin.getServer().getPluginManager().isPluginEnabled("Vault");
  }

  public boolean available() {
    return available;
  }
}
