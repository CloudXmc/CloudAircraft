package com.cloudxmc.cloudaircraft.manager;

import com.cloudxmc.cloudaircraft.config.*;
import com.cloudxmc.cloudaircraft.flight.*;
import com.cloudxmc.cloudaircraft.integration.*;
import com.cloudxmc.cloudaircraft.text.*;
import com.cloudxmc.cloudaircraft.util.*;
import java.util.*;
import java.util.function.Consumer;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** 维修、燃料与升级均先在玩家所属线程扣除输入，再异步提交；写盘失败才返还输入。 */
public final class MaintenanceService {
  private final Settings config;
  private final AircraftManager planes;
  private final CraftEngineBridge items;
  private final TextService text;
  public static final Map<String, String> UPGRADE_KEYS =
      Map.ofEntries(
          Map.entry("enhanced_propeller", "propeller"),
          Map.entry("eco_engine", "economy"),
          Map.entry("nether_engine", "engine"),
          Map.entry("steel_boiler", "tank"),
          Map.entry("industrial_gears", "gears"),
          Map.entry("sturdy_pipes", "pipes"),
          Map.entry("gyroscope", "gyro"),
          Map.entry("gyroscope_hud", "hud"),
          Map.entry("gyroscope_dials", "dials"),
          Map.entry("hull_reinforcement", "armor"),
          Map.entry("improved_landing_gear", "landing"),
          Map.entry("heavy_crossbow", "heavy_crossbow"),
          Map.entry("rotary_cannon", "rotary_cannon"),
          Map.entry("bomb_bay", "bomb_bay"));

  public MaintenanceService(Settings c, AircraftManager p, CraftEngineBridge i, TextService t) {
    config = c;
    planes = p;
    items = i;
    text = t;
  }

  private PlaneSession stopped(Player p, UUID id) {
    PlaneSession s = planes.local(p, id, true);
    if (s != null && !planes.ground(s)) {
      text.send(p, "land-first");
      return null;
    }
    return s;
  }

  public void fuel(Player p, UUID id, int slot) {
    addFuel(
        p,
        id,
        p.getInventory().getItem(slot),
        remaining -> p.getInventory().setItem(slot, remaining));
  }

  /** 取消原生点击后，仅由本事务消费光标中的一份燃料，不允许原生再次搬运。 */
  public void fuelFromCursor(Player p, UUID id) {
    addFuel(p, id, p.getItemOnCursor(), p::setItemOnCursor);
  }

  private void addFuel(Player p, UUID id, ItemStack item, Consumer<ItemStack> replace) {
    PlaneSession s = stopped(p, id);
    if (s == null) return;
    if (item == null || item.getType().isAir() || item.getAmount() <= 0) return;
    int value = config.fuelValue(item.getType().name());
    if (value <= 0 || items.id(item) != null) {
      text.send(p, "invalid-fuel");
      return;
    }
    if (s.data.fuel() >= s.fuelLimit()) {
      text.send(p, "fuel-full");
      return;
    }
    ItemStack cost = item.clone();
    cost.setAmount(1);
    ItemStack remaining = item.clone();
    remaining.setAmount(item.getAmount() - 1);
    replace.accept(remaining.getAmount() == 0 ? null : remaining);
    var next =
        s.data.values(
            Math.min(s.fuelLimit(), s.data.fuel() + value),
            s.data.health(),
            s.data.locked(),
            s.data.trusted(),
            s.data.upgrades(),
            s.data.cargo(),
            s.data.dye());
    Map<String, String> values =
        Map.of(
            "fuel", String.format(Locale.ROOT, "%.0f", next.fuel()),
            "capacity", String.format(Locale.ROOT, "%.0f", s.fuelLimit()));
    planes.transact(p, s, next, () -> text.send(p, "refueled", values), () -> planes.give(p, cost));
  }

  public void upgrade(Player p, UUID id, String itemId) {
    PlaneSession s = stopped(p, id);
    if (s == null) return;
    String key = UPGRADE_KEYS.get(itemId);
    if (key == null) return;
    boolean weapon = List.of("heavy_crossbow", "rotary_cannon", "bomb_bay").contains(key);
    int occupied =
        s.data.upgrades().entrySet().stream()
            .filter(
                e ->
                    List.of("heavy_crossbow", "rotary_cannon", "bomb_bay").contains(e.getKey())
                        == weapon)
            .mapToInt(Map.Entry::getValue)
            .sum();
    if (occupied >= (weapon ? s.type.weapons() : s.type.upgradeSlots())) {
      text.send(p, weapon ? "weapon-slots-full" : "upgrade-slots-full");
      return;
    }
    int max = key.equals("hud") || key.equals("dials") || key.equals("gyro") ? 1 : 3;
    if (s.level(key) >= max) {
      text.send(p, "upgrade-max");
      return;
    }
    if (List.of("heavy_crossbow", "rotary_cannon", "bomb_bay").contains(key)
        && s.type.weapons() == 0) {
      text.send(p, "weapon-unsupported");
      return;
    }
    int slot = find(p, "cloudaircraft:" + itemId);
    if (slot < 0) {
      text.send(p, "missing-component", Map.of("name", config.menu("upgrade-names." + itemId)));
      return;
    }
    ItemStack cost = p.getInventory().getItem(slot).clone();
    cost.setAmount(1);
    p.getInventory().getItem(slot).setAmount(p.getInventory().getItem(slot).getAmount() - 1);
    Map<String, Integer> upgrades = new HashMap<>(s.data.upgrades());
    upgrades.put(key, s.level(key) + 1);
    var next =
        s.data.values(
            s.data.fuel(),
            s.data.health(),
            s.data.locked(),
            s.data.trusted(),
            upgrades,
            s.data.cargo(),
            s.data.dye());
    planes.transact(p, s, next, () -> text.send(p, "upgraded"), () -> planes.give(p, cost));
  }

  public void repair(Player p, UUID id) {
    PlaneSession s = stopped(p, id);
    if (s == null) return;
    double missing = s.type.health() - s.data.health();
    if (missing <= 0) {
      text.send(p, "health-full");
      return;
    }
    int slot = -1;
    for (int i = 0; i < 36; i++) {
      ItemStack a = p.getInventory().getItem(i);
      if (a != null && a.getType() == Material.IRON_INGOT && items.id(a) == null) {
        slot = i;
        break;
      }
    }
    if (slot < 0) {
      text.send(p, "repair-cost");
      return;
    }
    ItemStack original = p.getInventory().getItem(slot);
    int count = Math.min(original.getAmount(), (int) Math.ceil(missing / 8));
    ItemStack cost = original.clone();
    cost.setAmount(count);
    original.setAmount(original.getAmount() - count);
    var next =
        s.data.values(
            s.data.fuel(),
            Math.min(s.type.health(), s.data.health() + count * 8),
            s.data.locked(),
            s.data.trusted(),
            s.data.upgrades(),
            s.data.cargo(),
            s.data.dye());
    planes.transact(p, s, next, () -> text.send(p, "repaired"), () -> planes.give(p, cost));
  }

  public void lock(Player p, UUID id) {
    PlaneSession s = planes.local(p, id, true);
    if (s == null) return;
    var next =
        s.data.values(
            s.data.fuel(),
            s.data.health(),
            !s.data.locked(),
            s.data.trusted(),
            s.data.upgrades(),
            s.data.cargo(),
            s.data.dye());
    planes.transact(
        p, s, next, () -> text.send(p, next.locked() ? "lock-on" : "lock-off"), () -> {});
  }

  public void trust(Player p, UUID id, UUID other, boolean add) {
    PlaneSession s = planes.local(p, id, true);
    if (s == null) return;
    Set<UUID> trusted = new HashSet<>(s.data.trusted());
    if (add) {
      if (trusted.size() >= 32) {
        text.send(p, "trust-full");
        return;
      }
      trusted.add(other);
    } else trusted.remove(other);
    var next =
        s.data.values(
            s.data.fuel(),
            s.data.health(),
            s.data.locked(),
            trusted,
            s.data.upgrades(),
            s.data.cargo(),
            s.data.dye());
    planes.transact(p, s, next, () -> text.send(p, "trust-changed"), () -> {});
  }

  public void dye(Player p, UUID id, int slot) {
    PlaneSession s = stopped(p, id);
    if (s == null) return;
    ItemStack a = p.getInventory().getItem(slot);
    if (a == null || !a.getType().name().endsWith("_DYE")) {
      text.send(p, "invalid-dye");
      return;
    }
    String dye = a.getType().name().replace("_DYE", "");
    DyeColor color = DyeColor.valueOf(dye);
    ItemStack cost = a.clone();
    cost.setAmount(1);
    a.setAmount(a.getAmount() - 1);
    var next =
        s.data.values(
            s.data.fuel(),
            s.data.health(),
            s.data.locked(),
            s.data.trusted(),
            s.data.upgrades(),
            s.data.cargo(),
            dye.toLowerCase(Locale.ROOT));
    planes.transact(
        p,
        s,
        next,
        () -> {
          text.send(p, "dyed");
        },
        () -> planes.give(p, cost));
  }

  private int find(Player p, String id) {
    for (int i = 0; i < 36; i++) if (id.equals(items.id(p.getInventory().getItem(i)))) return i;
    return -1;
  }

  public void uninstall(Player p, UUID id, String itemId) {
    PlaneSession s = stopped(p, id);
    if (s == null) return;
    String key = UPGRADE_KEYS.get(itemId);
    if (key == null || s.level(key) <= 0) {
      text.send(p, "upgrade-absent");
      return;
    }
    ItemStack refund;
    try {
      refund = items.item(itemId);
    } catch (IllegalStateException e) {
      text.send(p, "item-missing");
      return;
    }
    Map<String, Integer> upgrades = new HashMap<>(s.data.upgrades());
    if (s.level(key) == 1) upgrades.remove(key);
    else upgrades.put(key, s.level(key) - 1);
    double maxFuel = s.type.fuel() * (1 + upgrades.getOrDefault("tank", 0) * 0.3);
    var next =
        s.data.values(
            Math.min(s.data.fuel(), maxFuel),
            s.data.health(),
            s.data.locked(),
            s.data.trusted(),
            upgrades,
            s.data.cargo(),
            s.data.dye());
    planes.transactWithOutput(
        p,
        s,
        next,
        () -> {
          planes.give(p, refund);
          text.send(p, "removed-upgrade");
        });
  }

  public void boost(Player p, UUID id) {
    PlaneSession s = planes.local(p, id, false);
    if (s == null) return;
    if (!s.type.booster()) {
      text.send(p, "booster-unsupported");
      return;
    }
    if (!p.getUniqueId().equals(s.pilot)) {
      text.send(p, "pilot-only");
      return;
    }
    if (!s.engine || s.ticks < s.boostUntil) return;
    ItemStack reserve = ItemCodec.decode(s.data.slots().get("booster:0"));
    if (reserve != null
        && reserve.getType() == Material.FIREWORK_ROCKET
        && reserve.getAmount() > 0) {
      reserve.setAmount(reserve.getAmount() - 1);
      Map<String, String> slots = new HashMap<>(s.data.slots());
      slots.put("booster:0", reserve.getAmount() == 0 ? "" : ItemCodec.encode(reserve));
      planes.boostReserve(p, s, s.data.withSlots(slots));
      return;
    }

    int slot = -1;
    for (int i = 0; i < 36; i++) {
      ItemStack item = p.getInventory().getItem(i);
      if (item != null && item.getType() == Material.FIREWORK_ROCKET && items.id(item) == null) {
        slot = i;
        break;
      }
    }
    if (slot < 0) {
      text.send(p, "booster-empty");
      return;
    }
    ItemStack cost = p.getInventory().getItem(slot);
    cost.setAmount(cost.getAmount() - 1);
    s.boostUntil = s.ticks + 100;
    text.send(p, "boosted");
  }

  public void banner(Player p, UUID id) {
    banner(p, id, p.getInventory().getHeldItemSlot());
  }

  public void banner(Player p, UUID id, int slot) {
    PlaneSession s = stopped(p, id);
    if (s == null) return;
    if (s.type.bannerSlots() == 0) {
      text.send(p, "banner-unsupported");
      return;
    }
    ItemStack held = p.getInventory().getItem(slot);
    if (held == null || !held.getType().name().endsWith("_BANNER")) {
      text.send(p, "invalid-banner");
      return;
    }
    ItemStack cost = held.clone();
    cost.setAmount(1);
    ItemStack old = ItemCodec.decode(s.data.banner());
    String encoded = ItemCodec.encode(cost);
    held.setAmount(held.getAmount() - 1);
    planes.transact(
        p,
        s,
        s.data.withBanner(encoded),
        () -> {
          if (old != null) planes.give(p, old);
          text.send(p, "banner-set");
        },
        () -> planes.give(p, cost));
  }

  /** 原模组对应槽位安装；仍复用已有串行扣除、持久化和失败返还流程。 */
  public void installFromSlot(Player p, UUID id, int slot, boolean weapon) {
    String item = items.id(p.getInventory().getItem(slot));
    if (item == null || !item.startsWith("cloudaircraft:")) return;
    item = item.substring(14);
    if (!UPGRADE_KEYS.containsKey(item)) return;
    if (Set.of("heavy_crossbow", "rotary_cannon", "bomb_bay").contains(item) != weapon) return;
    upgrade(p, id, item);
  }
}
