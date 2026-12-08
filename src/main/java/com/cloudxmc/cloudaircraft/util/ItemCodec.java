package com.cloudxmc.cloudaircraft.util;

import java.io.*;
import java.util.Base64;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.io.BukkitObjectInputStream;
import org.bukkit.util.io.BukkitObjectOutputStream;

/** 仅在背包所属玩家上下文编解码本地物品快照。 */
public final class ItemCodec {
  public static String encode(ItemStack item) {
    if (item == null || item.getType().isAir()) return "";
    try (var bytes = new ByteArrayOutputStream();
        var out = new BukkitObjectOutputStream(bytes)) {
      out.writeObject(item);
      out.flush();
      return Base64.getEncoder().encodeToString(bytes.toByteArray());
    } catch (IOException e) {
      throw new IllegalArgumentException(e);
    }
  }

  public static ItemStack decode(String value) {
    if (value == null || value.isBlank()) return null;
    if (value.length() > 1048576) throw new IllegalArgumentException("item size");
    try (var in =
        new BukkitObjectInputStream(new ByteArrayInputStream(Base64.getDecoder().decode(value)))) {
      in.setObjectInputFilter(
          java.io.ObjectInputFilter.Config.createFilter(
              "maxdepth=64;maxrefs=100000;maxbytes=1048576;java.base/*;org.bukkit.**;com.google.common.**;!*"));
      return (ItemStack) in.readObject();
    } catch (IOException | ClassNotFoundException e) {
      throw new IllegalArgumentException(e);
    }
  }
}
