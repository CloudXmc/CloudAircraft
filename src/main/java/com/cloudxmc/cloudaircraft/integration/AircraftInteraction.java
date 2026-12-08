package com.cloudxmc.cloudaircraft.integration;

import java.util.UUID;

/** 命中箱事件跨调度边界只携带稳定标识，不携带活命中箱。 */
public record AircraftInteraction(UUID aircraft, int hitBoxId) {}
