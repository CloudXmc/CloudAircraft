package com.cloudxmc.cloudaircraft.api;

import com.cloudxmc.cloudaircraft.manager.AircraftManager;
import com.cloudxmc.cloudaircraft.storage.PlaneData;
import java.util.*;

/** 对外仅暴露不可变状态快照，调用者不能持有内部 Entity/Inventory。 */
public final class AircraftAPI {
  private final AircraftManager planes;

  public AircraftAPI(AircraftManager p) {
    planes = p;
  }

  public Optional<PlaneData> find(UUID id) {
    return Optional.ofNullable(planes.view(id));
  }

  public Optional<com.cloudxmc.cloudaircraft.flight.FlightState> flight(UUID id) {
    return Optional.ofNullable(planes.flightSnapshot(id));
  }

  public List<PlaneData> owned(UUID owner) {
    return planes.owned(owner);
  }

  public Optional<UUID> riddenAircraft(UUID player) {
    return Optional.ofNullable(planes.aboard(player));
  }
}
