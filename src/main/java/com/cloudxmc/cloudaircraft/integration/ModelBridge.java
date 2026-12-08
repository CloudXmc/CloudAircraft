package com.cloudxmc.cloudaircraft.integration;

import java.util.*;
import java.util.function.*;
import kr.toxicity.model.api.BetterModel;
import kr.toxicity.model.api.bukkit.platform.BukkitAdapter;
import kr.toxicity.model.api.event.hitbox.*;
import kr.toxicity.model.api.nms.HitBox;
import kr.toxicity.model.api.tracker.*;
import org.bukkit.entity.Player;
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

  /** 在机体与玩家共同拥有者中解绑；原版已下马时补齐 BM 的下马通知。 */
  public boolean dismount(EntityTracker tracker, Player player) {
    var id = player.getUniqueId();
    var mounted = tracker.registry().mountedHitBox().get(id);
    if (mounted == null) return true;
    var box = mounted.hitBox();
    box.dismount(BukkitAdapter.adapt(player));
    // BM 3.5.1 / 3.7.1 的 removePassenger(false) 不会通知监听器。
    // 仅补发同一条旧记录；不修改 BM 的只读缓存，不触碰其他载具。
    if (tracker.registry().mountedHitBox().get(id) == mounted) {
      // 其他插件取消下马时保留所有乘坐关系，不能只清模型或业务缓存。
      if (player.isInsideVehicle()) return false;
      nativeDismount(tracker, player);
    }
    return true;
  }

  /** 不可取消的原版下马通知：仅同步缓存，原生乘客由核心事件完成移除。 */
  public void nativeDismount(EntityTracker tracker, Player player) {
    var mounted = tracker.registry().mountedHitBox().get(player.getUniqueId());
    if (mounted != null) {
      var box = mounted.hitBox();
      box.listener().handle(new HitBoxDismountEvent(box, BukkitAdapter.adapt(player)));
    }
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
