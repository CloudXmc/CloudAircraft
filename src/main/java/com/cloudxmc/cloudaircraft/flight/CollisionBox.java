package com.cloudxmc.cloudaircraft.flight;

import java.util.List;

/** 原版 AABB 逐轴裁剪的纯数值实现，不持有 World/Block。 */
public record CollisionBox(double minX, double minY, double minZ,
    double maxX, double maxY, double maxZ) {
  private static final double EPSILON = 1e-7;

  public static CollisionBox aircraft(String type, double x, double y, double z) {
    // Immersive Aircraft Entities.java 的主实体尺寸；机翼扩展框仅用于命中/渲染。
    double width = switch (type) {
      case "biplane", "cargo_airship" -> 1.75;
      case "bamboo_hopper" -> 3;
      case "warship" -> 5;
      case "gyrodyne" -> 1.3;
      default -> 1.5;
    };
    double height = switch (type) {
      case "biplane" -> .85;
      case "bamboo_hopper" -> 1.5;
      case "airship", "cargo_airship" -> 3;
      case "warship" -> 6.5;
      case "gyrodyne" -> .6;
      default -> .5;
    };
    return new CollisionBox(x-width/2, y, z-width/2, x+width/2, y+height, z+width/2);
  }

  public CollisionBox move(double x, double y, double z) {
    return new CollisionBox(minX+x,minY+y,minZ+z,maxX+x,maxY+y,maxZ+z);
  }

  public CollisionBox sweep(double x, double y, double z) {
    return new CollisionBox(minX+Math.min(0,x),minY+Math.min(0,y),minZ+Math.min(0,z),
        maxX+Math.max(0,x),maxY+Math.max(0,y),maxZ+Math.max(0,z));
  }

  public boolean overlaps(CollisionBox other) {
    return minX < other.maxX-EPSILON && maxX > other.minX+EPSILON
        && minY < other.maxY-EPSILON && maxY > other.minY+EPSILON
        && minZ < other.maxZ-EPSILON && maxZ > other.minZ+EPSILON;
  }

  private double clip(CollisionBox obstacle, int axis, double movement) {
    double[] a={minX,minY,minZ}, b={maxX,maxY,maxZ};
    double[] c={obstacle.minX,obstacle.minY,obstacle.minZ};
    double[] d={obstacle.maxX,obstacle.maxY,obstacle.maxZ};
    for(int n=0;n<3;n++) if(n!=axis && (b[n]<=c[n]+EPSILON || a[n]>=d[n]-EPSILON))
      return movement;
    if(movement>0 && b[axis]<=c[axis]+EPSILON)
      return Math.min(movement, Math.max(0,c[axis]-b[axis]));
    if(movement<0 && a[axis]>=d[axis]-EPSILON)
      return Math.max(movement, Math.min(0,d[axis]-a[axis]));
    return movement;
  }

  public Motion resolve(double x, double y, double z, List<CollisionBox> obstacles) {
    double clippedY=y;
    for(var obstacle:obstacles) clippedY=clip(obstacle,1,clippedY);
    CollisionBox shifted=move(0,clippedY,0);
    // 与原版 Entity 碰撞顺序相同：先 Y，再按水平分量大小选择 X/Z 顺序。
    if(Math.abs(x)<Math.abs(z)) {
      double clippedZ=z;
      for(var obstacle:obstacles) clippedZ=shifted.clip(obstacle,2,clippedZ);
      shifted=shifted.move(0,0,clippedZ);
      double clippedX=x;
      for(var obstacle:obstacles) clippedX=shifted.clip(obstacle,0,clippedX);
      return new Motion(true,clippedX,clippedY,clippedZ);
    }
    double clippedX=x;
    for(var obstacle:obstacles) clippedX=shifted.clip(obstacle,0,clippedX);
    shifted=shifted.move(clippedX,0,0);
    double clippedZ=z;
    for(var obstacle:obstacles) clippedZ=shifted.clip(obstacle,2,clippedZ);
    return new Motion(true,clippedX,clippedY,clippedZ);
  }

  public record Motion(boolean known, double x, double y, double z) {
    public static final Motion UNKNOWN = new Motion(false,0,0,0);
  }
}
