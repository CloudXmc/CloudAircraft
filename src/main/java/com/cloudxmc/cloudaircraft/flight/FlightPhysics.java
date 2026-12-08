package com.cloudxmc.cloudaircraft.flight;

import com.cloudxmc.cloudaircraft.config.AircraftType;

/** 纯数值积分；单位为方块/tick，与 Bukkit/Region 完全解耦。 */
public final class FlightPhysics {
  public FlightState step(
      AircraftType t,
      FlightState s,
      ControlInput input,
      boolean engine,
      boolean grounded,
      int engineLevel,
      int propellerLevel,
      int gyroLevel) {
    double throttle =
        clamp(s.throttle() + (input.forward() ? 0.012 : 0) - (input.backward() ? 0.02 : 0), 0, 1);
    if (!engine) throttle = 0;
    double max = t.maxSpeed() * (1 + engineLevel * 0.12) * (input.boost() ? 1.15 : 1);
    double target = engine ? max * throttle : 0;
    double speed =
        s.speed()
            + clamp(
                target - s.speed(),
                -t.acceleration() * 2,
                t.acceleration() * (1 + propellerLevel * 0.12));
    double heading = (((input.yaw() - s.yaw()) % 360) + 540) % 360 - 180;
    float yaw =
        s.yaw()
            + (float)
                (clamp(heading, -t.turn(), t.turn())
                    + ((input.right() ? 1 : 0) - (input.left() ? 1 : 0))
                        * t.turn()
                        * (t.hover() ? 1 : Math.max(0.25, speed / max)));
    float pitch =
        (float)
            (s.pitch()
                + clamp(
                    (input.up() ? -20 : input.down() ? 20 : clamp(input.pitch(), -40, 40)) - s.pitch(),
                    gyroLevel > 0 ? -0.65 : -2,
                    gyroLevel > 0 ? 0.65 : 2));
    double desired = 0;
    if (t.hover())
      desired =
          engine
              ? clamp(
                      (input.up() ? 1 : 0)
                          - (input.down() ? 1 : 0)
                          + Math.max(0, input.pitch()) / -40,
                      -1,
                      1)
                  * t.climb()
              : -0.12;
    else if (engine && speed > max * 0.35)
      // 显式抬升优先于观察视角；俯视查看跑道不能抵消空格。
      desired =
          input.up()
              ? t.climb()
              : input.down()
                  ? -t.climb()
                  : clamp(-Math.sin(Math.toRadians(pitch)) * speed, -t.climb(), t.climb());
    else desired = grounded ? 0 : -0.18;
    double vertical = s.vertical() + clamp(desired - s.vertical(), -0.025, 0.025);
    if (grounded && vertical < 0) vertical = 0;
    return new FlightState(Math.max(0, speed), vertical, yaw, pitch, throttle);
  }

  public static double clamp(double n, double a, double b) {
    return Math.max(a, Math.min(b, n));
  }
}
