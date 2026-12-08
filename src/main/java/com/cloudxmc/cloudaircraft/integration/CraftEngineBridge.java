package com.cloudxmc.cloudaircraft.integration;

import java.util.UUID;
import net.momirealms.craftengine.bukkit.api.CraftEngineItems;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/** 官方 API 直连；缺少资源物品时停止操作，不悄悄降级成无模型原版物品。 */
public final class CraftEngineBridge {
  private final NamespacedKey identity;

  public CraftEngineBridge(Plugin p) {
    identity = new NamespacedKey(p, "aircraft-id");
  }

  public String id(ItemStack item) {
    if (item == null || item.getType().isAir()) return null;
    var key = CraftEngineItems.getCustomItemId(item);
    return key == null ? null : key.toString();
  }

  public ItemStack item(String id) {
    var def = CraftEngineItems.byId("cloudaircraft:" + id);
    if (def == null) throw new IllegalStateException("CraftEngine: cloudaircraft:" + id);
    return def.buildBukkitItem();
  }

  public UUID identity(ItemStack item) {
    if (item == null || !item.hasItemMeta()) return null;
    String v =
        item.getItemMeta().getPersistentDataContainer().get(identity, PersistentDataType.STRING);
    try {
      return v == null ? null : UUID.fromString(v);
    } catch (IllegalArgumentException e) {
      return null;
    }
  }

  public ItemStack token(String type, UUID id) {
    ItemStack item = item(type);
    identify(item, id);
    return item;
  }

  public void identify(ItemStack item, UUID id) {
    item.editMeta(
        m ->
            m.getPersistentDataContainer().set(identity, PersistentDataType.STRING, id.toString()));
  }
}
