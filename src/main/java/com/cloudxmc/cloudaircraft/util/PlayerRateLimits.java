package com.cloudxmc.cloudaircraft.util;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.function.LongSupplier;
import java.util.concurrent.atomic.AtomicBoolean;

/** 每玩家固定大小的单调时钟窗口；锁内仅处理数值，不访问 Bukkit。 */
public final class PlayerRateLimits implements AutoCloseable {
  public enum Channel { COMMAND, OPERATION, MESSAGE, ACTION_BAR }
  private static final class Window {
    final long[] last = new long[Channel.values().length];
    final String[] keys = new String[last.length];
    final boolean[] used = new boolean[last.length];
  }
  private final ConcurrentMap<UUID, Window> windows = new ConcurrentHashMap<>();
  private final LongSupplier clock;
  private final AtomicBoolean closed = new AtomicBoolean();

  public PlayerRateLimits() { this(System::nanoTime); }
  public PlayerRateLimits(LongSupplier clock) { this.clock = clock; }

  public boolean allow(UUID player, Channel channel, long intervalMillis) {
    return allow(player, channel, "", intervalMillis, 0);
  }

  public boolean allow(UUID player, Channel channel, String key,
      long intervalMillis, long duplicateMillis) {
    if (closed.get()) return false;
    Window window = windows.computeIfAbsent(player, ignored -> new Window());
    int index = channel.ordinal();
    long now = clock.getAsLong();
    synchronized (window) {
      if (closed.get()) { windows.remove(player, window); return false; }
      long interval = Math.max(0, intervalMillis);
      if (key.equals(window.keys[index])) interval = Math.max(interval, duplicateMillis);
      if (window.used[index] && now - window.last[index] < interval * 1_000_000L)
        return false;
      window.used[index] = true;
      window.last[index] = now;
      window.keys[index] = key;
      return true;
    }
  }

  public void forget(UUID player) { windows.remove(player); }
  public int size() { return windows.size(); }
  public void close() { closed.set(true); windows.clear(); }
}
