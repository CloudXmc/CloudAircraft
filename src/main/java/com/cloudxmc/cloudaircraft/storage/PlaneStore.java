package com.cloudxmc.cloudaircraft.storage;

import com.google.gson.Gson;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Logger;

/** 单写入器、有界队列、每架飞机独立原子文件；IO 永不运行在 tick 回调。 */
public final class PlaneStore implements AutoCloseable {
  private final Path folder;
  private final Logger log;
  private final String corruptMessage, writeMessage;
  private final Gson gson = new Gson();
  private final ConcurrentMap<UUID, PlaneData> data = new ConcurrentHashMap<>();
  private final ConcurrentMap<String, Set<UUID>> chunks = new ConcurrentHashMap<>();
  private final CompletableFuture<Void> terminated = new CompletableFuture<>();
  private final ThreadPoolExecutor io =
      new ThreadPoolExecutor(
          1,
          1,
          0,
          TimeUnit.SECONDS,
          new ArrayBlockingQueue<>(2048),
          r -> {
            Thread t = new Thread(r, "CloudAircraft-Storage");
            t.setDaemon(false);
            return t;
          },
          new ThreadPoolExecutor.AbortPolicy()) {
        @Override protected void terminated() { terminated.complete(null); }
      };
  private final AtomicBoolean closed = new AtomicBoolean();

  public PlaneStore(Path folder, Logger log, String corruptMessage, String writeMessage) {
    this.folder = folder;
    this.log = log;
    this.corruptMessage = corruptMessage;
    this.writeMessage = writeMessage;
  }

  public CompletableFuture<Void> load() {
    return submit(
        () -> {
          Files.createDirectories(folder);
          try (var files = Files.list(folder)) {
            var paths = files.filter(f -> f.toString().endsWith(".json")).limit(100001).toList();
            if (paths.size() > 100000) throw new java.io.IOException("record limit");
            for (Path p : paths) {
              try {
                if (Files.size(p) > 16777216) throw new IllegalArgumentException("size");
                PlaneData d = gson.fromJson(Files.readString(p), PlaneData.class);
                if (d == null || !p.getFileName().toString().equals(d.id() + ".json"))
                  throw new IllegalArgumentException("identity");
                publish(d);
              } catch (Exception e) {
                log.warning(corruptMessage + p.getFileName());
                throw new java.io.IOException(p.toString(), e);
              }
            }
          }
        });
  }

  public PlaneData get(UUID id) {
    return data.get(id);
  }

  private String chunkKey(PlaneData d) {
    return d.world() + ":" + ((int) Math.floor(d.x()) >> 4) + ":" + ((int) Math.floor(d.z()) >> 4);
  }

  private void publish(PlaneData d) {
    PlaneData old = data.put(d.id(), d);
    if (old != null) {
      String key = chunkKey(old);
      chunks.computeIfPresent(
          key,
          (k, set) -> {
            Set<UUID> updated = new HashSet<>(set);
            updated.remove(d.id());
            return updated.isEmpty() ? null : Set.copyOf(updated);
          });
    }
    if (d.status().equals("ACTIVE"))
      chunks.compute(
          chunkKey(d),
          (k, set) -> {
            Set<UUID> updated = set == null ? new HashSet<>() : new HashSet<>(set);
            updated.add(d.id());
            return Set.copyOf(updated);
          });
  }

  public List<PlaneData> inChunk(String world, int x, int z) {
    return chunks.getOrDefault(world + ":" + x + ":" + z, Set.of()).stream()
        .map(data::get)
        .filter(Objects::nonNull)
        .toList();
  }

  public List<PlaneData> all() {
    return List.copyOf(data.values());
  }

  public CompletableFuture<Void> save(PlaneData d) {
    return submit(
        () -> {
          if (!data.containsKey(d.id()) && data.size() >= 100000)
            throw new java.io.IOException("record limit");
          Path target = folder.resolve(d.id() + ".json"), temp = folder.resolve(d.id() + ".tmp");
          byte[] bytes = gson.toJson(d).getBytes(StandardCharsets.UTF_8);
          try (FileChannel ch =
              FileChannel.open(
                  temp,
                  StandardOpenOption.CREATE,
                  StandardOpenOption.TRUNCATE_EXISTING,
                  StandardOpenOption.WRITE)) {
            ByteBuffer b = ByteBuffer.wrap(bytes);
            while (b.hasRemaining()) ch.write(b);
            ch.force(true);
          }
          try {
            Files.move(
                temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
          } catch (AtomicMoveNotSupportedException e) {
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
          }
          publish(d);
        });
  }

  private CompletableFuture<Void> submit(IOTask r) {
    var result = new CompletableFuture<Void>();
    if (closed.get()) {
      result.completeExceptionally(new IllegalStateException("closed"));
      return result;
    }
    try {
      io.execute(
          () -> {
            try {
              r.run();
              result.complete(null);
            } catch (Exception e) {
              log.warning(writeMessage + e.getClass().getSimpleName());
              result.completeExceptionally(e);
            }
          });
    } catch (RejectedExecutionException e) {
      result.completeExceptionally(e);
    }
    return result;
  }

  public void close() {
    closed.set(true);
    io.shutdown(); /* 不在 Region/Global 线程等待文件 IO；已提交队列按顺序落盘。 */
  }

  /** 完成通知不阻塞 Region；供依赖写入结果的返还日志在最后关闭。 */
  public CompletableFuture<Void> terminated() { return terminated; }

  @FunctionalInterface
  private interface IOTask {
    void run() throws Exception;
  }
}
