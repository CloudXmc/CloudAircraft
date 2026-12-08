package com.cloudxmc.cloudaircraft.storage;

import java.util.*;

/** 唯一机体身份；ITEM/ACTIVE/DESTROYED 防止复制物品重复生成同一架飞机。 */
public record PlaneData(
    UUID id,
    UUID owner,
    String type,
    String status,
    String world,
    double x,
    double y,
    double z,
    float yaw,
    double fuel,
    double health,
    boolean locked,
    Set<UUID> trusted,
    Map<String, Integer> upgrades,
    List<String> cargo,
    String dye,
    String banner,
    Map<String, String> slots,
    List<Integer> boilerFuel) {
  public PlaneData {
    Objects.requireNonNull(id);
    Objects.requireNonNull(owner);
    if (type == null
        || !type.matches("[a-z0-9_]{1,64}")
        || !Set.of("ITEM", "ACTIVE", "DESTROYED").contains(status)
        || world == null
        || world.length() > 128) throw new IllegalArgumentException("identity");
    if (!Double.isFinite(x)
        || !Double.isFinite(y)
        || !Double.isFinite(z)
        || !Float.isFinite(yaw)
        || Math.abs(x) > 30000000
        || Math.abs(z) > 30000000
        || Math.abs(y) > 4096
        || !Double.isFinite(fuel)
        || fuel < 0
        || fuel > 1000000
        || !Double.isFinite(health)
        || health < 0
        || health > 100000) throw new IllegalArgumentException("values");
    trusted = Set.copyOf(trusted);
    upgrades = Map.copyOf(upgrades);
    cargo = List.copyOf(cargo);
    banner = banner == null ? "" : banner;
    slots = slots == null ? Map.of() : Map.copyOf(slots);
    boilerFuel = boilerFuel == null ? List.of() : List.copyOf(boilerFuel);
    if (boilerFuel.size() > 12 || boilerFuel.stream().anyMatch(v -> v < 0 || v > 1000000))
      throw new IllegalArgumentException("boilerFuel");
    if (slots.size() > 64
        || slots.entrySet().stream()
            .anyMatch(
                e ->
                    !e.getKey().matches("(boiler|upgrade|weapon|dye|booster):[0-9]{1,2}")
                        || e.getValue().length() > 1048576))
      throw new IllegalArgumentException("slots");
    if (trusted.size() > 32
        || upgrades.size() > 32
        || upgrades.values().stream().anyMatch(v -> v < 0 || v > 12)
        || cargo.size() > 108
        || cargo.stream().anyMatch(v -> v.length() > 1048576)
        || banner.length() > 1048576
        || dye == null
        || !dye.matches("[a-z_]{1,20}")) throw new IllegalArgumentException("capacity");
  }

  public PlaneData(
      UUID id,
      UUID owner,
      String type,
      String status,
      String world,
      double x,
      double y,
      double z,
      float yaw,
      double fuel,
      double health,
      boolean locked,
      Set<UUID> trusted,
      Map<String, Integer> upgrades,
      List<String> cargo,
      String dye,
      String banner) {
    this(
        id, owner, type, status, world, x, y, z, yaw, fuel, health, locked, trusted, upgrades,
        cargo, dye, banner, Map.of(), List.of());
  }

  /** 兼容 1.0.11 的公开构造器与旧 Gson 记录。 */
  public PlaneData(UUID id, UUID owner, String type, String status, String world,
      double x, double y, double z, float yaw, double fuel, double health, boolean locked,
      Set<UUID> trusted, Map<String, Integer> upgrades, List<String> cargo, String dye,
      String banner, Map<String, String> slots) {
    this(id, owner, type, status, world, x, y, z, yaw, fuel, health, locked, trusted, upgrades,
        cargo, dye, banner, slots, List.of());
  }

  public PlaneData withBoilers(List<Integer> values) {
    return new PlaneData(id, owner, type, status, world, x, y, z, yaw,
        values.stream().mapToInt(Integer::intValue).sum(), health, locked, trusted,
        upgrades, cargo, dye, banner, slots, values);
  }

  public PlaneData withSlots(Map<String, String> slots) {
    return new PlaneData(
        id, owner, type, status, world, x, y, z, yaw, fuel, health, locked, trusted, upgrades,
        cargo, dye, banner, slots, boilerFuel);
  }

  public PlaneData at(String status, String world, double x, double y, double z, float yaw) {
    return new PlaneData(
        id, owner, type, status, world, x, y, z, yaw, fuel, health, locked, trusted, upgrades,
        cargo, dye, banner, slots, boilerFuel);
  }

  public PlaneData values(
      double fuel,
      double health,
      boolean locked,
      Set<UUID> trusted,
      Map<String, Integer> upgrades,
      List<String> cargo,
      String dye) {
    return new PlaneData(
        id, owner, type, status, world, x, y, z, yaw, fuel, health, locked, trusted, upgrades,
        cargo, dye, banner, slots, fuel == this.fuel ? boilerFuel : List.of());
  }

  public PlaneData withBanner(String banner) {
    return new PlaneData(
        id, owner, type, status, world, x, y, z, yaw, fuel, health, locked, trusted, upgrades,
        cargo, dye, banner, slots, boilerFuel);
  }
}
