package com.cloudxmc.cloudaircraft.flight;

import com.cloudxmc.cloudaircraft.scheduler.TaskScheduler;
import java.util.*;
import java.util.concurrent.atomic.*;
import java.util.function.Consumer;
import org.bukkit.*;
import org.bukkit.util.Vector;

/** 扫描机体体积及一个 tick 的前向包络；未知/非本区/未加载位置一律先停机，禁止强行读邻区。 */
public final class CollisionService {
  private final TaskScheduler scheduler;

  public CollisionService(TaskScheduler s) {
    scheduler = s;
  }

  public static final int CLEAR = 0, BLOCKED = 1, UNKNOWN = 2;

  public boolean blocked(Location at, Vector velocity, double radius) {
    return inspect(at, velocity, radius) != CLEAR;
  }

  private List<Location> probes(Location at, Vector velocity, double radius) {
    // 扫描整个一 tick 包络，不能只采样边角，否则细柱会穿过机翼。
    List<Location> result = new ArrayList<>();
    Location end = at.clone().add(velocity);
    int minX = (int) Math.floor(Math.min(at.getX(), end.getX()) - radius),
        maxX = (int) Math.floor(Math.max(at.getX(), end.getX()) + radius);
    int minZ = (int) Math.floor(Math.min(at.getZ(), end.getZ()) - radius),
        maxZ = (int) Math.floor(Math.max(at.getZ(), end.getZ()) + radius);
    int minY = (int) Math.floor(Math.min(at.getY(), end.getY()) + 0.15),
        maxY = (int) Math.floor(Math.max(at.getY(), end.getY()) + 2);
    for (int x = minX; x <= maxX; x++)
      for (int y = minY; y <= maxY; y++)
        for (int z = minZ; z <= maxZ; z++) result.add(new Location(at.getWorld(), x, y, z));
    return result;
  }

  public int inspect(Location at, Vector velocity, double radius) {
    boolean unknown = false;
    for (Location probe : probes(at, velocity, radius)) {
      if (!scheduler.owned(probe)) {
        unknown = true;
        continue;
      }
      if (!probe.getWorld().isChunkLoaded(probe.getBlockX() >> 4, probe.getBlockZ() >> 4)
          || probe.getBlock().getType().isSolid()) return BLOCKED;
    }
    return unknown ? UNKNOWN : CLEAR;
  }

  /** 按区块分组，将数值坐标交给各目标 Region 获取布尔碰撞快照；完成后由调用者回机体线程。 */
  public void query(Location at, Vector velocity, double radius, Consumer<Boolean> result) {
    Map<String, List<Location>> groups = new HashMap<>();
    for (Location p : probes(at, velocity, radius))
      groups
          .computeIfAbsent(
              (p.getBlockX() >> 4) + ":" + (p.getBlockZ() >> 4), key -> new ArrayList<>())
          .add(p);
    AtomicInteger remaining = new AtomicInteger(groups.size());
    AtomicBoolean blocked = new AtomicBoolean();
    for (List<Location> group : groups.values())
      scheduler.region(
          group.getFirst(),
          () -> {
            for (Location p : group)
              if (!scheduler.owned(p)
                  || !p.getWorld().isChunkLoaded(p.getBlockX() >> 4, p.getBlockZ() >> 4)
                  || p.getBlock().getType().isSolid()) {
                blocked.set(true);
                break;
              }
            if (remaining.decrementAndGet() == 0) result.accept(blocked.get());
          });
  }

  public boolean ground(Location at) {
    Location p = at.clone().subtract(0, 0.2, 0);
    return scheduler.owned(p)
        && p.getWorld().isChunkLoaded(p.getBlockX() >> 4, p.getBlockZ() >> 4)
        && (p.getBlock().getType().isSolid() || p.getBlock().getType() == Material.WATER);
  }

  /** 水面不是跑道；原版飞机使用 wasTouchingWater 单独计算浮力。 */
  public boolean solidGround(Location at) {
    Location p = at.clone().subtract(0, 0.2, 0);
    return scheduler.owned(p) && p.getWorld().isChunkLoaded(p.getBlockX() >> 4, p.getBlockZ() >> 4)
        && p.getBlock().getType().isSolid();
  }

  public double fluidHeight(Location at) {
    if (!scheduler.owned(at) || !at.getWorld().isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)) return 0;
    var block = at.getBlock();
    if (!block.isLiquid()) return 0;
    double height = 1;
    if (block.getBlockData() instanceof org.bukkit.block.data.Levelled level && level.getLevel() < 8)
      height = (8 - level.getLevel()) / 9.0;
    return Math.max(0, block.getY() + height - at.getY());
  }
}
