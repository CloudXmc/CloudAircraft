package com.cloudxmc.cloudaircraft.manager;

import com.cloudxmc.cloudaircraft.config.Settings;
import com.cloudxmc.cloudaircraft.scheduler.TaskScheduler;
import java.util.Comparator;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Logger;

/** 有界闲置清理；后台只筛不可变档案，实际删除由 manager 返回机体拥有者。 */
public final class IdleAircraftService implements AutoCloseable {
  private final Settings settings;
  private final AircraftManager planes;
  private final TaskScheduler scheduler;
  private final Logger log;
  private final AtomicBoolean open = new AtomicBoolean(true), scanning = new AtomicBoolean();

  public IdleAircraftService(Settings settings, AircraftManager planes, TaskScheduler scheduler, Logger log) {
    this.settings = settings; this.planes = planes; this.scheduler = scheduler; this.log = log;
  }

  public void start() { schedule(); }

  private void schedule() {
    if (!open.get()) return;
    scheduler.globalDelayed(() -> {
      if (!open.get()) return;
      scan();
      schedule();
    }, settings.idleCleanupInterval() * 20L);
  }

  public void scan() {
    if (!open.get() || !settings.idleCleanupEnabled() || !planes.ready()
        || !scanning.compareAndSet(false, true)) return;
    long cutoff = System.currentTimeMillis() - settings.idleCleanupDays() * 86_400_000L;
    scheduler.async(() -> {
      if (!open.get()) { scanning.set(false); return; }
      var selected = planes.records().stream().filter(d -> d.idle(cutoff))
          .sorted(Comparator.comparingLong(com.cloudxmc.cloudaircraft.storage.PlaneData::lastUsedAt))
          .limit(settings.idleCleanupBatch()).toList();
      var requests = selected.stream().map(d -> planes.delete(d.id(), cutoff).thenAccept(result -> {
        if (open.get() && result == AircraftManager.DeleteResult.DELETED)
          log.info(settings.message("idle-cleaned").replace("<id>", d.id().toString()));
      })).toArray(CompletableFuture[]::new);
      CompletableFuture.allOf(requests).whenComplete((v, error) -> scanning.set(false));
    });
  }

  public void close() { open.set(false); }
}
