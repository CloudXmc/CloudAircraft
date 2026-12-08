package com.cloudxmc.cloudaircraft.flight;

import com.cloudxmc.cloudaircraft.storage.PlaneData;
import java.util.*;

/** 原版 EngineVehicle 的独立锅炉燃烧时长及利用率；不接触活物品/库存。 */
public final class BoilerState {
  public static final int TARGET = 1000, LOW = 900;
  private BoilerState() {}

  public static List<Integer> read(PlaneData data, int count) {
    if (count == 0) return List.of();
    List<Integer> values = new ArrayList<>(data.boilerFuel());
    // 旧版只有一个总量，只迁移至首个锅炉一次，不将旧燃料复制到每个锅炉。
    if (values.isEmpty()) values.add((int) Math.ceil(data.fuel()));
    while (values.size() < count) values.add(0);
    if (values.size() > count) throw new IllegalArgumentException("boiler count");
    return List.copyOf(values);
  }

  public static boolean low(List<Integer> values) {
    return values.stream().noneMatch(v -> v > LOW);
  }

  public static double utilization(List<Integer> values) {
    if (values.isEmpty()) return 1;
    return (double) values.stream().filter(v -> v > 0).count() / values.size() * (low(values) ? 0.75f : 1);
  }

  /** 原版每次随机决定是否消耗不足一 tick 的部分，所有锅炉一起减同样的量。 */
  public static List<Integer> consume(List<Integer> values, float consumption, float random) {
    int whole = (int) consumption;
    int amount = whole + (random < consumption - whole ? 1 : 0);
    if (amount == 0) return values;
    return values.stream().map(v -> Math.max(0, v - amount)).toList();
  }
}
