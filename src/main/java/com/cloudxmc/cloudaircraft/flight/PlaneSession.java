package com.cloudxmc.cloudaircraft.flight;

import com.cloudxmc.cloudaircraft.config.AircraftType;
import com.cloudxmc.cloudaircraft.scheduler.TaskHandle;
import com.cloudxmc.cloudaircraft.storage.PlaneData;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import kr.toxicity.model.api.tracker.EntityTracker;
import org.bukkit.entity.Slime;

/** data/flight/occupants 只由 base 所属线程修改；last 为供菜单/关闭读取的不可变快照。 */
public final class PlaneSession {
  public final Slime base;
  public final AircraftType type;
  public final EntityTracker tracker;
  public final AtomicBoolean busy = new AtomicBoolean();
  public final Map<UUID, Integer> occupants =
      new java.util.concurrent.ConcurrentHashMap<>(); // actor 修改；实体退休/停用并发清理也不会发生 CME。
  public PlaneData data;
  public volatile PlaneData last;
  public volatile FlightState flight;
  public com.cloudxmc.cloudaircraft.config.AircraftProperties properties;
  public double lastFlightY = Double.NaN;
  public float exhaustionPending;
  public int fuelNotice;
  public boolean gyroReadyNotice;
  public boolean engine;
  public long fuelRetryAt;
  /** 仅由机体拥有者累计；事务发布旧快照后，在首个非 busy tick 一次扣除。 */
  public double pendingDamage;
  public final AtomicBoolean lookPending = new AtomicBoolean();
  public volatile boolean closed;
  public UUID pilot;
  public TaskHandle tick;
  public long ticks, lastWeapon;
  public String steering = "", pitchAnimation = "";
  public boolean collisionPending;
  public long collisionRequest, boostUntil;
  public org.bukkit.Location collisionApproval;
  public CollisionBox.Motion collisionMotion;
  public long approvedUntil;

  public PlaneSession(Slime b, AircraftType t, EntityTracker tracker, PlaneData d) {
    base = b;
    type = t;
    this.tracker = tracker;
    data = d;
    last = d;
    flight = FlightState.stopped(d.yaw());
  }

  public boolean trusted(UUID u) {
    return data.owner().equals(u) || !data.locked() || data.trusted().contains(u);
  }

  public double fuelLimit() {
    return properties == null ? type.fuel() : Math.max(1, properties.boilers()) * 1000;
  }

  public int level(String key) {
    return data.upgrades().getOrDefault(key, 0);
  }
}
