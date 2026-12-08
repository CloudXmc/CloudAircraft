package com.cloudxmc.cloudaircraft.config;

import java.util.List;
import java.util.Map;

/** 配置快照；挂点坐标只含数值，不持有 World 或 Entity。 */
public record AircraftType(
    String id,
    String name,
    String model,
    boolean hover,
    int seats,
    int cargo,
    double maxSpeed,
    double acceleration,
    double turn,
    double climb,
    double fuel,
    double burn,
    double health,
    double radius,
    int weapons,
    int upgradeSlots,
    int bannerSlots,
    boolean booster,
    List<Map<String, List<WeaponMount>>> mounts) {
  public AircraftType {
    mounts = List.copyOf(mounts);
  }

  public double fuelCapacity(int tankLevel) {
    return fuel * (1 + Math.max(0, tankLevel) * 0.3);
  }
}
