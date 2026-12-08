package com.cloudxmc.cloudaircraft;

import com.cloudxmc.cloudaircraft.config.*;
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
    OriginalAircraftRegistry registry = new OriginalAircraftRegistry();
    AircraftProperties fixed = registry.properties("biplane", Map.of("gyro", 1));
    AircraftProperties airship = registry.properties("airship", Map.of("gyro", 1));
    FlightPhysics physics = new FlightPhysics();
    var ground = new FlightEnvironment(true,true,false,false,false,0,0,1,1,0,0,0,1,3,3);
    var air = new FlightEnvironment(true,false,false,false,false,0,0,1,1,0,0,0,1,3,3);
    var pedal = new ControlInput(true,false,false,false,false,false,false,0,0,1);
    var throttle = new ControlInput(false,false,false,false,true,false,false,0,0,1);
    FlightState f = FlightState.stopped(0);
    for (int n=0;n<40;n++) f=physics.step(fixed,f,pedal,ground);
    check(f.throttle()==0 && f.speed()>0,"original W pushes on ground without increasing throttle");
    f=FlightState.stopped(0);
    for(int n=0;n<10;n++) f=physics.step(fixed,f,throttle,ground);
    check(f.throttle()==1 && f.enginePower()>0 && f.enginePower()<1,"space raises target by original 0.1 while engine spins up gradually");
    var brake=new ControlInput(false,false,false,false,false,true,false,0,0,1);
    f=physics.step(fixed,f,brake,ground);
    check(Math.abs(f.throttle()-.9)<1E-6,"Shift reduces target instead of inventing direct descent");
    var forward=new ControlInput(true,false,false,false,false,false,false,120,70,1);
    var backward=new ControlInput(false,true,false,false,false,false,false,120,70,1);
    FlightState seed=new FlightState(.6,0,0,0,1);
    var pitchDown=seed;var pitchUp=seed;
    for(int n=0;n<20;n++){pitchDown=physics.step(fixed,pitchDown,forward,air);pitchUp=physics.step(fixed,pitchUp,backward,air);}
    check(pitchDown.pitch()>10 && pitchUp.pitch()<-10,"original W pitches down and S pitches up in flight");
    var viewA=new ControlInput(false,false,false,false,false,false,false,0,-75,1);
    var viewB=new ControlInput(false,false,false,false,false,false,false,120,75,1);
    check(physics.step(fixed,seed,viewA,air).equals(physics.step(fixed,seed,viewB,air)),"default fixed-wing keyboard mode ignores camera steering");
    f=physics.step(airship,FlightState.stopped(0),ControlInput.NONE,ground);
    check(f.throttle()==1 && Math.abs(f.enginePower()-.02)<1E-6,"airship starts automatically with original 50-tick engine reaction");
    var noFuel=new FlightEnvironment(true,true,false,false,false,0,0,0,1,0,0,0,1,3,3);
    check(physics.step(fixed,FlightState.stopped(0),throttle,noFuel).throttle()==0,"empty boiler cannot start fixed-wing engine");
    var u=registry.properties("biplane",Map.of("economy",1,"engine",1));
    check(Math.abs(u.get("engineSpeed")-.0275*1.1)<1E-7 && Math.abs(u.get("fuel")-1.25*.55)<1E-7,"original upgrade penalties multiply before positive additions");
    var boilerUpgrade=registry.properties("biplane",Map.of("tank",1));
    check(Math.abs(boilerUpgrade.get("engineSpeed")-.0275*1.2)<1E-7 && Math.abs(boilerUpgrade.get("fuel")-1.25*1.5)<1E-7,"steel boiler changes engine speed and fuel consumption rather than capacity");
    var two=registry.properties("biplane",Map.of("economy",2,"engine",1));
    check(Math.abs(two.get("engineSpeed")-.0275*.94)<1E-7,"multiple negative upgrades use original per-item multiplication");
    PlaneData legacyRecord=plane(UUID.randomUUID(),20);
    String legacy=new Gson().toJson(legacyRecord).replace(",\"slots\":{}", "").replace(",\"boilerFuel\":[]", "");
    PlaneData migrated=new Gson().fromJson(legacy,PlaneData.class);
    check(migrated.slots().isEmpty() && migrated.boilerFuel().isEmpty() && migrated.fuel()==20,"old records load without new boiler fields");
    check(BoilerState.read(migrated,3).equals(List.of(20,0,0)),"legacy fuel migrates into one boiler without tripling fuel");
    var saved=migrated.withBoilers(List.of(0,1000,0));
    check(BoilerState.read(new Gson().fromJson(new Gson().toJson(saved),PlaneData.class),3).equals(List.of(0,1000,0)),"each boiler survives disk round trip independently");
    check(Math.abs(BoilerState.utilization(List.of(0,1000,0))-1.0/3)<1E-8,"three-boiler engine utilization counts active boilers");
    check(BoilerState.utilization(List.of(900))==.75 && BoilerState.utilization(List.of(901))==1,"original low-fuel boundary is 900 ticks");
    check(BoilerState.consume(List.of(100,20,0),1.25f,.2f).equals(List.of(98,18,0)),"fractional fuel trial consumes same ticks from all boilers");
    check(BoilerState.consume(List.of(100),.25f,.4f).equals(List.of(100)),"fractional fuel trial may consume zero ticks");
    check(registry.properties("warship",Map.of()).boilers()==3 && registry.properties("gyrodyne",Map.of()).boilers()==0,"original boiler counts are loaded from aircraft inventory JSON");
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
    for (double height : new double[] {4095.8, 4102, -4102, 20000000}) {
      PlaneData high = plane(id, 0).at("ACTIVE", "world", 0, height, 0, 0);
      check(new Gson().fromJson(new Gson().toJson(high), PlaneData.class).y() == height,
          "finite height survives storage without invented 4096 ceiling: " + height);
    }
    for (String type : List.of("biplane", "bamboo_hopper", "airship", "cargo_airship", "warship", "quadrocopter")) {
      var properties = registry.properties(type, Map.of());
      var shallow = new FlightEnvironment(true, false, true, false, false, .2, 0, 1, 1, 0, 0, 0, 0, 0, 0);
      var wet = physics.step(properties, FlightState.stopped(0).target(1), ControlInput.NONE, shallow);
      float expected = (type.equals("bamboo_hopper") ? 1 : .1f)
          * properties.get("acceleration") / properties.engineSteps();
      check(Math.abs(wet.enginePower() - expected) < 1e-7,
          "independent upstream isInWater condition for " + type);
    }
    Path returnsFolder = Files.createTempDirectory("cloudaircraft-returns-");
    var returns = new com.cloudxmc.cloudaircraft.storage.ItemReturnStore(returnsFolder, logger, "return:");
    check(returns.load().join().isEmpty(), "return ledger starts empty");
    var refund = new com.cloudxmc.cloudaircraft.storage.ItemReturnStore.Entry(UUID.randomUUID(), id, "encoded-snapshot");
    returns.save(refund).join();
    check(returns.load().join().equals(List.of(refund)), "offline return survives ledger reload");
    returns.delete(refund.id()).join();
    check(returns.load().join().isEmpty(), "completed return is removed from ledger");
    returns.close();
    Files.delete(returnsFolder);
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
