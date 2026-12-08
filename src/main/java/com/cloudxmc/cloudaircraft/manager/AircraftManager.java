package com.cloudxmc.cloudaircraft.manager;

import com.cloudxmc.cloudaircraft.config.*;
import com.cloudxmc.cloudaircraft.flight.*;
import com.cloudxmc.cloudaircraft.integration.*;
import com.cloudxmc.cloudaircraft.scheduler.*;
import com.cloudxmc.cloudaircraft.storage.*;
import com.cloudxmc.cloudaircraft.text.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;
import kr.toxicity.model.api.bukkit.platform.*;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;

/** 机体实体 actor 管理；外部查询只返回不可变数据，所有活对象操作必须确认拥有权。 */
public final class AircraftManager implements AutoCloseable {
  private final JavaPlugin plugin;
  private final Settings settings;
  private final TaskScheduler scheduler;
  private final PlaneStore store;
  private final TextService text;
  private final CraftEngineBridge items;
  private final ModelBridge models;
  private final ConcurrentMap<UUID, PlaneSession> active = new ConcurrentHashMap<>();
  private final ConcurrentMap<UUID, UUID> aboard = new ConcurrentHashMap<>();
  private final ConcurrentMap<UUID, ControlInput> inputs = new ConcurrentHashMap<>();
  private final Set<UUID> placing = ConcurrentHashMap.newKeySet();
  private final ConcurrentMap<UUID, UUID> placingOwners = new ConcurrentHashMap<>();
  private final FlightPhysics physics = new FlightPhysics();
  private final CollisionService collisions;
  private final NamespacedKey entityKey;
  private volatile boolean open = true, ready;
  private BiConsumer<Player, UUID> menu = (p, id) -> {};
  private BiConsumer<Player, UUID> refresh = (p, id) -> {};

  public AircraftManager(
      JavaPlugin p,
      Settings s,
      TaskScheduler scheduler,
      PlaneStore store,
      TextService text,
      CraftEngineBridge items,
      ModelBridge models) {
    plugin = p;
    settings = s;
    this.scheduler = scheduler;
    this.store = store;
    this.text = text;
    this.items = items;
    this.models = models;
    collisions = new CollisionService(scheduler);
    entityKey = new NamespacedKey(p, "plane");
  }

  public void menu(BiConsumer<Player, UUID> menu) {
    this.menu = menu;
  }

  public void refresh(BiConsumer<Player, UUID> callback) {
    this.refresh = callback;
  }

  public boolean ready() {
    return ready && open;
  }

  public void start() {
    store
        .load()
        .whenComplete(
            (v, error) -> {
              if (error != null) {
                plugin.getLogger().severe(settings.message("storage-fatal"));
                return;
              }
              scheduler.global(
                  () -> {
                    if (!open) return;
                    ready = true;
                    for (var d : store.all()) if ("ACTIVE".equals(d.status())) restore(d);
                  });
            });
  }

  private void restore(PlaneData d) {
    restore(d, 0);
  }

  private void restore(PlaneData d, int attempt) {
    if (!open || active.containsKey(d.id())) return;
    AircraftType type = settings.type(d.type());
    if (type == null) return;
    if (!models.available(type.model())) {
      if (attempt < 120) scheduler.globalDelayed(() -> restore(d, attempt + 1), 20);
      else
        plugin
            .getLogger()
            .warning(settings.message("model-missing").replace("<model>", type.model()));
      return;
    }
    World world = Bukkit.getWorld(d.world());
    if (world == null) return;
    Location at = new Location(world, d.x(), d.y(), d.z(), d.yaw(), 0);
    scheduler.region(
        at,
        () -> {
          if (open && !active.containsKey(d.id())) spawn(d, at);
        });
  }

  public List<PlaneData> owned(UUID owner) {
    var result = new HashMap<UUID, PlaneData>();
    store.all().stream()
        .filter(
            d ->
                d.owner().equals(owner)
                    && (!d.status().equals("DESTROYED")
                        || !d.cargo().isEmpty()
                        || !d.upgrades().isEmpty()
                        || !d.banner().isEmpty()))
        .forEach(d -> result.put(d.id(), d));
    active.values().stream()
        .map(s -> s.last)
        .filter(d -> d.owner().equals(owner))
        .forEach(d -> result.put(d.id(), d));
    return result.values().stream().sorted(Comparator.comparing(d -> d.id().toString())).toList();
  }

  public PlaneData view(UUID id) {
    PlaneSession s = active.get(id);
    return s == null ? store.get(id) : s.last;
  }

  public UUID aboard(UUID player) {
    return aboard.get(player);
  }

  public void chunkLoaded(Chunk chunk) {
    if (!ready()) return;
    String world = chunk.getWorld().getName();
    int x = chunk.getX(), z = chunk.getZ();
    for (PlaneData d : store.inChunk(world, x, z))
      if (!active.containsKey(d.id())) {
        Location at = new Location(chunk.getWorld(), d.x(), d.y(), d.z(), d.yaw(), 0);
        scheduler.region(
            at,
            () -> {
              if (open && !active.containsKey(d.id())) spawn(d, at);
            });
      }
  }

  public UUID entityId(Entity e) {
    String value = e.getPersistentDataContainer().get(entityKey, PersistentDataType.STRING);
    try {
      return value == null ? null : UUID.fromString(value);
    } catch (IllegalArgumentException ex) {
      return null;
    }
  }

  public void input(Player p, org.bukkit.Input i) {
    UUID id = p.getUniqueId();
    if (!aboard.containsKey(id)) return;
    inputs.put(
        id,
        new ControlInput(
            i.isForward(),
            i.isBackward(),
            i.isLeft(),
            i.isRight(),
            i.isJump(),
            false,
            i.isSprint(),
            p.getLocation().getYaw(),
            p.getLocation().getPitch(),
            System.nanoTime()));
  }

  public void aim(Player p) {
    UUID id = p.getUniqueId();
    inputs.computeIfPresent(
        id,
        (key, i) ->
            new ControlInput(
                i.forward(),
                i.backward(),
                i.left(),
                i.right(),
                i.up(),
                i.down(),
                i.boost(),
                p.getLocation().getYaw(),
                p.getLocation().getPitch(),
                System.nanoTime()));
  }

  public void place(Player player, Location at) {
    if (!ready()) {
      text.send(player, "not-ready");
      return;
    }
    if (!player.hasPermission("cloudaircraft.use")) {
      text.send(player, "no-permission");
      return;
    }
    if (!settings.allowed(at.getWorld().getName())
        || !scheduler.owned(at)
        || !at.getWorld().isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)) {
      text.send(player, "location-blocked");
      return;
    }
    ItemStack held = player.getInventory().getItemInMainHand();
    String key = items.id(held);
    if (key == null) return;
    AircraftType type = settings.type(key.substring(key.indexOf(':') + 1));
    if (type == null) return;
    if (!models.available(type.model())) {
      text.send(player, "model-missing", Map.of("model", type.model()));
      return;
    }
    if (collisions.blocked(at, new Vector(), type.radius())) {
      text.send(player, "location-blocked");
      return;
    }
    UUID id = items.identity(held);
    if (id == null) id = UUID.randomUUID();
    PlaneData old = store.get(id);
    if (old != null
        && (!old.owner().equals(player.getUniqueId()) || !old.status().equals("ITEM"))) {
      text.send(player, "token-used");
      return;
    }
    UUID owner = player.getUniqueId();
    synchronized (placing) {
      long pending = placingOwners.values().stream().filter(owner::equals).count();
      if (active.size() + placing.size() >= settings.maxActive()
          || old == null && owned(owner).size() + pending >= settings.maxOwned()) {
        text.send(player, "limit");
        return;
      }
      if (!placing.add(id)) {
        text.send(player, "busy");
        return;
      }
      placingOwners.put(id, owner);
    }
    UUID planeId = id;
    ItemStack cost = held.clone();
    cost.setAmount(1);
    // 先在玩家拥有者扣除一件；无身份的堆叠物品其余部分不染上相同 UUID。
    held.setAmount(held.getAmount() - 1);
    PlaneData d =
        (old == null
                ? new PlaneData(
                    id,
                    owner,
                    type.id(),
                    "ITEM",
                    at.getWorld().getName(),
                    at.getX(),
                    at.getY(),
                    at.getZ(),
                    at.getYaw(),
                    0,
                    type.health(),
                    true,
                    Set.of(),
                    Map.of(),
                    List.of(),
                    "white",
                    "")
                : old)
            .at("ACTIVE", at.getWorld().getName(), at.getX(), at.getY(), at.getZ(), at.getYaw());
    store
        .save(d)
        .whenComplete(
            (v, error) -> {
              if (error != null) {
                placing.remove(planeId);
                placingOwners.remove(planeId);
                scheduler.entity(
                    player,
                    () -> {
                      give(player, cost);
                      text.send(player, "storage-error");
                    });
                return;
              }
              scheduler.region(
                  at,
                  () -> {
                    if (!open) return;
                    boolean spawned = spawn(d, at);
                    placing.remove(planeId);
                    placingOwners.remove(planeId);
                    if (spawned)
                      scheduler.entity(
                          player, () -> text.send(player, "placed", Map.of("name", type.name())));
                    else {
                      PlaneData packed = d.at("ITEM", d.world(), d.x(), d.y(), d.z(), d.yaw());
                      store
                          .save(packed)
                          .whenComplete(
                              (ignored, failure) -> {
                                if (failure == null)
                                  scheduler.entity(
                                      player,
                                      () -> {
                                        give(player, items.token(type.id(), planeId));
                                        text.send(
                                            player, "model-missing", Map.of("model", type.model()));
                                      });
                              });
                    }
                  });
            });
  }

  private boolean spawn(PlaneData d, Location at) {
    if (!open || active.containsKey(d.id())) return false;
    AircraftType type = settings.type(d.type());
    if (type == null || !models.available(type.model())) return false;
    Slime base =
        at.getWorld()
            .spawn(
                at,
                Slime.class,
                e -> {
                  e.setSize(1);
                  e.setAI(true);
                  e.setAware(false);
                  e.setGravity(false);
                  e.setSilent(true);
                  e.setRemoveWhenFarAway(false);
                  e.setPersistent(false);
                  e.setCollidable(false);
                  e.setInvulnerable(false);
                  e.getPersistentDataContainer()
                      .set(entityKey, PersistentDataType.STRING, d.id().toString());
                });
    try {
      var tracker =
          models.attach(
              base,
              type.model(),
              type.seats(),
              event -> {
                event.setCancelled(true);
                if (event.getWho() instanceof BukkitPlayer bp) {
                  Player p = bp.source();
                  scheduler.entity(
                      p,
                      () -> {
                        if (p.isSneaking()) menu.accept(p, d.id());
                        else mount(p, d.id());
                      });
                }
              },
              event -> {
                if (event.isCancelled()) return;
                // 由飞机耐久处理一次，不再让 BM 转发到脆弱的 Slime 载体。
                event.setCancelled(true);
                var cause = event.getSource().getCausingEntity();
                incomingDamage(
                    d.id(),
                    event.getDamage(),
                    cause instanceof BukkitEntity entity && entity.source() instanceof Player player
                        ? player
                        : null);
              });
      PlaneSession s = new PlaneSession(base, type, tracker, d);
      if (active.putIfAbsent(d.id(), s) != null) {
        models.close(tracker);
        base.remove();
        return false;
      }
      tracker.hideOption(kr.toxicity.model.api.tracker.EntityHideOption.DEFAULT);
      tracker.rotation(
          () ->
              new kr.toxicity.model.api.tracker.ModelRotation(
                  s.flight.pitch(), s.flight.yaw() + 180));
      refreshVisuals(s);
      s.tick = scheduler.repeat(base, () -> tick(s), () -> retired(s));
      return true;
    } catch (Throwable error) {
      PlaneSession failed = active.get(d.id());
      if (failed != null && failed.base == base) {
        active.remove(d.id(), failed);
        failed.closed = true;
        if (failed.tick != null) failed.tick.cancel();
        try {
          models.close(failed.tracker);
        } catch (Exception ignored) {
        }
      }
      base.remove();
      plugin
          .getLogger()
          .warning(
              settings.message("model-load-error")
                  + " "
                  + type.model()
                  + " / "
                  + error.getClass().getSimpleName()
                  + " / "
                  + Objects.toString(error.getMessage(), ""));
      return false;
    }
  }

  public PlaneSession local(Player p, UUID id, boolean owner) {
    PlaneSession s = active.get(id);
    if (s == null) {
      text.send(p, "not-active");
      return null;
    }
    if (!scheduler.owned(s.base)
        || !s.base.isValid()
        || !p.getWorld().equals(s.base.getWorld())
        || p.getLocation().distanceSquared(s.base.getLocation()) > 100) {
      text.send(p, "too-far");
      return null;
    }
    if (owner
        && !s.data.owner().equals(p.getUniqueId())
        && !p.hasPermission("cloudaircraft.admin")) {
      text.send(p, "not-owner");
      return null;
    }
    if (!owner && !s.trusted(p.getUniqueId())) {
      text.send(p, "locked");
      return null;
    }
    if (s.busy.get()) {
      text.send(p, "busy");
      return null;
    }
    return s;
  }

  public void mount(Player p, UUID id) {
    if (!p.hasPermission("cloudaircraft.use")) {
      text.send(p, "no-permission");
      return;
    }
    PlaneSession s = local(p, id, false);
    if (s == null) return;
    if (aboard.containsKey(p.getUniqueId()) || p.isInsideVehicle()) {
      text.send(p, "already-riding");
      return;
    }
    int seat = -1;
    for (int i = 0; i < s.type.seats(); i++)
      if (!s.occupants.containsValue(i)) {
        seat = i;
        break;
      }
    if (seat < 0) {
      text.send(p, "seats-full");
      return;
    }
    var box = models.seat(s.tracker, seat);
    if (box == null) {
      text.send(p, "seat-not-ready");
      return;
    }
    box.mount(kr.toxicity.model.api.bukkit.platform.BukkitAdapter.adapt(p));
    if (!p.isInsideVehicle()) {
      text.send(p, "seat-not-ready");
      return;
    }
    s.occupants.put(p.getUniqueId(), seat);
    aboard.put(p.getUniqueId(), id);
    if (seat == 0) {
      s.pilot = p.getUniqueId();
      inputs.put(
          p.getUniqueId(),
          new ControlInput(
              false,
              false,
              false,
              false,
              false,
              false,
              false,
              p.getLocation().getYaw(),
              p.getLocation().getPitch(),
              System.nanoTime()));
    }
    text.send(p, "controls");
  }

  public void dismount(Player p) {
    UUID playerId = p.getUniqueId();
    UUID id = aboard.get(playerId);
    if (id == null) return;
    PlaneSession session = active.get(id);
    if (session == null) {
      aboard.remove(playerId, id);
      inputs.remove(playerId);
      return;
    }
    if (scheduler.owned(session.base) && scheduler.owned(p)) {
      if (models.dismount(session.tracker, p)) releaseSeat(session, playerId);
      return;
    }
    // 原版已移出乘坐关系并跨区：玩家只在自己的拥有者中操作，机体只接收 UUID。
    // 正常骑乘共享区域；异区时不调用 BM 的活实体方法。
    aboard.remove(playerId, id);
    inputs.remove(playerId);
    scheduler.entity(session.base, () -> releaseSeat(session, playerId));
  }

  /** 原版下马事件在解除载具前触发；此时仍共同拥有，先经 BM 完成解绑。 */
  public boolean dismounting(Player p) {
    UUID id = aboard.get(p.getUniqueId());
    PlaneSession session = id == null ? null : active.get(id);
    if (session == null || !scheduler.owned(session.base)) return false;
    var mounted = session.tracker.registry().mountedHitBox().get(p.getUniqueId());
    return mounted != null && !mounted.hitBox().forceDismount();
  }

  public void nativeDismount(Player p) {
    UUID id = aboard.get(p.getUniqueId());
    PlaneSession session = id == null ? null : active.get(id);
    if (session == null || !scheduler.owned(session.base) || !scheduler.owned(p)) return;
    models.nativeDismount(session.tracker, p);
    releaseSeat(session, p.getUniqueId());
  }

  private void releaseSeat(PlaneSession session, UUID playerId) {
    session.occupants.remove(playerId);
    if (aboard.remove(playerId, session.data.id())) inputs.remove(playerId);
    if (playerId.equals(session.pilot)) {
      session.pilot = null;
      session.engine = false;
      session.forwardHeld = false;
      models.engine(session.tracker, false);
    }
  }

  public void engine(Player p, UUID id) {
    PlaneSession s = local(p, id, false);
    if (s == null) return;
    if (s.pilot != null
        && !s.pilot.equals(p.getUniqueId())
        && !s.data.owner().equals(p.getUniqueId())) {
      text.send(p, "pilot-only");
      return;
    }
    if (s.data.fuel() <= 0 && !s.type.id().equals("gyrodyne")) {
      text.send(p, "no-fuel");
      return;
    }
    s.engine = !s.engine;
    models.engine(s.tracker, s.engine);
    text.send(p, s.engine ? "engine-on" : "engine-off");
  }

  public boolean ground(PlaneSession s) {
    return collisions.ground(s.base.getLocation())
        && s.flight.speed() < 0.05
        && Math.abs(s.flight.vertical()) < 0.05;
  }

  /** 先持久化，再在机体拥有者应用状态；玩家物品交付单独返回玩家拥有者。 */
  public void transact(
      Player p, PlaneSession s, PlaneData next, Runnable success, Runnable rollback) {
    transact(p, s, next, () -> {}, success, rollback, false);
  }

  public void transactWithOutput(Player p, PlaneSession s, PlaneData next, Runnable success) {
    transact(p, s, next, () -> {}, success, () -> {}, true);
  }

  private void transact(
      Player p,
      PlaneSession s,
      PlaneData next,
      Runnable committed,
      Runnable success,
      Runnable rollback) {
    transact(p, s, next, committed, success, rollback, false);
  }

  private void transact(
      Player p,
      PlaneSession s,
      PlaneData next,
      Runnable committed,
      Runnable success,
      Runnable rollback,
      boolean returnOnLogout) {
    if (!open || !s.busy.compareAndSet(false, true)) {
      rollback.run();
      text.send(p, "busy");
      return;
    }
    PlaneData previous = s.data;
    store
        .save(next)
        .whenComplete(
            (v, error) ->
                scheduler.entity(
                    s.base,
                    () -> {
                      if (!open || s.closed) return;
                      if (error == null) {
                        s.data = next;
                        s.last = next;
                        refreshVisuals(s);
                        committed.run();
                      }
                      scheduler.entity(
                          p,
                          () -> {
                            if (!open) return;
                            if (error == null) {
                              success.run();
                              refresh.accept(p, next.id());
                            } else {
                              rollback.run();
                              text.send(p, "storage-error");
                            }
                            s.busy.set(false);
                          },
                          () -> {
                            if (error == null && returnOnLogout && !s.closed && open) {
                              store
                                  .save(previous)
                                  .whenComplete(
                                      (ignored, failure) ->
                                          scheduler.entity(
                                              s.base,
                                              () -> {
                                                if (failure == null) {
                                                  s.data = previous;
                                                  s.last = previous;
                                                  refreshVisuals(s);
                                                }
                                                s.busy.set(false);
                                              }));
                            } else s.busy.set(false);
                          });
                    },
                    () -> {
                      /* 机体已退休时只保留已提交快照，不访问任何活对象。 */
                    }));
  }

  public void refreshVisuals(PlaneSession s) {
    // 模组对染色/未染色气囊互斥绘制，不能叠加两个同位置表面。
    boolean dyed = !s.data.dye().equalsIgnoreCase("WHITE");
    for (String part : List.of("colored", "uncolored"))
      s.tracker.update(
          kr.toxicity.model.api.tracker.TrackerUpdateAction.togglePart(
              part.equals("colored") == dyed),
          kr.toxicity.model.api.util.function.BonePredicate.name(part).withChildren());
    List<String> equipped = new ArrayList<>();
    for (String weapon : List.of("heavy_crossbow", "rotary_cannon", "bomb_bay"))
      for (int count = 0; count < s.level(weapon); count++) equipped.add(weapon);
    for (int slot = 0; slot < s.type.weapons(); slot++)
      for (String weapon : List.of("heavy_crossbow", "rotary_cannon", "bomb_bay"))
        models.weapon(
            s.tracker, weapon, slot, slot < equipped.size() && equipped.get(slot).equals(weapon));
    try {
      s.tracker.update(
          kr.toxicity.model.api.tracker.TrackerUpdateAction.tint(
              DyeColor.valueOf(s.data.dye().toUpperCase(Locale.ROOT)).getColor().asRGB()),
          kr.toxicity.model.api.util.function.BonePredicate.of(
              kr.toxicity.model.api.util.function.BonePredicate.State.TRUE,
              b -> b.name().name().startsWith("dye_")));
    } catch (IllegalArgumentException ignored) {
    }
    var banner = s.tracker.bone("banner_slot");
    if (banner != null) {
      var item = com.cloudxmc.cloudaircraft.util.ItemCodec.decode(s.data.banner());
      s.tracker.update(
          kr.toxicity.model.api.tracker.TrackerUpdateAction.togglePart(item != null),
          kr.toxicity.model.api.util.function.BonePredicate.name("banner_slot").withChildren());
      if (item != null)
        s.tracker.update(
            kr.toxicity.model.api.tracker.TrackerUpdateAction.itemStack(
                kr.toxicity.model.api.util.TransformedItemStack.of(BukkitAdapter.adapt(item))),
            kr.toxicity.model.api.util.function.BonePredicate.name("banner_slot").withChildren());
    }
  }

  public void switchSeat(Player p, UUID id, int seat) {
    PlaneSession s = local(p, id, false);
    if (s == null) return;
    if (seat < 0 || seat >= s.type.seats() || s.occupants.containsValue(seat)) {
      text.send(p, "seats-full");
      return;
    }
    if (!s.occupants.containsKey(p.getUniqueId())) {
      if (seat == 0) {
        mount(p, id);
        return;
      }
      text.send(p, "board-first");
      return;
    }
    var target = models.seat(s.tracker, seat);
    if (target == null) {
      text.send(p, "seat-not-ready");
      return;
    }
    Integer old = s.occupants.get(p.getUniqueId());
    var current = models.seat(s.tracker, old);
    if (current != null) current.dismount(BukkitAdapter.adapt(p));
    target.mount(BukkitAdapter.adapt(p));
    if (!p.isInsideVehicle()) {
      s.occupants.remove(p.getUniqueId());
      aboard.remove(p.getUniqueId());
      inputs.remove(p.getUniqueId());
      if (p.getUniqueId().equals(s.pilot)) s.pilot = null;
      text.send(p, "seat-not-ready");
      return;
    }
    if (old == 0) {
      s.engine = false;
      models.engine(s.tracker, false);
      s.pilot = null;
    }
    s.occupants.put(p.getUniqueId(), seat);
    if (seat == 0) s.pilot = p.getUniqueId();
    text.send(p, "seat-switched", Map.of("seat", Integer.toString(seat + 1)));
  }

  /** 损毁机体的持久化残骸只领取一次；ITEM 身份可补发，同一身份仍只能生成一个实体。 */
  public void recover(Player p, UUID id) {
    PlaneData d = store.get(id);
    if (d == null || !d.owner().equals(p.getUniqueId())) {
      text.send(p, "not-owner");
      return;
    }
    if (d.status().equals("ITEM")) {
      give(p, items.token(d.type(), id));
      text.send(p, "received");
      return;
    }
    if (!d.status().equals("DESTROYED")) {
      text.send(p, "recover-usage");
      return;
    }
    if (!placing.add(id)) {
      text.send(p, "busy");
      return;
    }
    List<ItemStack> recovered = new ArrayList<>();
    for (String encoded : d.cargo()) {
      var item = com.cloudxmc.cloudaircraft.util.ItemCodec.decode(encoded);
      if (item != null) recovered.add(item);
    }
    for (var slot : d.slots().entrySet())
      if (slot.getKey().startsWith("boiler:")
          || slot.getKey().startsWith("booster:")
          || slot.getKey().startsWith("dye:")) {
        var item = com.cloudxmc.cloudaircraft.util.ItemCodec.decode(slot.getValue());
        if (item != null) recovered.add(item);
      }
    if (!d.banner().isEmpty())
      recovered.add(com.cloudxmc.cloudaircraft.util.ItemCodec.decode(d.banner()));
    for (var entry : MaintenanceService.UPGRADE_KEYS.entrySet()) {
      int count = d.upgrades().getOrDefault(entry.getValue(), 0);
      for (int i = 0; i < count; i++) recovered.add(items.item(entry.getKey()));
    }
    PlaneData empty =
        d.values(0, 0, d.locked(), d.trusted(), Map.of(), List.of(), d.dye())
            .withBanner("")
            .withSlots(Map.of());
    store
        .save(empty)
        .whenComplete(
            (v, error) ->
                scheduler.entity(
                    p,
                    () -> {
                      placing.remove(id);
                      if (error != null) {
                        text.send(p, "storage-error");
                        return;
                      }
                      recovered.forEach(item -> give(p, item));
                      text.send(p, "recovered");
                      refresh.accept(p, id);
                    },
                    () -> {
                      store.save(d).whenComplete((v2, e2) -> placing.remove(id));
                    }));
  }

  public void park(Player p, UUID id) {
    PlaneSession s = local(p, id, true);
    if (s == null) return;
    if (!ground(s) || !s.occupants.isEmpty()) {
      text.send(p, "land-empty");
      return;
    }
    if (p.getInventory().firstEmpty() < 0) {
      text.send(p, "inventory-full");
      return;
    }
    ItemStack token;
    try {
      token = items.token(s.type.id(), id);
    } catch (IllegalStateException e) {
      text.send(p, "item-missing");
      return;
    }
    PlaneData next =
        s.last.at("ITEM", s.last.world(), s.last.x(), s.last.y(), s.last.z(), s.last.yaw());
    transact(
        p,
        s,
        next,
        () -> remove(s),
        () -> {
          give(p, token);
          text.send(p, "packed");
        },
        () -> {});
  }

  /** 模型受击数值回机体区，创造模式在攻击玩家所属区读取。 */
  public void incomingDamage(UUID id, double amount, Player attacker) {
    PlaneSession session = active.get(id);
    if (session == null || !Double.isFinite(amount) || amount <= 0) return;
    if (attacker == null) {
      scheduler.entity(session.base, () -> damage(id, amount));
      return;
    }
    scheduler.entity(
        attacker,
        () -> {
          boolean creative = attacker.getGameMode() == GameMode.CREATIVE;
          UUID attackerId = attacker.getUniqueId();
          scheduler.entity(
              session.base,
              () -> {
                if (session.closed || session.occupants.containsKey(attackerId)) return;
                damage(
                    id,
                    creative
                        ? 1000000
                        : session.occupants.isEmpty() ? Math.max(5, amount) : amount);
              });
        });
  }

  public void damage(UUID id, double amount) {
    PlaneSession s = active.get(id);
    if (s == null
        || !scheduler.owned(s.base)
        || s.busy.get()
        || !Double.isFinite(amount)
        || amount <= 0) return;
    double hp = Math.max(0, s.data.health() - amount / (1 + s.level("armor") * 0.35));
    s.data =
        s.data.values(
            s.data.fuel(),
            hp,
            s.data.locked(),
            s.data.trusted(),
            s.data.upgrades(),
            s.data.cargo(),
            s.data.dye());
    s.last = s.data;
    if (hp <= 0) destroy(s);
  }

  private void destroy(PlaneSession s) {
    s.engine = false;
    s.base.setVelocity(new Vector());
    models.engine(s.tracker, false);
    if (!s.busy.compareAndSet(false, true)) return;
    PlaneData destroyed =
        s.last.at("DESTROYED", s.last.world(), s.last.x(), s.last.y(), s.last.z(), s.last.yaw());
    store
        .save(destroyed)
        .whenComplete(
            (v, e) ->
                scheduler.entity(
                    s.base,
                    () -> {
                      if (!open || s.closed) return;
                      if (e == null) {
                        s.data = destroyed;
                        s.last = destroyed;
                        s.base
                            .getWorld()
                            .spawnParticle(Particle.EXPLOSION, s.base.getLocation(), 1);
                        remove(s);
                      } else s.busy.set(false); // 下个 tick 仍是零血停机；间隔 100 tick 重试。
                    }));
  }

  /** 燃料槽逐份提交消耗，保存成功后才发布新增燃料；无玩家库存跨区访问。 */
  private boolean refillReserve(PlaneSession s) {
    if (s.type.id().equals("gyrodyne")
        || s.data.fuel() > Math.max(0.5, s.type.burn() * 2)
        || s.ticks < s.fuelRetryAt) return false;
    String reserveKey =
        s.data.slots().entrySet().stream()
            .filter(e -> e.getKey().startsWith("boiler:") && !e.getValue().isEmpty())
            .map(Map.Entry::getKey)
            .sorted()
            .findFirst()
            .orElse(null);
    if (reserveKey == null) return false;
    ItemStack reserve =
        com.cloudxmc.cloudaircraft.util.ItemCodec.decode(s.data.slots().get(reserveKey));
    if (reserve == null || reserve.getAmount() <= 0 || items.id(reserve) != null) return false;
    int value = settings.fuelValue(reserve.getType().name());
    if (value <= 0 || !s.busy.compareAndSet(false, true)) return false;
    Map<String, String> slots = new HashMap<>(s.data.slots());
    reserve.setAmount(reserve.getAmount() - 1);
    slots.put(
        reserveKey,
        reserve.getAmount() == 0 ? "" : com.cloudxmc.cloudaircraft.util.ItemCodec.encode(reserve));
    PlaneData next =
        s.data
            .values(
                Math.min(s.fuelLimit(), s.data.fuel() + value),
                s.data.health(),
                s.data.locked(),
                s.data.trusted(),
                s.data.upgrades(),
                s.data.cargo(),
                s.data.dye())
            .withSlots(slots);
    s.base.setVelocity(new Vector());
    store
        .save(next)
        .whenComplete(
            (v, error) ->
                scheduler.entity(
                    s.base,
                    () -> {
                      if (!open || s.closed) return;
                      if (error == null) {
                        s.data = next;
                        s.last = next;
                      } else s.fuelRetryAt = s.ticks + 100;
                      s.busy.set(false);
                    }));
    return true;
  }

  public void boostReserve(Player player, PlaneSession session, PlaneData next) {
    transact(
        player,
        session,
        next,
        () -> session.boostUntil = session.ticks + 100,
        () -> text.send(player, "boosted"),
        () -> {});
  }

  private void tick(PlaneSession s) {
    if (s.closed || !open) return;
    if (!s.base.isValid()) {
      retired(s);
      return;
    }
    s.ticks++;
    if (s.busy.get()) {
      s.base.setVelocity(new Vector());
      return;
    }
    if (s.data.health() <= 0) {
      s.base.setVelocity(new Vector());
      if (s.ticks % 100 == 0) destroy(s);
      return;
    }
    // 乘客离线或原版下马后，下个实体 tick 清理 UUID 表，不跨区读取乘客。
    var entries = new ArrayList<>(s.occupants.entrySet());
    for (var entry : entries) {
      var box = models.seat(s.tracker, entry.getValue());
      if (box == null || !s.tracker.registry().mountedHitBox().containsKey(entry.getKey())) {
        s.occupants.remove(entry.getKey());
        aboard.remove(entry.getKey(), s.data.id());
        inputs.remove(entry.getKey());
        if (entry.getKey().equals(s.pilot)) {
          s.pilot = null;
          s.engine = false;
          models.engine(s.tracker, false);
        }
      }
    }
    // 原版骑乘只转头时不保证触发 PlayerMoveEvent；在玩家所属区持续获取角度快照。
    if (s.pilot != null && s.ticks % 2 == 0 && s.lookPending.compareAndSet(false, true)) {
      Player driver = Bukkit.getPlayer(s.pilot);
      if (driver == null) s.lookPending.set(false);
      else
        scheduler.entity(
            driver,
            () -> {
              try {
                aim(driver);
              } finally {
                s.lookPending.set(false);
              }
            },
            () -> s.lookPending.set(false));
    }
    ControlInput input =
        s.pilot == null ? ControlInput.NONE : inputs.getOrDefault(s.pilot, ControlInput.NONE);
    if (s.pilot == null)
      input =
          new ControlInput(
              false,
              false,
              false,
              false,
              false,
              false,
              false,
              s.flight.yaw(),
              s.flight.pitch(),
              System.nanoTime());
    input =
        new ControlInput(
            input.forward(),
            input.backward(),
            input.left(),
            input.right(),
            input.up(),
            input.down(),
            s.ticks < s.boostUntil,
            input.yaw(),
            input.pitch(),
            input.at());
    if ((s.engine || input.forward()) && refillReserve(s)) return;
    // 原模组通过油门启动；主界面没有另造发动机按钮，W 的新按下边沿直接启动。
    if (s.pilot != null && input.forward() && !s.forwardHeld && !s.engine) {
      boolean hasFuel = s.data.fuel() > 0 || s.type.id().equals("gyrodyne");
      if (hasFuel) {
        s.engine = true;
        models.engine(s.tracker, true);
      }
      Player pilot = Bukkit.getPlayer(s.pilot);
      if (pilot != null) {
        String message = hasFuel ? "engine-on" : "no-fuel";
        scheduler.entity(pilot, () -> text.send(pilot, message));
      }
    }
    s.forwardHeld = input.forward();
    boolean powered = s.engine && (s.data.fuel() > 0 || s.type.id().equals("gyrodyne"));
    if (s.engine && !powered) {
      s.engine = false;
      models.engine(s.tracker, false);
    }
    Location at = s.base.getLocation();
    boolean onGround = collisions.ground(at);
    s.flight =
        physics.step(
            s.type,
            s.flight,
            input,
            powered,
            onGround,
            s.level("engine"),
            s.level("propeller") + s.level("gears"),
            s.level("gyro"));
    String steering = input.left() ? "turn_left" : input.right() ? "turn_right" : "";
    if (!steering.equals(s.steering)) {
      if (!s.steering.isEmpty()) s.tracker.stopAnimation(s.steering);
      if (!steering.isEmpty()) s.tracker.animate(steering);
      s.steering = steering;
    }
    String pitchAnimation =
        input.pitch() < -10 ? "pitch_up" : input.pitch() > 10 ? "pitch_down" : "";
    if (!pitchAnimation.equals(s.pitchAnimation)) {
      if (!s.pitchAnimation.isEmpty()) s.tracker.stopAnimation(s.pitchAnimation);
      if (!pitchAnimation.isEmpty()) s.tracker.animate(pitchAnimation);
      s.pitchAnimation = pitchAnimation;
    }
    double angle = Math.toRadians(s.flight.yaw());
    Vector velocity =
        new Vector(
            -Math.sin(angle) * s.flight.speed(),
            s.flight.vertical(),
            Math.cos(angle) * s.flight.speed());
    if (at.getY() >= Math.min(settings.ceiling(), at.getWorld().getMaxHeight() - 4)
        && velocity.getY() > 0) velocity.setY(0);
    if (!at.getWorld().getWorldBorder().isInside(at.clone().add(velocity))) velocity.zero();
    int collision = collisions.inspect(at, velocity, s.type.radius());
    if (collision == CollisionService.UNKNOWN) {
      Location target = at.clone().add(velocity);
      boolean approved =
          s.ticks <= s.approvedUntil
              && s.collisionApproval != null
              && s.collisionApproval.getWorld().equals(target.getWorld())
              && s.collisionApproval.distanceSquared(target) < 0.04;
      if (!approved) {
        if (s.collisionPending && s.ticks - s.collisionRequest > 40) s.collisionPending = false;
        if (!s.collisionPending) {
          s.collisionPending = true;
          s.collisionRequest = s.ticks;
          long request = s.collisionRequest;
          Location expected = target.clone();
          collisions.query(
              at,
              velocity,
              s.type.radius(),
              blocked ->
                  scheduler.entity(
                      s.base,
                      () -> {
                        if (s.closed || s.collisionRequest != request) return;
                        s.collisionPending = false;
                        if (!blocked) {
                          s.collisionApproval = expected;
                          s.approvedUntil = s.ticks + 3;
                        }
                      }));
        }
        velocity.zero();
      }
    } else if (collision == CollisionService.BLOCKED) {
      if (s.flight.speed() > 0.25)
        damage(s.data.id(), s.flight.speed() * 3 / (1 + s.level("landing") * 0.5));
      velocity.zero();
      s.flight = FlightState.stopped(s.flight.yaw());
    }
    s.base.setRotation(s.flight.yaw(), s.flight.pitch());
    s.base.setVelocity(velocity);
    s.base.setFallDistance(0);
    double fuel =
        Math.max(
            0,
            s.data.fuel()
                - (powered && !s.type.id().equals("gyrodyne")
                    ? s.type.burn()
                        * (0.25 + s.flight.throttle())
                        * (input.boost() ? 1.5 : 1)
                        / (1 + s.level("economy") * 0.2 + s.level("pipes") * 0.1)
                    : 0));
    s.data =
        s.data
            .values(
                fuel,
                s.data.health(),
                s.data.locked(),
                s.data.trusted(),
                s.data.upgrades(),
                s.data.cargo(),
                s.data.dye())
            .at("ACTIVE", at.getWorld().getName(), at.getX(), at.getY(), at.getZ(), s.flight.yaw());
    s.last = s.data;
    if (s.ticks % settings.autosave() == 0) store.save(s.last);
    if (s.ticks % 10 == 0 && s.pilot != null) {
      UUID pilot = s.pilot;
      PlaneData snap = s.last;
      double speed = s.flight.speed() * 72, throttle = s.flight.throttle() * 100;
      String hud =
          s.level("hud") > 0 ? "hud-advanced" : s.level("dials") > 0 ? "hud-dials" : "hud-basic";
      Map<String, String> values =
          Map.of(
              "name",
              s.type.name(),
              "speed",
              String.format(Locale.ROOT, "%.0f", speed),
              "fuel",
              String.format(Locale.ROOT, "%.0f", snap.fuel()),
              "hp",
              String.format(Locale.ROOT, "%.0f", snap.health()),
              "throttle",
              String.format(Locale.ROOT, "%.0f", throttle),
              "altitude",
              Integer.toString((int) snap.y()),
              "heading",
              String.format(Locale.ROOT, "%.0f", (snap.yaw() % 360 + 360) % 360),
              "percentage",
              String.format(Locale.ROOT, "%.0f", 100 * snap.fuel() / s.fuelLimit()),
              "engine",
              settings.menu(powered ? "engine-state.on" : "engine-state.off"));
      Player p = Bukkit.getPlayer(pilot);
      if (p != null)
        scheduler.entity(p, () -> p.sendActionBar(text.parse(settings.message(hud), values)));
    }
  }

  private void retired(PlaneSession s) {
    active.remove(s.last.id(), s);
    s.closed = true;
    if (s.tick != null) s.tick.cancel();
    s.occupants
        .keySet()
        .forEach(
            u -> {
              aboard.remove(u, s.last.id());
              inputs.remove(u);
            });
    s.occupants.clear();
    if (!s.busy.get()) store.save(s.last);
  }

  private void remove(PlaneSession s) {
    s.closed = true;
    if (s.tick != null) s.tick.cancel();
    models.close(s.tracker);
    s.occupants
        .keySet()
        .forEach(
            u -> {
              aboard.remove(u, s.last.id());
              inputs.remove(u);
            });
    s.occupants.clear();
    s.base.remove();
    active.remove(s.data.id(), s);
  }

  public void give(Player p, ItemStack item) {
    for (ItemStack left : p.getInventory().addItem(item).values())
      p.getWorld().dropItemNaturally(p.getLocation(), left);
  }

  public void close() {
    open = false;
    ready = false;
    for (PlaneSession s : List.copyOf(active.values())) {
      if (!s.busy.get()) store.save(s.last);
      if (s.tick != null) s.tick.cancel();
      scheduler.cleanup(s.base, () -> remove(s));
    }
    aboard.clear();
    inputs.clear();
    placing.clear();
    placingOwners.clear();
    active.clear();
    menu = (p, id) -> {};
    refresh = (p, id) -> {};
  }
}
