package com.cloudxmc.cloudaircraft.command;

import com.cloudxmc.cloudaircraft.config.Settings;
import com.cloudxmc.cloudaircraft.manager.AircraftManager;
import com.cloudxmc.cloudaircraft.scheduler.TaskScheduler;
import com.cloudxmc.cloudaircraft.storage.PlaneData;
import com.cloudxmc.cloudaircraft.text.TextService;
import com.cloudxmc.cloudaircraft.util.Access;
import java.time.Instant;
import java.util.*;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import net.kyori.adventure.text.Component;

/** 独立档案查询和管理员删除指令，不直接访问活机体。 */
public final class AircraftArchiveCommands {
  private final AircraftManager planes;
  private final TaskScheduler scheduler;
  private final Settings settings;
  private final TextService text;
  private final Access access;

  public AircraftArchiveCommands(AircraftManager planes, TaskScheduler scheduler, Settings settings, TextService text) {
    this.planes = planes; this.scheduler = scheduler; this.settings = settings; this.text = text;
    this.access = new Access(text);
  }

  public boolean execute(CommandSender sender, String sub, String[] args) {
    if (!Set.of("records", "info", "delete").contains(sub)) return false;
    if (!planes.ready()) { text.send(sender, "not-ready"); return true; }
    if (sub.equals("records")) {
      boolean admin = sender.hasPermission("cloudaircraft.admin");
      List<PlaneData> records = planes.records().stream()
          .filter(d -> admin || sender instanceof Player p && d.owner().equals(p.getUniqueId()))
          .sorted(Comparator.comparingLong(PlaneData::createdAt).reversed().thenComparing(d -> d.id().toString())).toList();
      int page;
      try { page = args.length == 1 ? 1 : Integer.parseInt(args[1]); }
      catch (NumberFormatException error) { text.send(sender, "archive-usage"); return true; }
      int pages = Math.max(1, (records.size() + 9) / 10);
      if (args.length > 2 || page < 1 || page > pages) { text.send(sender, "archive-usage"); return true; }
      List<Component> lines = new ArrayList<>();
      lines.add(text.parse(settings.message("archive-header"), Map.of("page", ""+page,"pages",""+pages,"count",""+records.size())));
      records.stream().skip((page-1)*10L).limit(10).forEach(d -> lines.add(text.parse(settings.message("archive-row"), values(d))));
      text.sendBatch(sender, "archive-list", lines);
      return true;
    }
    if (args.length != 2) { text.send(sender, "archive-usage"); return true; }
    UUID id;
    try { id = UUID.fromString(args[1]); }
    catch (IllegalArgumentException error) { text.send(sender, "archive-usage"); return true; }
    if (sub.equals("delete")) {
      if (!access.permission(sender, "cloudaircraft.admin")) return true;
      planes.delete(id, 0).whenComplete((result, error) -> {
        String message = error == null ? switch(result) {
          case DELETED -> "archive-deleted";
          case MISSING -> "archive-missing";
          case ALREADY_DELETED -> "archive-already-deleted";
          case BUSY -> "busy";
          default -> "storage-error";
        } : "storage-error";
        Runnable notify = () -> text.send(sender, message, Map.of("id", id.toString()));
        if (sender instanceof Player p) scheduler.entity(p, notify); else scheduler.global(notify);
      });
      return true;
    }
    PlaneData d = planes.view(id);
    if (d == null) { text.send(sender, "archive-missing"); return true; }
    if (!sender.hasPermission("cloudaircraft.admin")
        && (!(sender instanceof Player p) || !d.owner().equals(p.getUniqueId()))) {
      text.send(sender, "not-owner"); return true;
    }
    text.send(sender, "archive-info", values(d));
    return true;
  }

  private Map<String,String> values(PlaneData d) {
    Map<String,String> result = new HashMap<>();
    result.put("id",d.id().toString()); result.put("owner",d.owner().toString());
    result.put("type",d.type()); result.put("status",settings.message("archive-status-"+d.status().toLowerCase(Locale.ROOT)));
    result.put("world",d.world()); result.put("x",String.format(Locale.ROOT,"%.2f",d.x()));
    result.put("y",String.format(Locale.ROOT,"%.2f",d.y())); result.put("z",String.format(Locale.ROOT,"%.2f",d.z()));
    result.put("created",Instant.ofEpochMilli(d.createdAt()).toString());
    result.put("used",Instant.ofEpochMilli(d.lastUsedAt()).toString());
    result.put("deleted",d.deletedAt()==0?settings.message("archive-none"):Instant.ofEpochMilli(d.deletedAt()).toString());
    result.put("reason",d.deletionReason().isEmpty()?settings.message("archive-none"):settings.message("archive-reason-"+d.deletionReason()));
    return result;
  }
}
