package com.cloudxmc.cloudaircraft.integration;

import com.cloudxmc.cloudaircraft.api.AircraftAPI;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;

public final class PlaceholderHook extends PlaceholderExpansion {
  private final AircraftAPI api;
  private final String version;

  public PlaceholderHook(AircraftAPI a, String v) {
    api = a;
    version = v;
  }

  public String getIdentifier() {
    return "cloudaircraft";
  }

  public String getAuthor() {
    return "xWtree";
  }

  public String getVersion() {
    return version;
  }

  public boolean persist() {
    return true;
  }

  public String onRequest(OfflinePlayer p, String params) {
    if (p == null) return "";
    return switch (params) {
      case "owned" -> Integer.toString(api.owned(p.getUniqueId()).size());
      case "riding" -> api.riddenAircraft(p.getUniqueId()).map(Object::toString).orElse("");
      default -> null;
    };
  }
}
