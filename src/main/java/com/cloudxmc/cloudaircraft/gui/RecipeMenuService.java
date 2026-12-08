package com.cloudxmc.cloudaircraft.gui;

import com.cloudxmc.cloudaircraft.config.Settings;
import com.cloudxmc.cloudaircraft.integration.CraftEngineBridge;
import com.cloudxmc.cloudaircraft.text.TextService;
import java.util.*;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** 原配方的原生工作台预览；仅展示，不在菜单内复制或合成物品。 */
public final class RecipeMenuService {
  private final Settings settings;
  private final TextService text;
  private final CraftEngineBridge items;

  public RecipeMenuService(Settings s, TextService t, CraftEngineBridge i) {
    settings = s;
    text = t;
    items = i;
  }

  public void open(Player p, String id) {
    var recipe = settings.recipe(id);
    if (recipe == null) return;
    var holder = new AircraftMenuHolder(p.getUniqueId(), null, "recipe", 0);
    var inventory =
        Bukkit.createInventory(
            holder, 54, text.parse(settings.menu("gui-prefix") + settings.menu("titles.recipe")));
    holder.inventory(inventory);
    if (recipe.getString("type", "").equals("shaped")) {
      List<String> pattern = recipe.getStringList("pattern");
      for (int row = 0; row < pattern.size(); row++)
        for (int col = 0; col < pattern.get(row).length(); col++) {
          char symbol = pattern.get(row).charAt(col);
          if (symbol == ' ') continue;
          List<String> choices = recipe.getStringList("ingredients." + symbol);
          if (!choices.isEmpty()) ingredient(holder, 12 + row * 9 + col, choices.getFirst());
        }
    } else {
      List<String> ingredients = recipe.getStringList("ingredients");
      for (int i = 0; i < Math.min(9, ingredients.size()); i++)
        ingredient(holder, 12 + i / 3 * 9 + i % 3, ingredients.get(i));
    }
    ItemStack result = items.item(id);
    result.setAmount(Math.min(64, recipe.getInt("result.count", 1)));
    inventory.setItem(25, result);
    var back = new ItemStack(Material.ARROW);
    back.editMeta(m -> m.displayName(text.parse(settings.menu("buttons.back.name"))));
    inventory.setItem(49, back);
    holder.actions.put(49, "catalog");
    p.openInventory(inventory);
  }

  private void ingredient(AircraftMenuHolder holder, int slot, String id) {
    ItemStack item;
    if (id.startsWith("cloudaircraft:")) {
      item = items.item(id.substring(14));
      holder.actions.put(slot, "recipe:" + id.substring(14));
    } else if (id.startsWith("#")) {
      Tag<Material> tag =
          Bukkit.getTag(
              Tag.REGISTRY_ITEMS, NamespacedKey.fromString(id.substring(1)), Material.class);
      Material representative =
          tag == null
              ? Material.BARRIER
              : tag.getValues().stream()
                  .filter(Material::isItem)
                  .sorted(Comparator.comparing(Enum::name))
                  .findFirst()
                  .orElse(Material.BARRIER);
      item = new ItemStack(representative);
      item.editMeta(m -> m.lore(List.of(text.parse(settings.menu("ingredient-tag")))));
    } else {
      Material material = Material.matchMaterial(id);
      item = new ItemStack(material == null ? Material.BARRIER : material);
    }
    holder.getInventory().setItem(slot, item);
  }
}
