package com.cloudxmc.cloudaircraft;

import com.cloudxmc.cloudaircraft.config.AircraftType;
import com.cloudxmc.cloudaircraft.flight.*;
import com.cloudxmc.cloudaircraft.storage.*;
import com.google.gson.Gson;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.logging.Logger;

/** 独立 JVM 检查；阻塞等待仅在测试进程，绝不用于 Region 回调。 */
public final class RegressionChecks {
  private static int passed;

  private static void check(boolean condition, String label) {
    if (!condition) throw new AssertionError(label);
    System.out.println("PASS " + label);
    passed++;
  }

  private static PlaneData plane(UUID id, double fuel) {
    return new PlaneData(
        id,
        UUID.fromString("00000000-0000-0000-0000-000000000001"),
        "biplane",
        "ACTIVE",
        "test",
        0,
        64,
        0,
        0,
        fuel,
        100,
        true,
        Set.of(),
        Map.of(),
        List.of(),
        "white",
        "");
  }

  public static void main(String[] args) throws Exception {
    AircraftType fixed =
        new AircraftType(
            "biplane", "双翼机", "test", false, 1, 16, .8, .012, 2.3, .32, 1600, .13, 100, 3.6, 1, 4,
            1, true, List.of());
    AircraftType hover =
        new AircraftType(
            "airship", "飞船", "test", true, 2, 16, .38, .006, 1.8, .22, 2200, .15, 160, 2, 1, 3, 1,
            true, List.of());
    FlightPhysics physics = new FlightPhysics();
    FlightState f = FlightState.stopped(0);
    ControlInput climb = new ControlInput(true, false, false, false, true, false, false, 0, -20, 1);
    for (int tick = 0; tick < 200; tick++)
      f = physics.step(fixed, f, climb, true, tick < 20, 0, 0, 0);
    check(f.speed() > .6 && f.vertical() > 0.1, "fixed-wing takeoff gains speed and altitude");
    FlightState downView = FlightState.stopped(0);
    ControlInput runwayView = new ControlInput(true,false,false,false,true,false,false,0,75,1);
    for (int tick=0;tick<200;tick++) downView=physics.step(fixed,downView,runwayView,true,true,0,0,0);
    check(downView.vertical()>.2,"space takeoff is not cancelled by looking down at the runway");
    String legacy = new Gson().toJson(plane(UUID.randomUUID(),20)).replace(",\"slots\":{}", "");
    PlaneData migrated = new Gson().fromJson(legacy,PlaneData.class);
    check(migrated.slots().isEmpty() && migrated.fuel()==20,"legacy aircraft records load with empty native slots");
    for (int tick = 0; tick < 1000; tick++)
      f = physics.step(fixed, f, ControlInput.NONE, false, false, 0, 0, 0);
    check(f.speed() < .001 && f.vertical() < 0, "engine failure removes thrust and descends");
    f = FlightState.stopped(0);
    for (int tick = 0; tick < 200; tick++)
      f = physics.step(hover, f, ControlInput.NONE, true, false, 0, 0, 1);
    check(
        Math.abs(f.vertical()) < .001 && f.speed() < .001,
        "hover craft holds stationary without input");
    var raw = physics.step(fixed, FlightState.stopped(0), climb, true, false, 0, 0, 0);
    var stabilized = physics.step(fixed, FlightState.stopped(0), climb, true, false, 0, 0, 1);
    check(Math.abs(stabilized.pitch()) < Math.abs(raw.pitch()), "gyroscope limits pitch response");
    Path folder = Files.createTempDirectory("cloudaircraft-regression-");
    UUID id = UUID.randomUUID();
    Logger logger = Logger.getLogger("CloudAircraft-Test");
    PlaneStore store = new PlaneStore(folder, logger, "corrupt:", "write:");
    store.load().join();
    List<CompletableFuture<Void>> writes = new ArrayList<>();
    for (int n = 0; n < 500; n++) writes.add(store.save(plane(id, n)));
    CompletableFuture.allOf(writes.toArray(CompletableFuture[]::new)).join();
    PlaneData disk =
        new Gson().fromJson(Files.readString(folder.resolve(id + ".json")), PlaneData.class);
    check(
        disk.fuel() == 499 && store.get(id).equals(disk),
        "queued writes preserve order and atomic disk/cache agreement");
    Path blocked = folder.resolve(UUID.randomUUID() + ".json");
    Files.createDirectory(blocked);
    UUID bad = UUID.fromString(blocked.getFileName().toString().replace(".json", ""));
    boolean rejected = false;
    try {
      store.save(plane(bad, 10)).join();
    } catch (CompletionException expected) {
      rejected = true;
    }
    check(
        rejected && store.get(bad) == null, "failed persistence never publishes uncommitted state");
    store.close();
    check(
        store.save(plane(id, 1)).isCompletedExceptionally(),
        "closed storage rejects late callbacks");
    Path corrupt = Files.createTempDirectory("cloudaircraft-corrupt-");
    Files.writeString(corrupt.resolve(id + ".json"), "{\"id\":\"" + id + "\"}");
    PlaneStore broken = new PlaneStore(corrupt, logger, "corrupt:", "write:");
    rejected = false;
    try {
      broken.load().join();
    } catch (CompletionException expected) {
      rejected = true;
    }
    broken.close();
    check(
        rejected && Files.readString(corrupt.resolve(id + ".json")).contains("id"),
        "corrupt data fails closed and remains available for recovery");
    boolean invalid = false;
    try {
      plane(id, Double.NaN);
    } catch (IllegalArgumentException expected) {
      invalid = true;
    }
    check(invalid, "non-finite aircraft state rejected");
    // 清理已知测试路径，不接触工作区或真实服目录。
    try (var files = Files.walk(folder)) {
      for (Path file : files.sorted(Comparator.reverseOrder()).toList()) Files.delete(file);
    }
    try (var files = Files.walk(corrupt)) {
      for (Path file : files.sorted(Comparator.reverseOrder()).toList()) Files.delete(file);
    }
    System.out.println("Regression checks: " + passed + " passed");
  }
}
