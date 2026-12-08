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
  private final Set<UUID> deleting = ConcurrentHashMap.newKeySet();
  private final ConcurrentMap<UUID, CompletableFuture<DeleteResult>> deletionRequests = new ConcurrentHashMap<>();
  private final FlightPhysics physics = new FlightPhysics();
  private final CollisionService collisions;
  private final OriginalFuelService fuelService;
  private final OriginalFlightMessages flightMessages;
  private final ItemReturnService itemReturns;
  private final WeaponSlots weaponSlots;
  private final NamespacedKey entityKey;
  private volatile boolean open = true, ready;
  private BiConsumer<Player, UUID> menu = (p, id) -> {};
  private BiPredicate<Player, AircraftInteraction> riderInteraction = (p, target) -> false;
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
    weaponSlots = new WeaponSlots(items);
    itemReturns = new ItemReturnService(p, new ItemReturnStore(
        p.getDataFolder().toPath().resolve("item-returns"), p.getLogger(),
        s.message("store-write-error")), scheduler);
    collisions = new CollisionService(scheduler);
    fuelService = new OriginalFuelService(s, items, store, scheduler, () -> open);
    flightMessages = new OriginalFlightMessages(s);
    entityKey = new NamespacedKey(p, "plane");
  }

  public void menu(BiConsumer<Player, UUID> menu) {
    this.menu = menu;
  }

  public void riderInteraction(BiPredicate<Player, AircraftInteraction> callback) {
    riderInteraction = callback;
  }

  public void refresh(BiConsumer<Player, UUID> callback) {
    this.refresh = callback;
  }

  public boolean ready() {
    return ready && open;
  }

  public void start() {
    CompletableFuture.allOf(store.load(), itemReturns.load())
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
    if (!open || active.containsKey(d.id()) || deleting.contains(d.id())
        || store.get(d.id()) == null || !store.get(d.id()).status().equals("ACTIVE")) return;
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
                d.owner().equals(owner) && !d.status().equals("DELETED")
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

  /** 只读诊断快照，不把内部 Entity/Session 暴露给调用者。 */
  public FlightState flightSnapshot(UUID id) {
    PlaneSession s = active.get(id);
    return s == null ? null : s.flight;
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
            i.isSneak() || i.isSprint(),
            false,
            p.getLocation().getYaw(),
            p.getLocation().getPitch(),
            System.nanoTime(), p.getGameMode() == GameMode.CREATIVE, p.getFoodLevel()));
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
                System.nanoTime(), p.getGameMode() == GameMode.CREATIVE, p.getFoodLevel()));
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
    if (!collisions.space(at, type.id())) {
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
    if (!open || active.containsKey(d.id()) || deleting.contains(d.id())
        || store.get(d.id()) == null || !store.get(d.id()).status().equals("ACTIVE")) return false;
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
                if (event.getHand() == kr.toxicity.model.api.nms.ModelInteractionHand.RIGHT
                    && event.getWho() instanceof BukkitPlayer bp) {
                  Player p = bp.source();
                  AircraftInteraction target = new AircraftInteraction(d.id(), event.getHitBox().id());
                  scheduler.entity(
                      p,
                      () -> {
                        if (riderInteraction.test(p, target)) return;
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
    if (s == null || deleting.contains(id) || s.closed) {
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
    touch(s);
    return s;
  }

  private void touch(PlaneSession session) {
    session.data = session.data.used(System.currentTimeMillis());
    session.last = session.data;
  }

  /** 跨线程仅返回不可变档案，不暴露实体和会话。 */
  public List<PlaneData> records() {
    Map<UUID, PlaneData> result = new HashMap<>();
    store.all().forEach(d -> result.put(d.id(), d));
    active.values().forEach(s -> result.put(s.last.id(), s.last));
    return List.copyOf(result.values());
  }

  public enum DeleteResult { DELETED, MISSING, ALREADY_DELETED, BUSY, USED, ERROR }

  /** cutoff=0 表示管理员显式删除；自动清理必须在机体拥有者重新检查闲置和乘客。 */
  public CompletableFuture<DeleteResult> delete(UUID id, long cutoff) {
    var result = new CompletableFuture<DeleteResult>();
    if (!ready()) { result.complete(DeleteResult.BUSY); return result; }
    PlaneData data = view(id);
    if (data == null) { result.complete(DeleteResult.MISSING); return result; }
    if (data.status().equals("DELETED")) { result.complete(DeleteResult.ALREADY_DELETED); return result; }
    if (!deleting.add(id)) { result.complete(DeleteResult.BUSY); return result; }
    deletionRequests.put(id, result);
    result.whenComplete((v, e) -> { deleting.remove(id); deletionRequests.remove(id, result); });
    if (!open) { result.complete(DeleteResult.BUSY); return result; }
    deleteOwned(id, cutoff, result);
    return result;
  }

  private void deleteOwned(UUID id, long cutoff, CompletableFuture<DeleteResult> result) {
    PlaneSession session = active.get(id);
    if (session != null) {
      scheduler.entity(session.base, () -> {
        if (!open || session.closed || active.get(id) != session) {
          result.complete(DeleteResult.BUSY); return;
        }
        if (cutoff > 0 && (!session.data.idle(cutoff) || !session.occupants.isEmpty())) {
          result.complete(DeleteResult.USED); return;
        }
        if (!session.busy.compareAndSet(false, true)) { result.complete(DeleteResult.BUSY); return; }
        PlaneData archived = session.data.deleted(System.currentTimeMillis(), cutoff == 0 ? "command" : "idle");
        store.save(archived).whenComplete((v, error) -> scheduler.entity(session.base, () -> {
          if (error != null) {
            session.busy.set(false); result.complete(DeleteResult.ERROR); return;
          }
          session.data = archived; session.last = archived;
          try { remove(session); result.complete(DeleteResult.DELETED); }
          catch (RuntimeException failure) { result.complete(DeleteResult.ERROR); }
        }, () -> result.complete(error == null ? DeleteResult.DELETED : DeleteResult.ERROR)));
      }, () -> result.complete(DeleteResult.BUSY));
      return;
    }
    // 未激活机体没有可访问的活对象；deleting 门控阻止加载/放置同时生成。
    PlaneData snapshot = store.get(id);
    if (snapshot == null) { result.complete(DeleteResult.MISSING); return; }
    scheduler.global(() -> {
      World world = Bukkit.getWorld(snapshot.world());
      Runnable commit = () -> {
        if (!open) { result.complete(DeleteResult.BUSY); return; }
        if (active.containsKey(id)) { deleteOwned(id, cutoff, result); return; }
        PlaneData data = store.get(id);
        if (data == null) { result.complete(DeleteResult.MISSING); return; }
        if (cutoff > 0 && !data.idle(cutoff)) { result.complete(DeleteResult.USED); return; }
        store.save(data.deleted(System.currentTimeMillis(), cutoff == 0 ? "command" : "idle"))
            .whenComplete((v, error) -> result.complete(error == null ? DeleteResult.DELETED : DeleteResult.ERROR));
      };
      if (world == null) commit.run();
      else scheduler.region(new Location(world, snapshot.x(), snapshot.y(), snapshot.z()), commit);
    });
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
      s.flight = s.flight.resetInput();
      s.fuelNotice = 0;
      s.gyroReadyNotice = false;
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
              System.nanoTime(), p.getGameMode() == GameMode.CREATIVE, p.getFoodLevel()));
    }
    text.send(p, s.properties.airplane() ? "controls-fixed" : s.properties.gyrodyne() ? "controls-gyro" : "controls-rotor");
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

  /** 仅由玩家拥有者查询；骑乘共享区域，仍显式检查机体拥有权。 */
  public boolean currentSeat(Player player, int hitBoxId) {
    UUID id = aboard.get(player.getUniqueId());
    PlaneSession session = id == null ? null : active.get(id);
    if (session == null || !scheduler.owned(player) || !scheduler.owned(session.base)) return false;
    var mounted = session.tracker.registry().mountedHitBox().get(player.getUniqueId());
    return mounted != null && mounted.hitBox().id() == hitBoxId;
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
      session.flight = session.flight.resetInput();
      session.fuelNotice = 0;
      session.gyroReadyNotice = false;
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
    if (fuelService.utilization(s, inputs.getOrDefault(p.getUniqueId(), ControlInput.NONE)) <= 0) {
      text.send(p, "no-fuel");
      return;
    }
    s.engine = !s.engine;
    s.flight = s.flight.target(s.engine ? 1 : 0);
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

  public ItemReturnService.Reservation reserveInput(Player player, ItemStack item) {
    var reservation = itemReturns.reserve(player, item);
    if (reservation == null) text.send(player, "busy");
    return reservation;
  }

  public void returnPendingItems(Player player) { itemReturns.joined(player); }

  public void transactDeposit(Player player, PlaneSession session, PlaneData next,
      ItemReturnService.Reservation reservation) {
    transact(player, session, next, () -> {}, () -> {}, () -> {}, false,
        committed -> itemReturns.settle(reservation, committed));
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
    transact(p, s, next, committed, success, rollback, returnOnLogout, ignored -> {});
  }

  private void transact(Player p, PlaneSession s, PlaneData next, Runnable committed,
      Runnable success, Runnable rollback, boolean returnOnLogout, Consumer<Boolean> settled) {
    if (!open || !s.busy.compareAndSet(false, true)) {
      settled.accept(false);
      rollback.run();
      text.send(p, "busy");
      return;
    }
    PlaneData previous = s.data;
    store
        .save(next)
        .whenComplete(
            (v, error) -> {
              // 物品预留先按真实写盘结果结算，不依赖玩家/机体调度器仍然存在。
              settled.accept(error == null);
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
                    });
            });
  }

  public void refreshVisuals(PlaneSession s) {
    s.properties = settings.properties(s.type.id(), s.data.upgrades());
    // 模组对染色/未染色气囊互斥绘制，不能叠加两个同位置表面。
    boolean dyed = !s.data.dye().equalsIgnoreCase("WHITE");
    for (String part : List.of("colored", "uncolored"))
      s.tracker.update(
          kr.toxicity.model.api.tracker.TrackerUpdateAction.togglePart(
              part.equals("colored") == dyed),
          ModelParts.subtree(part));
    Map<Integer, String> equipped = weaponSlots.read(s.data);
    for (int slot = 0; slot < s.type.weapons(); slot++)
      for (String weapon : List.of("heavy_crossbow", "rotary_cannon", "bomb_bay"))
        models.weapon(
            s.tracker, weapon, slot, weapon.equals(equipped.get(slot)));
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
          ModelParts.subtree("banner_slot"));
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
        || !Double.isFinite(amount)
        || amount <= 0) return;
    double effective = amount / (1 + s.level("armor") * 0.35);
    if (s.busy.get()) {
      s.pendingDamage = Math.min(100000, s.pendingDamage + effective);
      return;
    }
    applyDamage(s, effective);
  }

  private void applyDamage(PlaneSession s, double effective) {
    double hp = Math.max(0, s.data.health() - effective - s.pendingDamage);
    s.pendingDamage = 0;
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

  public void boostReserve(Player player, PlaneSession session, PlaneData next) {
    boostReserve(player, session, next, 50);
  }

  public void boostReserve(Player player, PlaneSession session, PlaneData next, int ticks) {
    transact(
        player,
        session,
        next,
        () -> session.boostUntil = session.ticks + Math.max(0, ticks),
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
    // 有乘客即有人使用；无乘客的风吹、惯性和自然下落不刷新闲置时间。
    if (!s.occupants.isEmpty() && s.ticks % 20 == 0) touch(s);
    if (s.pendingDamage > 0) applyDamage(s, 0);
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
    Location at = s.base.getLocation();
    boolean onGround = collisions.supported(at, s.type.id());
    boolean water = s.base.isInWater(), lava = s.base.isInLava();
    double fluidHeight = water ? collisions.fluidHeight(at) : 0;
    double heightLoss = Double.isNaN(s.lastFlightY) ? 0 : s.lastFlightY - at.getY();
    s.lastFlightY = at.getY();
    double utilization = fuelService.utilization(s, input);
    s.flight = physics.step(s.properties, s.flight, input,
        new FlightEnvironment(s.pilot != null, onGround, water, lava,
            s.base.isUnderWater(), fluidHeight, heightLoss, utilization, s.ticks,
            (int) Math.max(0, s.boostUntil - s.ticks), at.getWorld().hasStorm() ? 1 : 0,
            at.getWorld().isThundering() ? 1 : 0,
            settings.clearWind(), settings.rainWind(), settings.thunderWind()));
    boolean powered = s.flight.enginePower() * Math.sqrt(utilization) > 0.01;
    if (s.engine != powered) {
      s.engine = powered;
      models.engine(s.tracker, powered);
    }
    // GyrodyneEntity.tick：蹬踏消耗饥饿；只将数值交给玩家拥有者，不跨区读写 Player。
    if (s.properties.gyrodyne() && s.pilot != null && !input.creative()) {
      s.exhaustionPending += (float) s.flight.throttle() * s.properties.get("fuel")
          * settings.fuelConsumption() * 0.025f;
      if (s.ticks % 10 == 0) {
        float exhaustion = s.exhaustionPending;
        s.exhaustionPending = 0;
        Player pilot = Bukkit.getPlayer(s.pilot);
        UUID expected = s.data.id();
        if (pilot != null) scheduler.entity(pilot, () -> {
          if (Objects.equals(aboard.get(pilot.getUniqueId()), expected)
              && pilot.getGameMode() != GameMode.CREATIVE)
            pilot.setExhaustion(Math.min(40, pilot.getExhaustion() + exhaustion));
        });
      }
    }
    String steering = input.left() ? "turn_left" : input.right() ? "turn_right" : "";
    if (!steering.equals(s.steering)) {
      if (!s.steering.isEmpty()) s.tracker.stopAnimation(s.steering);
      if (!steering.isEmpty()) s.tracker.animate(steering);
      s.steering = steering;
    }
    String pitchAnimation =
        input.backward() ? "pitch_up" : input.forward() ? "pitch_down" : "";
    if (!pitchAnimation.equals(s.pitchAnimation)) {
      if (!s.pitchAnimation.isEmpty()) s.tracker.stopAnimation(s.pitchAnimation);
      if (!pitchAnimation.isEmpty()) s.tracker.animate(pitchAnimation);
      s.pitchAnimation = pitchAnimation;
    }
    Vector velocity = new Vector(s.flight.vx(), s.flight.vertical(), s.flight.vz());
    if (!at.getWorld().getWorldBorder().isInside(at.clone().add(velocity))) velocity.zero();
    CollisionBox box = CollisionBox.aircraft(s.type.id(), at.getX(), at.getY(), at.getZ());
    CollisionBox.Motion motion = collisions.resolve(at, box, velocity);
    if (!motion.known()) {
      boolean approved = s.collisionMotion != null && s.ticks <= s.approvedUntil
          && s.collisionApproval != null && s.collisionApproval.getWorld().equals(at.getWorld())
          && s.collisionApproval.distanceSquared(at) < 1e-12;
      if (approved) {
        // 异区结果只应用于同一静止起点一次，不能复用到已经移动的新位置。
        motion = s.collisionMotion;
        s.collisionMotion = null;
      } else {
        if (s.collisionPending && s.ticks - s.collisionRequest > 40) s.collisionPending = false;
        if (!s.collisionPending) {
          s.collisionPending = true;
          s.collisionRequest = s.ticks;
          long request = s.collisionRequest;
          Location expected = at.clone();
          collisions.queryMotion(at, box, velocity, resolved -> scheduler.entity(s.base, () -> {
            if (!open || s.closed || s.collisionRequest != request) return;
            s.collisionPending = false;
            if (resolved.known()) {
              s.collisionApproval = expected;
              s.collisionMotion = resolved;
              s.approvedUntil = s.ticks + 3;
            }
          }));
        }
        velocity.zero();
      }
    }
    if (motion.known()) {
      double horizontalError = Math.hypot(velocity.getX()-motion.x(), velocity.getZ()-motion.z());
      if (horizontalError > .25)
        damage(s.data.id(), horizontalError * 3 / (1 + s.level("landing") * .5));
      // 撞地只裁剪向下速度，继续保留跑道推力；撞墙同样只裁剪受阻方向。
      velocity.setX(motion.x()).setY(motion.y()).setZ(motion.z());
    }
    s.base.setRotation(s.flight.yaw(), s.flight.pitch());
    s.base.setVelocity(velocity);
    s.base.setFallDistance(0);
    s.data =
        s.data
            .values(
                s.data.fuel(),
                s.data.health(),
                s.data.locked(),
                s.data.trusted(),
                s.data.upgrades(),
                s.data.cargo(),
                s.data.dye())
            .at("ACTIVE", at.getWorld().getName(), at.getX(), at.getY(), at.getZ(), s.flight.yaw());
    // 将实际裁剪后的速度回写纯数值状态，不能在下一 tick 恢复被碰撞拒绝的动量。
    s.flight = s.flight.velocity(velocity.getX(), velocity.getY(), velocity.getZ());
    fuelService.tick(s);
    s.last = s.data;
    if (!s.busy.get() && s.ticks % settings.autosave() == 0) store.save(s.last);
    if (s.ticks % 10 == 0) {
      String notice = flightMessages.update(s, input, fuelService.utilization(s, input));
      if (notice != null && s.pilot != null) {
        Player pilot = Bukkit.getPlayer(s.pilot);
        UUID expected = s.data.id();
        if (pilot != null) scheduler.entity(pilot, () -> {
          if (Objects.equals(aboard.get(pilot.getUniqueId()), expected))
            text.actionBar(pilot, notice);
        });
      }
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
    try { models.close(s.tracker); }
    finally {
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
  }

  public void give(Player p, ItemStack item) {
    for (ItemStack left : p.getInventory().addItem(item).values())
      p.getWorld().dropItemNaturally(p.getLocation(), left);
  }

  public void close() {
    open = false;
    itemReturns.stopAccepting();
    store.terminated().thenRun(itemReturns::close);
    ready = false;
    for (PlaneSession s : List.copyOf(active.values())) {
      if (!s.busy.get() && !deleting.contains(s.last.id())) store.save(s.last);
      if (s.tick != null) s.tick.cancel();
      scheduler.cleanup(s.base, () -> remove(s));
    }
    aboard.clear();
    inputs.clear();
    placing.clear();
    placingOwners.clear();
    deletionRequests.values().forEach(future -> future.complete(DeleteResult.BUSY));
    deletionRequests.clear();
    deleting.clear();
    active.clear();
    menu = (p, id) -> {};
    refresh = (p, id) -> {};
  }
}
