package com.cloudxmc.cloudaircraft.manager;

import com.cloudxmc.cloudaircraft.config.Settings;
import com.cloudxmc.cloudaircraft.flight.*;
import com.cloudxmc.cloudaircraft.integration.CraftEngineBridge;
import com.cloudxmc.cloudaircraft.scheduler.TaskScheduler;
import com.cloudxmc.cloudaircraft.storage.*;
import com.cloudxmc.cloudaircraft.util.ItemCodec;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BooleanSupplier;
import org.bukkit.inventory.ItemStack;

/** 原版 EngineVehicle.consumeFuel/refuel 的持久化适配；仅由机体拥有者调用。 */
public final class OriginalFuelService {
  private final Settings settings;
  private final CraftEngineBridge items;
  private final PlaneStore store;
  private final TaskScheduler scheduler;
  private final BooleanSupplier open;
  public OriginalFuelService(Settings settings, CraftEngineBridge items, PlaneStore store,
      TaskScheduler scheduler, BooleanSupplier open) {
    this.settings = settings; this.items = items; this.store = store; this.scheduler = scheduler; this.open = open;
  }

  public double utilization(PlaneSession s, ControlInput input) {
    if (s.properties.gyrodyne()) return s.pilot == null || input.food() > 5 ? 1 : 0;
    if (settings.fuelConsumption() == 0 || input.creative() && !settings.burnCreative()) return 1;
    return BoilerState.utilization(BoilerState.read(s.data, s.properties.boilers()));
  }

  public void tick(PlaneSession s) {
    int count = s.properties.boilers();
    if (count == 0) return;
    List<Integer> fuel = new ArrayList<>(BoilerState.consume(
        BoilerState.read(s.data, count), (float) s.flight.throttle() * s.properties.get("fuel")
            * settings.fuelConsumption(), ThreadLocalRandom.current().nextFloat()));
    // consume 在 refuel 前，与原版 EngineVehicle.tick 保持顺序。
    s.data = s.data.withBoilers(fuel);
    if (s.pilot == null || s.ticks < s.fuelRetryAt) return;
    Map<String, String> slots = new HashMap<>(s.data.slots());
    boolean changed = false;
    for (int index = 0; index < count; index++) {
      String key = "boiler:" + index;
      ItemStack stack = ItemCodec.decode(slots.getOrDefault(key, ""));
      while (fuel.get(index) <= BoilerState.TARGET && stack != null && !stack.getType().isAir()) {
        int ticks = items.id(stack) == null ? settings.fuelValue(stack.getType().name()) : 0;
        if (ticks <= 0) break;
        var remainder = stack.getType().getCraftingRemainingItem();
        stack.setAmount(stack.getAmount() - 1);
        if (stack.getAmount() <= 0) stack = remainder == null ? null : new ItemStack(remainder);
        fuel.set(index, fuel.get(index) + ticks);
        changed = true;
      }
      slots.put(key, ItemCodec.encode(stack));
    }
    if (!changed || !s.busy.compareAndSet(false, true)) return;
    PlaneData next = s.data.withBoilers(fuel).withSlots(slots);
    store.save(next).whenComplete((v, error) -> scheduler.entity(s.base, () -> {
      if (!open.getAsBoolean() || s.closed) return;
      if (error == null) { s.data = next; s.last = next; }
      else s.fuelRetryAt = s.ticks + 100;
      s.busy.set(false);
    }));
  }
}
