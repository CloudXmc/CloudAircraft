package com.cloudxmc.cloudaircraft.flight;

import com.cloudxmc.cloudaircraft.scheduler.TaskScheduler;
import java.util.*;
import java.util.concurrent.atomic.*;
import java.util.function.Consumer;
import java.util.concurrent.ConcurrentLinkedQueue;
import org.bukkit.*;
import org.bukkit.util.Vector;

/** 扫描机体体积及一个 tick 的前向包络；未知/非本区/未加载位置一律先停机，禁止强行读邻区。 */
public final class CollisionService {
  private final TaskScheduler scheduler;

  public CollisionService(TaskScheduler s) {
    scheduler = s;
  }

  public static final int CLEAR = 0, BLOCKED = 1, UNKNOWN = 2;

  private record BlockPoint(int x, int y, int z) {}

  private List<BlockPoint> points(CollisionBox box) {
    int minX=(int)Math.floor(box.minX()), maxX=(int)Math.floor(Math.nextDown(box.maxX()));
    int minY=(int)Math.floor(box.minY())-1, maxY=(int)Math.floor(Math.nextDown(box.maxY()));
    int minZ=(int)Math.floor(box.minZ()), maxZ=(int)Math.floor(Math.nextDown(box.maxZ()));
    if((long)(maxX-minX+1)*(maxY-minY+1)*(maxZ-minZ+1)>8192) return List.of();
    List<BlockPoint> result=new ArrayList<>();
    for(int x=minX;x<=maxX;x++) for(int y=minY;y<=maxY;y++) for(int z=minZ;z<=maxZ;z++)
      result.add(new BlockPoint(x,y,z));
    return result;
  }

  /** 返回 null 表示有未知区块；方块读取严格在该坐标拥有者内。 */
  private List<CollisionBox> shapes(World world, List<BlockPoint> points) {
    List<CollisionBox> result=new ArrayList<>();
    for(var p:points) {
      Location location=new Location(world,p.x,p.y,p.z);
      if(!scheduler.owned(location)||!world.isChunkLoaded(p.x>>4,p.z>>4)) return null;
      for(var b:location.getBlock().getCollisionShape().getBoundingBoxes())
        result.add(new CollisionBox(b.getMinX()+p.x,b.getMinY()+p.y,b.getMinZ()+p.z,
            b.getMaxX()+p.x,b.getMaxY()+p.y,b.getMaxZ()+p.z));
    }
    return List.copyOf(result);
  }

  public CollisionBox.Motion resolve(Location at, CollisionBox box, Vector velocity) {
    var points=points(box.sweep(velocity.getX(),velocity.getY(),velocity.getZ()));
    if(points.isEmpty()) return CollisionBox.Motion.UNKNOWN;
    var obstacles=shapes(at.getWorld(),points);
    return obstacles==null?CollisionBox.Motion.UNKNOWN:
        box.resolve(velocity.getX(),velocity.getY(),velocity.getZ(),obstacles);
  }

  public boolean space(Location at, String type) {
    var box=CollisionBox.aircraft(type,at.getX(),at.getY(),at.getZ());
    var points=points(box);
    var obstacles=points.isEmpty()?null:shapes(at.getWorld(),points);
    return obstacles!=null && obstacles.stream().noneMatch(box::overlaps);
  }

  public boolean supported(Location at, String type) {
    var box=CollisionBox.aircraft(type,at.getX(),at.getY(),at.getZ());
    var motion=resolve(at,box,new Vector(0,-.08,0));
    return motion.known() && motion.y()>-.08+1e-7;
  }

  /** 跨区只收集不可变碰撞形状；不等待邻区，调用方回机体拥有者应用一次结果。 */
  public void queryMotion(Location at, CollisionBox box, Vector velocity,
      Consumer<CollisionBox.Motion> result) {
    var points=points(box.sweep(velocity.getX(),velocity.getY(),velocity.getZ()));
    if(points.isEmpty()) { result.accept(CollisionBox.Motion.UNKNOWN); return; }
    Map<String,List<BlockPoint>> groups=new HashMap<>();
    for(var p:points) groups.computeIfAbsent((p.x>>4)+":"+(p.z>>4),k->new ArrayList<>()).add(p);
    var remaining=new AtomicInteger(groups.size());
    var failed=new AtomicBoolean();
    var obstacles=new ConcurrentLinkedQueue<CollisionBox>();
    World world=at.getWorld();
    double x=velocity.getX(), y=velocity.getY(), z=velocity.getZ();
    for(var group:groups.values()) {
      var first=group.getFirst();
      scheduler.region(new Location(world,first.x,first.y,first.z),()->{
        var snapshot=shapes(world,group);
        if(snapshot==null) failed.set(true); else obstacles.addAll(snapshot);
        if(remaining.decrementAndGet()==0)
          result.accept(failed.get()?CollisionBox.Motion.UNKNOWN:box.resolve(x,y,z,List.copyOf(obstacles)));
      });
    }
  }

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
