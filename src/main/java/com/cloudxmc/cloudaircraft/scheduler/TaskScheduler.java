package com.cloudxmc.cloudaircraft.scheduler;

import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import org.bukkit.*;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;

/** Folia 调度唯一入口；业务只访问自己所属实体/区域，异步任务不接触 Bukkit 活对象。 */
public final class TaskScheduler implements AutoCloseable {
  private static boolean folia;
  private static boolean detected;
  private final Plugin plugin;
  private final Set<TaskHandle> tasks = ConcurrentHashMap.newKeySet();
  private final AtomicBoolean open = new AtomicBoolean(true);

  public TaskScheduler(Plugin plugin) {
    this.plugin = plugin;
    detect();
  }

  private static synchronized void detect() {
    if (detected) return;
    try {
      Class.forName("io.papermc.paper.threadedregions.RegionizedServer");
      folia = true;
    } catch (ClassNotFoundException ignored) {
      folia = false;
    }
    detected = true;
  }

  public boolean owned(Entity e) {
    return folia ? Bukkit.isOwnedByCurrentRegion(e) : Bukkit.isPrimaryThread();
  }

  public boolean owned(Location l) {
    return folia ? Bukkit.isOwnedByCurrentRegion(l) : Bukkit.isPrimaryThread();
  }

  public void entity(Entity e, Runnable r) {
    entity(e, r, () -> {});
  }

  public void entity(Entity e, Runnable r, Runnable retired) {
    if (!open.get()) return;
    AtomicBoolean delivered = new AtomicBoolean();
    Runnable retireOnce =
        () -> {
          if (delivered.compareAndSet(false, true) && open.get()) retired.run();
        };
    if (folia) {
      var task =
          e.getScheduler()
              .runDelayed(
                  plugin,
                  t -> {
                    if (delivered.compareAndSet(false, true) && open.get()) r.run();
                  },
                  retireOnce,
                  1);
      if (task == null) retireOnce.run();
    } else
      Bukkit.getScheduler()
          .runTaskLater(
              plugin,
              () -> {
                if (open.get() && e.isValid()) {
                  if (delivered.compareAndSet(false, true)) r.run();
                } else retireOnce.run();
              },
              1);
  }

  public TaskHandle repeat(Entity e, Runnable r, Runnable retired) {
    if (!open.get()) return () -> {};
    final TaskHandle[] holder = new TaskHandle[1];
    TaskHandle task;
    if (folia) {
      var t =
          e.getScheduler()
              .runAtFixedRate(
                  plugin,
                  x -> {
                    if (open.get()) r.run();
                  },
                  () -> {
                    if (holder[0] != null) tasks.remove(holder[0]);
                    retired.run();
                  },
                  1,
                  1);
      task = t == null ? () -> {} : t::cancel;
    } else {
      var t =
          Bukkit.getScheduler()
              .runTaskTimer(
                  plugin,
                  () -> {
                    if (open.get() && e.isValid()) r.run();
                  },
                  1,
                  1);
      task = t::cancel;
    }
    holder[0] = task;
    tasks.add(task);
    return () -> {
      task.cancel();
      tasks.remove(task);
    };
  }

  public void region(Location l, Runnable r) {
    if (!open.get()) return;
    if (folia)
      Bukkit.getRegionScheduler()
          .runDelayed(
              plugin,
              l,
              t -> {
                if (open.get()) r.run();
              },
              1);
    else
      Bukkit.getScheduler()
          .runTaskLater(
              plugin,
              () -> {
                if (open.get()) r.run();
              },
              1);
  }

  public void global(Runnable r) {
    if (!open.get()) return;
    if (folia)
      Bukkit.getGlobalRegionScheduler()
          .run(
              plugin,
              t -> {
                if (open.get()) r.run();
              });
    else
      Bukkit.getScheduler()
          .runTask(
              plugin,
              () -> {
                if (open.get()) r.run();
              });
  }

  public void globalDelayed(Runnable r, long ticks) {
    if (!open.get()) return;
    long delay = Math.max(1, ticks);
    if (folia)
      Bukkit.getGlobalRegionScheduler()
          .runDelayed(
              plugin,
              t -> {
                if (open.get()) r.run();
              },
              delay);
    else
      Bukkit.getScheduler()
          .runTaskLater(
              plugin,
              () -> {
                if (open.get()) r.run();
              },
              delay);
  }

  public void async(Runnable r) {
    if (!open.get()) return;
    if (folia)
      Bukkit.getAsyncScheduler()
          .runNow(
              plugin,
              t -> {
                if (open.get()) r.run();
              });
    else
      Bukkit.getScheduler()
          .runTaskAsynchronously(
              plugin,
              () -> {
                if (open.get()) r.run();
              });
  }

  public CompletableFuture<Boolean> teleport(Entity e, Location l) {
    return e.teleportAsync(l);
  }

  /** 依赖在本插件后卸载；停用时借用依赖的官方实体调度入口完成一次所属线程清理。 */
  public void cleanup(Entity e, Runnable cleanup) {
    if (owned(e)) {
      cleanup.run();
      return;
    }
    Plugin dependency = Bukkit.getPluginManager().getPlugin("BetterModel");
    if (dependency == null || !dependency.isEnabled()) return;
    if (folia) e.getScheduler().runDelayed(dependency, t -> cleanup.run(), () -> {}, 1);
    else Bukkit.getScheduler().runTask(dependency, cleanup);
  }

  public void close() {
    open.set(false);
    tasks.forEach(TaskHandle::cancel);
    tasks.clear();
    if (folia) {
      Bukkit.getGlobalRegionScheduler().cancelTasks(plugin);
      Bukkit.getAsyncScheduler().cancelTasks(plugin);
    } else Bukkit.getScheduler().cancelTasks(plugin);
  }
}
