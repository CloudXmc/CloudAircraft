package com.cloudxmc.cloudaircraft.flight;

public record FlightState(double speed, double vertical, float yaw, float pitch, double throttle) {
  public static FlightState stopped(float yaw) {
    return new FlightState(0, 0, yaw, 0, 0);
  }
}
