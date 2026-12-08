package com.cloudxmc.cloudaircraft.flight;

/** 来自玩家所属线程的不可变输入，跨边界不携带 Player。 */
public record ControlInput(
    boolean forward,
    boolean backward,
    boolean left,
    boolean right,
    boolean up,
    boolean down,
    boolean boost,
    float yaw,
    float pitch,
    long at,
    boolean creative,
    int food) {
  public ControlInput(boolean forward, boolean backward, boolean left, boolean right,
      boolean up, boolean down, boolean boost, float yaw, float pitch, long at) {
    this(forward, backward, left, right, up, down, boost, yaw, pitch, at, false, 20);
  }
  public static final ControlInput NONE =
      new ControlInput(false, false, false, false, false, false, false, 0, 0, 0);
}
