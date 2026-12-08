package com.cloudxmc.cloudaircraft.manager;

import com.cloudxmc.cloudaircraft.scheduler.TaskScheduler;
import com.cloudxmc.cloudaircraft.storage.ItemReturnStore;
import com.cloudxmc.cloudaircraft.util.ItemCodec;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/** 有界物品预留与离线返还；跨线程只保存 UUID、编码字符串和原子状态。 */
public final class ItemReturnService {
  public static final class Reservation {
    private final ItemReturnStore.Entry entry;
    private final AtomicBoolean settled = new AtomicBoolean(), writing = new AtomicBoolean(),
        delivering = new AtomicBoolean();
    private volatile boolean failed, durable;
    private Reservation(ItemReturnStore.Entry entry) { this.entry = entry; }
  }

  private final ConcurrentMap<UUID, Reservation> pending = new ConcurrentHashMap<>();
  private final Semaphore capacity = new Semaphore(4096);
  private final ItemReturnStore store;
  private final TaskScheduler scheduler;
  private final Plugin plugin;
  private volatile boolean open = true, accepting;

  public ItemReturnService(Plugin plugin, ItemReturnStore store, TaskScheduler scheduler) {
    this.plugin = plugin;
    this.store = store;
    this.scheduler = scheduler;
  }

  public CompletableFuture<Void> load() {
    return store.load().thenAccept(entries -> {
      if (!open) return;
      for (var entry : entries) {
        if (!capacity.tryAcquire()) throw new IllegalStateException("return limit");
        Reservation reservation = new Reservation(entry);
        reservation.settled.set(true);
        reservation.failed = reservation.durable = true;
        pending.put(entry.id(), reservation);
      }
      if (!open) return;
      accepting = true;
      scheduler.global(this::retry);
    });
  }

  /** 调用者仍拥有玩家，且必须在扣物之前申请名额。 */
  public Reservation reserve(Player player, ItemStack item) {
    if (!accepting || !capacity.tryAcquire()) return null;
    try {
      var reservation = new Reservation(new ItemReturnStore.Entry(
          UUID.randomUUID(), player.getUniqueId(), ItemCodec.encode(item)));
      pending.put(reservation.entry.id(), reservation);
      return reservation;
    } catch (RuntimeException e) { capacity.release(); throw e; }
  }

  /** 必须直接由写盘结果结算；不依赖机体或玩家调度仍然存活。 */
  public void settle(Reservation reservation, boolean committed) {
    if (!reservation.settled.compareAndSet(false, true)) return;
    if (committed) remove(reservation);
    else {
      reservation.failed = true;
      persist(reservation);
    }
  }

  private void persist(Reservation reservation) {
    if (!reservation.writing.compareAndSet(false, true)) return;
    store.save(reservation.entry).whenComplete((v, error) -> {
      reservation.durable = error == null;
      reservation.writing.set(false);
      if (error == null && open) schedule(reservation);
    });
  }

  private void retry() {
    if (!open) return;
    for (Reservation reservation : pending.values()) {
      if (!reservation.failed) continue;
      if (reservation.durable) schedule(reservation);
      else persist(reservation);
    }
    scheduler.globalDelayed(this::retry, 100);
  }

  private void schedule(Reservation reservation) {
    scheduler.global(() -> {
      if (!open) return;
      Player player = Bukkit.getPlayer(reservation.entry.player());
      if (player != null) scheduler.entity(player, () -> deliver(player, reservation));
    });
  }

  public void joined(Player player) {
    if (accepting) {
      // 已删除日志但玩家在清理回调前退出：上线时清除无对应日志的旧标记。
      for (NamespacedKey key : Set.copyOf(player.getPersistentDataContainer().getKeys())) {
        if (!key.getNamespace().equals(plugin.getName().toLowerCase(Locale.ROOT))
            || !key.getKey().startsWith("returned_")) continue;
        boolean retained = pending.values().stream().anyMatch(r -> marker(r).equals(key));
        if (!retained) player.getPersistentDataContainer().remove(key);
      }
    }
    for (Reservation reservation : pending.values())
      if (reservation.entry.player().equals(player.getUniqueId())) deliver(player, reservation);
  }

  private NamespacedKey marker(Reservation reservation) {
    return new NamespacedKey(plugin, "returned_" + reservation.entry.id().toString().replace("-", ""));
  }

  private void deliver(Player player, Reservation reservation) {
    if (!open || !player.isOnline() || !reservation.failed || !reservation.durable
        || !reservation.delivering.compareAndSet(false, true)) return;
    NamespacedKey marker = marker(reservation);
    if (!player.getPersistentDataContainer().has(marker)) {
      ItemStack stack = ItemCodec.decode(reservation.entry.item());
      // 满背包不跨区掉落：保留剩余快照，待玩家腾出完整容量后再领取。
      int room = 0;
      for (ItemStack slot : player.getInventory().getStorageContents())
        room += slot == null || slot.getType().isAir() ? stack.getMaxStackSize()
            : slot.isSimilar(stack) ? Math.max(0, stack.getMaxStackSize() - slot.getAmount()) : 0;
      if (room < stack.getAmount()) { reservation.delivering.set(false); return; }
      player.getInventory().addItem(stack);
      // 与物品一起由核心保存到同一份玩家数据，删除日志失败后重登也不会重复给物。
      player.getPersistentDataContainer().set(marker, PersistentDataType.BYTE, (byte) 1);
    }
    store.delete(reservation.entry.id()).whenComplete((v, error) -> {
      if (error == null) {
        remove(reservation);
        if (open) scheduler.entity(player, () -> player.getPersistentDataContainer().remove(marker));
      } else reservation.delivering.set(false);
    });
  }

  private void remove(Reservation reservation) {
    if (pending.remove(reservation.entry.id(), reservation)) capacity.release();
  }

  public void stopAccepting() { accepting = false; open = false; }

  /** 只在机体存储执行器已经结束后调用；所有未完成预留此时均已结算。 */
  public void close() {
    var writes = new ArrayList<CompletableFuture<Void>>();
    for (Reservation reservation : pending.values())
      if (reservation.failed && !reservation.durable) writes.add(store.save(reservation.entry));
    CompletableFuture.allOf(writes.toArray(CompletableFuture[]::new))
        .whenComplete((v, error) -> { store.close(); pending.clear(); });
  }
}
