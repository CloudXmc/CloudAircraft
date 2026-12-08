package com.cloudxmc.cloudaircraft.flight;

/** 原版积分所需的完整速度向量及插值状态，跨线程只发布不可变快照。 */
public record FlightState(
    double vx, double vertical, double vz, float yaw, float pitch, double throttle,
    float enginePower, float xInput, float yInput, float zInput, float lastZ, float roll, float waterLevel) {
  public FlightState(double speed, double vertical, float yaw, float pitch, double throttle) {
    this(-Math.sin(Math.toRadians(yaw)) * speed, vertical, Math.cos(Math.toRadians(yaw)) * speed,
        yaw, pitch, throttle, 0, 0, 0, 0, 0, 0, 0);
  }
  public double speed() { return Math.hypot(vx, vz); }
  public static FlightState stopped(float yaw) { return new FlightState(0, 0, yaw, 0, 0); }
  public FlightState velocity(double x, double y, double z) {
    return new FlightState(x, y, z, yaw, pitch, throttle, enginePower, xInput, yInput, zInput, lastZ, roll, waterLevel);
  }
  public FlightState target(double value) {
    return new FlightState(vx, vertical, vz, yaw, pitch, value, enginePower, xInput, yInput, zInput, lastZ, roll, waterLevel);
  }
  public FlightState resetInput() {
    return new FlightState(vx, vertical, vz, yaw, pitch, 0, enginePower, 0, 0, 0, 0, roll, waterLevel);
  }
}
