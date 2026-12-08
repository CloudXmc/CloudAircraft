package com.cloudxmc.cloudaircraft.text;

import com.cloudxmc.cloudaircraft.config.Settings;
import java.util.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import com.cloudxmc.cloudaircraft.util.PlayerRateLimits;

public final class TextService {
  private final Settings settings;
  private final MiniMessage mm = MiniMessage.miniMessage();
  private final PlayerRateLimits limits;

  public TextService(Settings s) {
    this(s, null);
  }

  public TextService(Settings s, PlayerRateLimits limits) {
    settings = s;
    this.limits = limits;
  }

  public Component parse(String text, Map<String, String> values) {
    var tags =
        values.entrySet().stream()
            .map(e -> Placeholder.unparsed(e.getKey(), e.getValue()))
            .toArray(TagResolver[]::new);
    return mm.deserialize("<!i>" + text, tags);
  }

  public Component parse(String s) {
    return parse(s, Map.of());
  }

  public void send(CommandSender p, String key) {
    send(p, key, Map.of());
  }

  public void send(CommandSender p, String key, Map<String, String> values) {
    if (limits != null && p instanceof Player player && !limits.allow(player.getUniqueId(),
        PlayerRateLimits.Channel.MESSAGE, key, settings.messageInterval(),
        settings.duplicateInterval())) return;
    p.sendMessage(parse(settings.message("prefix") + settings.message(key), values));
  }

  public void actionBar(Player player, String message) {
    if (limits == null || limits.allow(player.getUniqueId(), PlayerRateLimits.Channel.ACTION_BAR, message,
        settings.actionBarInterval(), settings.duplicateInterval()))
      player.sendActionBar(parse(message));
  }

  /** 一页档案作为一次消息限速，不逐行丢弃列表内容。 */
  public void sendBatch(CommandSender sender, String key, List<Component> lines) {
    if (limits != null && sender instanceof Player player && !limits.allow(player.getUniqueId(),
        PlayerRateLimits.Channel.MESSAGE, key, settings.messageInterval(), settings.duplicateInterval())) return;
    sender.sendMessage(Component.join(net.kyori.adventure.text.JoinConfiguration.newlines(), lines));
  }

  public Component gradient(String value, String... colors) {
    return parse(
        "<gradient:" + String.join(":", colors) + "><value></gradient>", Map.of("value", value));
  }
}
