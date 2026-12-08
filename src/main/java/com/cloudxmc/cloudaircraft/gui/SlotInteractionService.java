package com.cloudxmc.cloudaircraft.gui;

import com.cloudxmc.cloudaircraft.config.*;
import com.cloudxmc.cloudaircraft.flight.PlaneSession;
import com.cloudxmc.cloudaircraft.manager.AircraftManager;
import com.cloudxmc.cloudaircraft.scheduler.TaskScheduler;
import com.cloudxmc.cloudaircraft.storage.PlaneData;
import com.cloudxmc.cloudaircraft.text.TextService;
import java.util.*;
import java.util.function.Consumer;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.ItemStack;
import com.cloudxmc.cloudaircraft.util.PlayerRateLimits;

/** 原生左右键、Shift 与拖入的事务适配；玩家物品只在所属上下文扣除/发放。 */
public final class SlotInteractionService {
  private final Settings settings;
  private final AircraftManager planes;
  private final AircraftSlotInventory slots;
  private final TextService text;
  private final TaskScheduler scheduler;
  private final PlayerRateLimits limits;

  public SlotInteractionService(
      Settings settings,
      AircraftManager planes,
      AircraftSlotInventory slots,
      TextService text,
      TaskScheduler scheduler,
      PlayerRateLimits limits) {
    this.settings = settings;
    this.planes = planes;
    this.slots = slots;
    this.text = text;
    this.scheduler = scheduler;
    this.limits = limits;
  }

  private PlaneSession local(Player p, AircraftMenuHolder h, boolean owner) {
    return planes.local(p, h.plane, owner);
  }

  private OriginalGuiLayout.Slot description(PlaneData data, int raw, int page) {
    return settings.layout(data.type()).slots().stream()
        .filter(s -> s.slot() == raw)
        .findFirst()
        .map(
            s ->
                s.type().equals("inventory")
                    ? new OriginalGuiLayout.Slot(
                        raw,
                        s.type(),
                        s.index()
                            + page
                                * (int)
                                    settings.layout(data.type()).slots().stream()
                                        .filter(v -> v.type().equals("inventory"))
                                        .count())
                    : s)
        .orElse(null);
  }

  private boolean valid(PlaneSession session, OriginalGuiLayout.Slot slot) {
    return slot != null
        && (!slot.type().equals("inventory") || slot.index() < session.type.cargo());
  }

  private static ItemStack amount(ItemStack stack, int count) {
    if (stack == null || count <= 0) return null;
    ItemStack copy = stack.clone();
    copy.setAmount(count);
    return copy;
  }

  private void deposit(
      Player p,
      PlaneSession session,
      PlaneData next,
      ItemStack input,
      int count,
      Consumer<ItemStack> replace) {
    ItemStack cost = amount(input, count);
    var reservation = planes.reserveInput(p, cost);
    if (reservation == null) return;
    replace.accept(amount(input, input.getAmount() - count));
    planes.transactDeposit(p, session, next, reservation);
  }

  private void output(Player p, AircraftMenuHolder h, ItemStack stack, boolean shift) {
    if (!shift
        && p.getOpenInventory().getTopInventory().getHolder() == h
        && p.getItemOnCursor().getType().isAir()) p.setItemOnCursor(stack);
    else planes.give(p, stack);
  }

  public void click(InventoryClickEvent event, AircraftMenuHolder holder) {
    event.setCancelled(true);
    if (!(event.getWhoClicked() instanceof Player p)
        || !holder.viewer.equals(p.getUniqueId())
        || event.getClickedInventory() == null) return;
    boolean bottom = event.getClickedInventory().equals(p.getInventory());
    if (bottom && !event.isShiftClick()) {
      // 收集到光标会跨上方容器取物，必须拦截；背包自己的常规点击继续原生执行。
      if (Set.of(
              ClickType.LEFT,
              ClickType.RIGHT,
              ClickType.NUMBER_KEY,
              ClickType.SWAP_OFFHAND,
              ClickType.DROP,
              ClickType.CONTROL_DROP)
          .contains(event.getClick())) event.setCancelled(false);
      return;
    }
    if (event.getClick() != ClickType.LEFT
        && event.getClick() != ClickType.RIGHT
        && !event.isShiftClick()) return;
    if (!allow(p)) return;
    if (bottom) {
      quickInsert(p, holder, event.getSlot());
      return;
    }
    PlaneData view = planes.view(holder.plane);
    if (view == null) return;
    var slot = description(view, event.getRawSlot(), holder.number);
    if (slot == null) return;
    PlaneSession session = local(p, holder, !slot.type().equals("inventory"));
    if (session == null || !valid(session, slot)) return;
    ItemStack target = slots.get(session.data, slot.type(), slot.index());
    ItemStack cursor = p.getItemOnCursor();
    boolean empty = cursor.getType().isAir();
    if (event.isShiftClick() || empty) {
      if (target == null) return;
      int count =
          event.isShiftClick()
              ? Math.min(target.getAmount(), room(p, target))
              : event.isRightClick() ? (target.getAmount() + 1) / 2 : target.getAmount();
      if (count <= 0) return;
      PlaneData next =
          slots.put(
              session.data, slot.type(), slot.index(), amount(target, target.getAmount() - count));
      ItemStack result = amount(target, count);
      planes.transactWithOutput(
          p, session, next, () -> output(p, holder, result, event.isShiftClick()));
      return;
    }
    if (!slots.accepts(session.data, slot.type(), slot.index(), cursor)) {
      text.send(p, "invalid-slot");
      return;
    }
    // 不同物品先取出再放入；避免异步提交期间交换物品在玩家离线时产生双向归还。
    if (target != null && !target.isSimilar(cursor)) {
      text.send(p, "slot-occupied");
      return;
    }
    int count =
        Math.min(
            event.isRightClick() ? 1 : cursor.getAmount(),
            slots.limit(slot.type(), cursor) - (target == null ? 0 : target.getAmount()));
    if (count <= 0) return;
    ItemStack inserted = amount(cursor, count + (target == null ? 0 : target.getAmount()));
    PlaneData next = slots.put(session.data, slot.type(), slot.index(), inserted);
    deposit(p, session, next, cursor, count, p::setItemOnCursor);
  }

  private int room(Player p, ItemStack item) {
    int room = 0;
    for (ItemStack stack : p.getInventory().getStorageContents())
      room +=
          stack == null
              ? item.getMaxStackSize()
              : stack.isSimilar(item) ? Math.max(0, item.getMaxStackSize() - stack.getAmount()) : 0;
    return room;
  }

  private void quickInsert(Player p, AircraftMenuHolder holder, int source) {
    PlaneSession session = local(p, holder, false);
    if (session == null) return;
    ItemStack input = p.getInventory().getItem(source);
    if (input == null || input.getType().isAir()) return;
    PlaneData next = session.data;
    int remaining = input.getAmount();
    List<OriginalGuiLayout.Slot> targets = new ArrayList<>(settings.layout(next.type()).slots());
    for (int pass = 0; pass < 2 && remaining > 0; pass++) {
      for (var raw : targets) {
        var slot = description(next, raw.slot(), holder.number);
        if (!valid(session, slot) || !slots.accepts(next, slot.type(), slot.index(), input)) continue;
        if (!slot.type().equals("inventory")
            && !session.data.owner().equals(p.getUniqueId())
            && !p.hasPermission("cloudaircraft.admin")) continue;
        ItemStack old = slots.get(next, slot.type(), slot.index());
        if ((pass == 0 && old == null) || (pass == 1 && old != null)) continue;
        if (old != null && !old.isSimilar(input)) continue;
        int count =
            Math.min(
                remaining, slots.limit(slot.type(), input) - (old == null ? 0 : old.getAmount()));
        if (count <= 0) continue;
        next =
            slots.put(
                next,
                slot.type(),
                slot.index(),
                amount(input, count + (old == null ? 0 : old.getAmount())));
        remaining -= count;
        if (remaining == 0 || pass == 1) break;
      }
    }
    int moved = input.getAmount() - remaining;
    if (moved <= 0) return;
    deposit(p, session, next, input, moved, left -> p.getInventory().setItem(source, left));
  }

  public void drag(InventoryDragEvent event, AircraftMenuHolder holder) {
    int size = event.getView().getTopInventory().getSize();
    if (event.getRawSlots().stream().allMatch(i -> i >= size)) return;
    event.setCancelled(true);
    if (!(event.getWhoClicked() instanceof Player p) || !holder.viewer.equals(p.getUniqueId()))
      return;
    // 只在完整 DragEvent 限速，不干扰原生开始/添加格子/结束的协议组装。
    if (!allow(p)) return;
    ItemStack old = event.getOldCursor().clone();
    Map<Integer, ItemStack> changes = new HashMap<>();
    event.getNewItems().forEach((raw, item) -> changes.put(raw, item.clone()));
    // 核心会在取消 DragEvent 后恢复旧光标，因此必须下一 tick 才预留输入。
    scheduler.entity(p, () -> applyDrag(p, holder, old, changes));
  }

  private void applyDrag(
      Player p, AircraftMenuHolder holder, ItemStack old, Map<Integer, ItemStack> changes) {
    if (p.getOpenInventory().getTopInventory().getHolder() != holder
        || !old.isSimilar(p.getItemOnCursor())
        || old.getAmount() != p.getItemOnCursor().getAmount()) return;
    PlaneSession session = local(p, holder, false);
    if (session == null) return;
    PlaneData next = session.data;
    int inserted = 0;
    for (var change : changes.entrySet()) {
      var slot = description(next, change.getKey(), holder.number);
      if (!valid(session, slot)
          || !slots.accepts(next, slot.type(), slot.index(), old)
          || change.getValue().getAmount() > slots.limit(slot.type(), old)) return;
      if (!slot.type().equals("inventory")
          && !session.data.owner().equals(p.getUniqueId())
          && !p.hasPermission("cloudaircraft.admin")) return;
      ItemStack before = slots.get(next, slot.type(), slot.index());
      if (before != null && !before.isSimilar(old)) return;
      int added = change.getValue().getAmount() - (before == null ? 0 : before.getAmount());
      if (added <= 0) return;
      inserted += added;
      next = slots.put(next, slot.type(), slot.index(), change.getValue());
    }
    if (inserted <= 0 || inserted > old.getAmount()) return;
    deposit(p, session, next, old, inserted, p::setItemOnCursor);
  }

  private boolean allow(Player player) {
    return limits.allow(player.getUniqueId(), PlayerRateLimits.Channel.OPERATION,
        settings.operationInterval());
  }
}
