package com.cloudxmc.cloudaircraft;

import com.cloudxmc.cloudaircraft.api.*;
import com.cloudxmc.cloudaircraft.command.*;
import com.cloudxmc.cloudaircraft.config.*;
import com.cloudxmc.cloudaircraft.gui.*;
import com.cloudxmc.cloudaircraft.integration.*;
import com.cloudxmc.cloudaircraft.listener.*;
import com.cloudxmc.cloudaircraft.manager.*;
import com.cloudxmc.cloudaircraft.scheduler.*;
import com.cloudxmc.cloudaircraft.storage.*;
import com.cloudxmc.cloudaircraft.text.*;
import com.cloudxmc.cloudaircraft.util.PlayerRateLimits;
import org.bukkit.event.HandlerList;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

public final class CloudAircraftPlugin extends JavaPlugin {
  private TaskScheduler scheduler;
  private PlaneStore store;
  private AircraftManager planes;
  private PlaceholderHook placeholders;
  private PlayerRateLimits limits;
  private IdleAircraftService idleAircraft;

  public void onEnable() {
    scheduler = new TaskScheduler(this);
    Settings settings = new Settings(this);
    try {
      settings.reload();
    } catch (Exception e) {
      try (var reader =
          new java.io.InputStreamReader(
              getResource("messages.yml"), java.nio.charset.StandardCharsets.UTF_8)) {
        getLogger()
            .severe(
                org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(reader)
                    .getString("config-load-error"));
      } catch (Exception ignored) {
      }
      getServer().getPluginManager().disablePlugin(this);
      return;
    }
    limits = new PlayerRateLimits();
    TextService text = new TextService(settings, limits);
    for (String dependency : new String[] {"BetterModel", "CraftEngine"})
      if (!getServer().getPluginManager().isPluginEnabled(dependency)) {
        getLogger()
            .severe(settings.message("dependency-missing").replace("<dependency>", dependency));
        getServer().getPluginManager().disablePlugin(this);
        return;
      }
    store =
        new PlaneStore(
            getDataFolder().toPath().resolve("aircraft"),
            getLogger(),
            settings.message("store-corrupt"),
            settings.message("store-write-error"));
    var items = new CraftEngineBridge(this);
    var models = new ModelBridge();
    planes = new AircraftManager(this, settings, scheduler, store, text, items, models);
    var maintenance = new MaintenanceService(settings, planes, items, text);
    var cargo = new CargoService(planes, text);
    var weapons = new WeaponService(this, planes, settings, scheduler, text, items);
    var menus = new MenuService(settings, text, planes, items, scheduler);
    planes.menu((p, id) -> menus.open(p, "manage", id, 0));
    var controls = new AircraftControls(planes, menus, weapons, settings, limits);
    planes.riderInteraction(controls::riderInteraction);
    planes.refresh(menus::refreshCurrent);
    var commands =
        new AircraftCommands(settings, planes, maintenance, weapons, menus, items, scheduler, text, limits);
    getCommand("aircraft").setExecutor(new AircraftCommandExecutor(commands));
    getCommand("aircraft").setTabCompleter(new AircraftTabCompleter(settings, planes));
    getServer()
        .getPluginManager()
        .registerEvents(
            new AircraftListener(planes, settings, items, menus, weapons, scheduler, text, controls, limits), this);
    getServer()
        .getPluginManager()
        .registerEvents(
            new MenuListener(
                menus,
                planes,
                maintenance,
                cargo,
                weapons,
                new SlotInteractionService(
                    settings, planes, new AircraftSlotInventory(settings, items), text, scheduler, limits),
                settings, limits),
            this);
    AircraftAPI api = new AircraftAPI(planes);
    getServer().getServicesManager().register(AircraftAPI.class, api, this, ServicePriority.Normal);
    if (getServer().getPluginManager().isPluginEnabled("PlaceholderAPI")) {
      placeholders = new PlaceholderHook(api, getDescription().getVersion());
      placeholders.register();
    }
    new VaultHook(this);
    planes.start();
    idleAircraft = new IdleAircraftService(settings, planes, scheduler, getLogger());
    idleAircraft.start();
    getLogger().info(settings.message("enabled"));
  }

  public void onDisable() {
    if (idleAircraft != null) { idleAircraft.close(); idleAircraft = null; }
    HandlerList.unregisterAll(this);
    getServer().getServicesManager().unregisterAll(this);
    if (placeholders != null) {
      placeholders.unregister();
      placeholders = null;
    }
    if (planes != null) planes.close();
    if (scheduler != null) scheduler.close();
    if (store != null) store.close();
    if (limits != null) limits.close();
    planes = null;
    scheduler = null;
    store = null;
    limits = null;
  }
}
