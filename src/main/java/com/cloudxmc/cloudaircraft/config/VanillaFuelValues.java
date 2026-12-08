package com.cloudxmc.cloudaircraft.config;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.bukkit.Material;

/** 目标 1.21.11 核心原生燃料表快照；开发时导出，运行时不使用 NMS 或反射。 */
public final class VanillaFuelValues {
  private static final Map<String, Integer> VALUES = load();
  private VanillaFuelValues() {}
  private static Map<String, Integer> load() {
    try (var in = VanillaFuelValues.class.getResourceAsStream("/original/vanilla-fuels-1.21.11.json")) {
      if (in == null) throw new IllegalStateException("vanilla-fuels-1.21.11.json");
      return Map.copyOf(new Gson().fromJson(new String(in.readAllBytes(), StandardCharsets.UTF_8),
          new TypeToken<Map<String, Integer>>() {}.getType()));
    } catch (java.io.IOException e) { throw new IllegalStateException(e); }
  }
  public static int ticks(Material material) { return VALUES.getOrDefault(material.name(), 0); }
}
