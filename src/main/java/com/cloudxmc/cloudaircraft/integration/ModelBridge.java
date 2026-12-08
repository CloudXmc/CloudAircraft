package com.cloudxmc.cloudaircraft.integration;

import java.util.*;
import java.util.function.*;
import kr.toxicity.model.api.BetterModel;
import kr.toxicity.model.api.bukkit.platform.BukkitAdapter;
import kr.toxicity.model.api.event.hitbox.*;
import kr.toxicity.model.api.nms.HitBox;
import kr.toxicity.model.api.tracker.*;
import org.bukkit.entity.Slime;

/** 每架机体独立 Tracker；模型关闭时一并解除座位、事件和动画。 */
public final class ModelBridge {
  public boolean available(String id) {
    return BetterModel.model(id).isPresent();
  }

  public EntityTracker attach(
      Slime base,
      String model,
      int seats,
      Consumer<HitBoxInteractAtEvent> interact,
      Consumer<HitBoxDamagedEvent> damage) {
    var renderer = BetterModel.model(model).orElseThrow();
    var tracker = renderer.getOrCreate(BukkitAdapter.adapt(base));
    tracker.listenHitBox(HitBoxInteractAtEvent.class, interact);
    tracker.listenHitBox(HitBoxDamagedEvent.class, damage);
    return tracker;
  }

  public HitBox seat(EntityTracker tracker, int i) {
    var bone = tracker.bone("seat" + i);
    return bone == null ? null : bone.getHitBox();
  }

  public void engine(EntityTracker tracker, boolean on) {
    if (on) tracker.animate("engine");
    else tracker.stopAnimation("engine");
  }

  public void weapon(EntityTracker tracker, String weapon, int slot, boolean visible) {
    tracker.update(
        TrackerUpdateAction.togglePart(visible),
        kr.toxicity.model.api.util.function.BonePredicate.name("weapon_" + weapon + "_" + slot)
            .withChildren());
  }

  public void close(EntityTracker tracker) {
    tracker.registry().hitBoxes().forEach(HitBox::dismountAll);
    tracker.close();
  }
}
