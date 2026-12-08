package com.cloudxmc.cloudaircraft.text;

import com.cloudxmc.cloudaircraft.config.Settings;
import java.util.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.CommandSender;

public final class TextService {
  private final Settings settings;
  private final MiniMessage mm = MiniMessage.miniMessage();

  public TextService(Settings s) {
    settings = s;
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
    p.sendMessage(parse(settings.message("prefix") + settings.message(key), values));
  }

  public Component gradient(String value, String... colors) {
    return parse(
        "<gradient:" + String.join(":", colors) + "><value></gradient>", Map.of("value", value));
  }
}
