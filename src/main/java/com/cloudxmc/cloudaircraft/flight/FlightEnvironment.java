package com.cloudxmc.cloudaircraft.flight;

/** 在机体拥有者中读取的环境快照；数值积分不访问 World/Block/Player。 */
public record FlightEnvironment(
    boolean pilot, boolean grounded, boolean water, boolean lava, boolean submerged,
    double fluidHeight, double heightLoss, double utilization, long ticks, int boostTicks,
    float rain, float thunder, float clearWind, float rainWind, float thunderWind) {}
