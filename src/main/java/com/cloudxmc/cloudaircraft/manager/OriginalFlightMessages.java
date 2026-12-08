package com.cloudxmc.cloudaircraft.manager;

import com.cloudxmc.cloudaircraft.config.Settings;
import com.cloudxmc.cloudaircraft.flight.*;
import java.util.Locale;

/** EngineVehicle 原版燃料状态通知；不再向玩家展示自创速度/耐久仪表条。 */
public final class OriginalFlightMessages {
  private final Settings settings;
  public OriginalFlightMessages(Settings settings) { this.settings = settings; }

  public String update(PlaneSession s, ControlInput input, double utilization) {
    if (s.pilot == null) { s.fuelNotice = 0; s.gyroReadyNotice = false; return null; }
    String kind = s.properties.gyrodyne() ? "fat" : "fuel";
    boolean low = !s.properties.gyrodyne() && !(input.creative() && !settings.burnCreative())
        && BoilerState.low(BoilerState.read(s.data, s.properties.boilers()));
    if (utilization > 0 && low) {
      if (s.fuelNotice != 3) { s.fuelNotice = 3; return settings.original("immersive_aircraft." + kind + ".low"); }
    } else if (utilization > 0) s.fuelNotice = 2;
    else if (s.fuelNotice != 1) {
      String suffix = s.fuelNotice == 2 ? "out" : "none";
      s.fuelNotice = 1;
      return settings.original("immersive_aircraft." + kind + "." + suffix);
    }
    if (s.properties.gyrodyne() && utilization > 0) {
      if (s.flight.throttle() < 1)
        return String.format(Locale.ROOT, settings.original("immersive_aircraft.gyrodyne_target"),
            (int) (s.flight.throttle() * 100 + 0.5));
      if (!s.gyroReadyNotice) {
        s.gyroReadyNotice = true;
        return settings.original("immersive_aircraft.gyrodyne_target_reached");
      }
    }
    return null;
  }
}
