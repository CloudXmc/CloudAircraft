package com.cloudxmc.cloudaircraft.config;

import java.util.Map;

/** 原版 JSON 与升级计算后的不可变数值，不持有 Bukkit 活对象。 */
public record AircraftProperties(
    String id, Map<String, Float> values, int boilers, float inputSteps, float engineSteps) {
  public AircraftProperties { values = Map.copyOf(values); }
  public float get(String key) { return values.getOrDefault(key, 0f); }
  public boolean airplane() { return id.equals("biplane") || id.equals("bamboo_hopper"); }
  public boolean quadrocopter() { return id.equals("quadrocopter"); }
  public boolean gyrodyne() { return id.equals("gyrodyne"); }
}
