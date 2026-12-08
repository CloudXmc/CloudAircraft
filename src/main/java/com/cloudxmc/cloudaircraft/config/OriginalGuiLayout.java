package com.cloudxmc.cloudaircraft.config;

import java.util.List;

/** 原模组槽位到原生容器格子的只读对应表。 */
public record OriginalGuiLayout(int size, String glyph, List<Slot> slots) {
  public OriginalGuiLayout {
    slots = List.copyOf(slots);
    if (size < 9 || size > 54 || size % 9 != 0 || glyph == null)
      throw new IllegalArgumentException("gui-layout");
    if (slots.stream().map(Slot::slot).distinct().count() != slots.size()
        || slots.stream().anyMatch(s -> s.slot() < 0 || s.slot() >= size))
      throw new IllegalArgumentException("gui-slot");
  }

  public record Slot(int slot, String type, int index) {}
}
