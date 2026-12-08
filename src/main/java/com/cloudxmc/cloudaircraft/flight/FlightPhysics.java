package com.cloudxmc.cloudaircraft.flight;

import com.cloudxmc.cloudaircraft.config.*;
import java.util.Map;

/** 改编自 Immersive Aircraft 原版物理；对应方法和快照指纹见 ORIGINAL_BASELINE.json（GPL-3.0）。 */
public final class FlightPhysics {
  private record V(double x, double y, double z) {
    V add(V v) { return new V(x + v.x, y + v.y, z + v.z); }
    V scale(double n) { return new V(x * n, y * n, z * n); }
    double dot(V v) { return x * v.x + y * v.y + z * v.z; }
    double length() { return Math.sqrt(dot(this)); }
    V normal() { double n = length(); return n < 1.0E-4 ? new V(0, 0, 0) : scale(1 / n); }
    V lerp(V v, double n) { return scale(1 - n).add(v.scale(n)); }
  }

  private static V forward(AircraftProperties p, float yaw, float pitch) {
    double y = Math.toRadians(yaw), x = p.airplane() ? Math.toRadians(pitch) : 0;
    return new V(-Math.sin(y) * Math.cos(x), -Math.sin(x), Math.cos(y) * Math.cos(x));
  }

  private static float wrap(float value) { return value - (float) Math.floor((value + 180f) / 360f) * 360f; }

  private static double lift(AircraftProperties p, V direction, V v, double speedFactor) {
    double forwardSpeed = Math.max(0, direction.dot(v));
    double alignment = clamp(direction.dot(v.normal()), 0, 1);
    return Math.min(1, forwardSpeed * p.get("lift") * 10 * speedFactor) * alignment;
  }

  private static double gravity(AircraftProperties p, V d, V v, float power, FlightEnvironment e) {
    if (p.airplane()) {
      if (p.id().equals("bamboo_hopper") && e.fluidHeight() > 0) return -0.04 * e.fluidHeight();
      return (1 - lift(p, d, v, 1 - Math.abs(d.y))) * (double) 0.04f;
    }
    return e.water() && !p.gyrodyne() ? -0.04f : (1 - power) * (double) 0.04f;
  }

  private static double noise(double t) {
    double n = 0;
    for (int i = 0; i < 5; i++) { n += Math.cos(t); t *= 1.3; }
    return n;
  }

  public FlightState step(AircraftProperties p, FlightState s, ControlInput i, FlightEnvironment e) {
    float x = s.xInput(), y = s.yInput(), z = s.zInput();
    float pitch = s.pitch(), yaw = s.yaw(), target = (float) s.throttle();
    float water = (float) clamp(s.waterLevel() + (e.water() ? 0.05f : -0.05f), 0, 1);
    float roll = e.grounded() ? s.roll() * 0.9f : -x * p.get("rollFactor") * (1 - s.waterLevel());
    float power = (float) (s.enginePower() * Math.sqrt(e.utilization()));
    V v = new V(s.vx(), s.vertical(), s.vz()), d = forward(p, yaw, pitch);

    // AircraftEntity.updateVelocity：先滑翔，再转换动量、摩擦及重力，最后处理控制输入。
    if (p.get("glideFactor") > 0 && e.heightLoss() != 0) {
      double acceleration = e.heightLoss() * p.get("glideFactor") * (1 - Math.abs(d.y));
      if (p.airplane()) {
        double limit = Math.max(0, gravity(p, d, v, power, e)) * Math.abs(d.y);
        acceleration = clamp(acceleration, -limit, limit);
      }
      v = v.add(d.scale(acceleration));
    }
    if (!p.quadrocopter()) {
      V convert = p.airplane() ? v : new V(v.x, 0, v.z);
      double drag = Math.abs(d.dot(convert.normal()));
      double factor = p.get("lift") * (p.airplane() ? lift(p, d, v, 1) : 1);
      V out = convert.normal().lerp(d, factor)
          .scale(convert.length() * (drag * p.get("friction") + (1 - p.get("friction"))));
      v = p.airplane() ? out : new V(out.x, v.y, out.z);
    }
    float decay = 1 - p.get("friction");
    double g = gravity(p, d, v, power, e);
    if (e.lava()) { g *= 0.125; decay = p.get("lavaFriction"); }
    else if (e.water()) { g *= 0.25; decay = p.get("waterFriction"); }
    else if (e.grounded()) {
      if (!e.pilot()) decay = 0.75f;
      else {
        float weight = (float) clamp(g / 0.04f, 0, 1);
        float upgrade = Math.min(1, p.get("acceleration") * 0.5f);
        decay = (p.get("groundFriction") * weight + (1 - weight)) * (1 - upgrade) + upgrade;
      }
    }
    v = new V(v.x * decay * p.get("horizontalDecay"),
        v.y * decay * p.get("verticalDecay") - g, v.z * decay * p.get("horizontalDecay"));
    float rotationDecay = decay * p.get("rotationDecay");
    x *= rotationDecay;
    z *= rotationDecay;
    if (e.grounded())
      pitch = wrap((pitch + p.get("groundPitch")) * 0.9f - p.get("groundPitch"));
    if (!e.grounded() && !e.water()) {
      float strength = (float) ((e.clearWind() + v.length())
          + e.rain() * e.thunderWind() + e.thunder() * e.rainWind()) * p.get("wind");
      float wx = (float) (noise(e.ticks() / 20.0 / p.get("mass")) * strength);
      float wz = (float) (noise(e.ticks() / 21.0 / p.get("mass")) * strength);
      pitch = wrap(pitch + wx);
      yaw += wz;
      v = v.add(new V(wx * 0.005f, 0, wz * 0.005f));
    }
    if (p.id().equals("bamboo_hopper") && e.water())
      pitch = wrap((pitch + p.get("groundPitch")) * 0.9f - p.get("groundPitch"));
    if (e.boostTicks() > 0)
      v = v.add(forward(p, yaw, pitch).scale(0.05f * e.boostTicks() / 100f));

    // 原版默认键盘控制：A/D 偏航，W/S 俯仰；四旋翼另有随头部转向和横移。
    if (!p.airplane() || e.pilot()) {
      if (!p.quadrocopter()) yaw -= p.get("yawSpeed") * x;
      if (!e.grounded()) pitch = wrap(pitch + p.get("pitchSpeed") * z);
      pitch = wrap(pitch * (1 - p.get("stabilizer")));
    }
    float verticalInput = e.pilot() ? (i.up() ? 1 : 0) - (i.down() ? 1 : 0) : 0;
    if (p.airplane() && e.pilot()) {
      if (verticalInput != 0) {
        float next = (float) clamp(target + 0.1f * verticalInput, 0, 1);
        if (e.utilization() > 0 || next == 0) target = next;
      }
      float brake = Math.max(0, -verticalInput);
      if (brake > 0) v = v.scale(1 + brake * (p.get("brakeFactor") - 1));
      d = forward(p, yaw, pitch);
      float engineSpeed = p.get("engineSpeed");
      float thrust = (float) (Math.pow(power, 2) * engineSpeed * 1.25f);
      float maxSpeed = engineSpeed * 500;
      if (maxSpeed > 0) thrust *= (float) clamp((1 - Math.max(0, v.dot(d)) * 20 / maxSpeed) / 0.25, 0, 1);
      if (e.grounded()) thrust *= 0.75f;
      if (e.grounded() && target < 1)
        thrust = p.get("pushSpeed") / (1 + (float) v.length() * 5) * z * (1 - power);
      v = v.add(d.scale(thrust));
    } else if (p.airplane()) {
      // 原版 AirplaneEntity 无乘客直接 return，不进入旋翼机控制分支。
    } else if (p.gyrodyne()) {
      if (target < 1) {
        float next = (float) clamp(target + s.lastZ() * 0.05f - 0.035f, 0, 1);
        if (e.utilization() > 0 || next == 0) target = next;
        if (target == 1 && e.grounded()) v = v.add(new V(0, 0.25f, 0));
      }
      double ry = Math.toRadians(yaw), rp = Math.toRadians(pitch);
      double rr = Math.toRadians(roll), cr = Math.cos(rr), sr = Math.sin(rr);
      double vertical = power * p.get("verticalSpeed") * y;
      v = v.add(new V(-Math.cos(ry) * sr - Math.sin(ry) * Math.sin(rp) * cr,
          Math.cos(rp) * cr, -Math.sin(ry) * sr + Math.cos(ry) * Math.sin(rp) * cr).scale(vertical));
      float thrust = (float) (Math.pow(power, 2) * p.get("engineSpeed")) * (float) Math.sin(rp);
      if (e.grounded() && target < 1)
        thrust = p.get("pushSpeed") / (1 + (float) v.length() * 5) * z * (z > 0 ? 1f : 0.5f) * power;
      v = v.add(forward(p, yaw, pitch).scale(thrust));
    } else {
      if (e.pilot() && e.utilization() > 0) target = 1;
      v = v.add(new V(0, power * p.get("verticalSpeed") * y, 0));
      if (p.quadrocopter() && e.pilot()) {
        float diff = i.yaw() - yaw;
        if (diff > 180) diff -= 360; else if (diff < -180) diff += 360;
        diff *= p.get("yawSpeed");
        if (Math.abs(diff) < 60) yaw += diff;
      }
      float thrust = (float) (Math.pow(power, 5) * p.get("engineSpeed"));
      if (p.quadrocopter()) {
        double ry = Math.toRadians(yaw);
        v = v.add(new V(Math.cos(ry), 0, Math.sin(ry)).scale(thrust * x));
      }
      v = v.add(forward(p, yaw, pitch).scale(thrust * z));
    }
    float rawX = e.pilot() ? (i.left() ? 1 : 0) - (i.right() ? 1 : 0) : 0;
    float rawZ = e.pilot() ? (i.forward() ? 1 : 0) - (i.backward() ? 1 : 0) : 0;
    float fraction = 1 / p.inputSteps();
    x = x * (1 - fraction) + rawX * fraction;
    y = y * (1 - fraction) + verticalInput * fraction;
    z = z * (1 - fraction) + rawZ * fraction;
    if (!e.pilot()) target = 0;
    float engineFraction = p.get("acceleration") / p.engineSteps();
    float smooth = s.enginePower() * (1 - engineFraction)
        + target * (e.submerged() && !p.id().equals("bamboo_hopper") ? 0.1f : 1) * engineFraction;
    if (e.grounded() && v.y < 0) v = new V(v.x, 0, v.z);
    return new FlightState(v.x, v.y, v.z, yaw, pitch, target, smooth, x, y, z, rawZ, roll, water);
  }

  /** 保留旧数值 API 签名；语义现按原版控制及升级，新的机体循环使用完整属性入口。 */
  @Deprecated
  public FlightState step(AircraftType t, FlightState s, ControlInput i, boolean engine,
      boolean grounded, int engineLevel, int propellerLevel, int gyroLevel) {
    return step(LegacyRegistry.VALUE.properties(t.id(), Map.of("engine", engineLevel,
        "propeller", propellerLevel, "gyro", gyroLevel)), s, i,
        new FlightEnvironment(true, grounded, false, false, false, 0, 0, engine ? 1 : 0,
            1, 0, 0, 0, 1, 3, 3));
  }
  private static final class LegacyRegistry { static final OriginalAircraftRegistry VALUE = new OriginalAircraftRegistry(); }

  public static double clamp(double n, double a, double b) {
    return Math.max(a, Math.min(b, n));
  }
}
