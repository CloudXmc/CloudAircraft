package com.cloudxmc.cloudaircraft.storage;

import com.google.gson.Gson;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.logging.Logger;

/** 失败存入的独立返还日志；只处理不可变编码，不访问 Bukkit 活对象。 */
public final class ItemReturnStore implements AutoCloseable {
  public record Entry(UUID id, UUID player, String item) {
    public Entry {
      Objects.requireNonNull(id);
      Objects.requireNonNull(player);
      if (item == null || item.isEmpty() || item.length() > 1048576)
        throw new IllegalArgumentException("return item");
    }
  }

  private final Path folder;
  private final Logger logger;
  private final String errorMessage;
  private final Gson gson = new Gson();
  private final ThreadPoolExecutor io = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS,
      new ArrayBlockingQueue<>(8192), r -> new Thread(r, "CloudAircraft-ItemReturns"),
      new ThreadPoolExecutor.AbortPolicy());

  public ItemReturnStore(Path folder, Logger logger, String errorMessage) {
    this.folder = folder;
    this.logger = logger;
    this.errorMessage = errorMessage;
  }

  public CompletableFuture<List<Entry>> load() {
    return submit(() -> {
      Files.createDirectories(folder);
      List<Entry> result = new ArrayList<>();
      try (var files = Files.list(folder)) {
        var paths = files.filter(p -> p.toString().endsWith(".json")).limit(4097).toList();
        if (paths.size() > 4096) throw new java.io.IOException("return limit");
        for (Path path : paths) {
          if (Files.size(path) > 2097152) throw new java.io.IOException("return size");
          Entry entry = gson.fromJson(Files.readString(path), Entry.class);
          if (entry == null || !path.getFileName().toString().equals(entry.id() + ".json"))
            throw new java.io.IOException("return identity");
          result.add(entry);
        }
      }
      return List.copyOf(result);
    });
  }

  public CompletableFuture<Void> save(Entry entry) {
    return submit(() -> {
      Files.createDirectories(folder);
      Path temp = folder.resolve(entry.id() + ".tmp"), target = folder.resolve(entry.id() + ".json");
      byte[] bytes = gson.toJson(entry).getBytes(StandardCharsets.UTF_8);
      try (var channel = FileChannel.open(temp, StandardOpenOption.CREATE,
          StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE)) {
        var buffer = ByteBuffer.wrap(bytes);
        while (buffer.hasRemaining()) channel.write(buffer);
        channel.force(true);
      }
      try {
        Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
      } catch (AtomicMoveNotSupportedException e) {
        Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
      }
      return null;
    });
  }

  public CompletableFuture<Void> delete(UUID id) {
    return submit(() -> { Files.deleteIfExists(folder.resolve(id + ".json")); return null; });
  }

  private <T> CompletableFuture<T> submit(Callable<T> task) {
    var result = new CompletableFuture<T>();
    try {
      io.execute(() -> {
        try { result.complete(task.call()); }
        catch (Exception e) {
          logger.warning(errorMessage + e.getClass().getSimpleName());
          result.completeExceptionally(e);
        }
      });
    } catch (RejectedExecutionException e) { result.completeExceptionally(e); }
    return result;
  }

  public void close() { io.shutdown(); }
}
