package aircrafttest;
import com.cloudxmc.cloudaircraft.api.AircraftAPI;
import com.cloudxmc.cloudaircraft.scheduler.TaskScheduler;
import com.cloudxmc.cloudaircraft.integration.CraftEngineBridge;
import com.cloudxmc.cloudaircraft.storage.PlaneData;
import com.cloudxmc.cloudaircraft.util.ItemCodec;
import kr.toxicity.model.api.BetterModel;
import com.google.gson.Gson;
import org.bukkit.*;
import org.bukkit.block.BlockFace;
import org.bukkit.command.*;
import org.bukkit.entity.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.plugin.java.JavaPlugin;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** 仅隔离测试服使用的驱动器，不进入发行插件。事件在玩家拥有者中注入。 */
public final class AircraftProbe extends JavaPlugin implements CommandExecutor {
 private volatile java.util.concurrent.CountDownLatch reviewGate;
 private com.cloudxmc.cloudaircraft.manager.IdleAircraftService idleProbe;
 private TaskScheduler scheduler;private AircraftAPI api;private CraftEngineBridge items;
 private final Map<UUID,UUID> selected=new ConcurrentHashMap<>();private final Gson gson=new Gson();
 public void onEnable(){scheduler=new TaskScheduler(this);api=getServer().getServicesManager().load(AircraftAPI.class);items=new CraftEngineBridge(getServer().getPluginManager().getPlugin("CloudAircraft"));getCommand("airprobe").setExecutor(this);}
 public void onDisable(){if(reviewGate!=null)reviewGate.countDown();if(idleProbe!=null)idleProbe.close();scheduler.close();selected.clear();}
 public boolean onCommand(CommandSender sender,Command cmd,String label,String[] args){if(!(sender instanceof Player p)||!p.isOp())return true;try{
  String sub=args[0];UUID id=selected.get(p.getUniqueId());
  switch(sub){
   case "audit"->{
    // 独立审查探针：反射仅获取原版本私有会话，不修改发行插件。
    var field=AircraftAPI.class.getDeclaredField("planes");field.setAccessible(true);
    var manager=(com.cloudxmc.cloudaircraft.manager.AircraftManager)field.get(api);
    var activeField=manager.getClass().getDeclaredField("active");activeField.setAccessible(true);
    @SuppressWarnings("unchecked") var active=(Map<UUID,com.cloudxmc.cloudaircraft.flight.PlaneSession>)activeField.get(manager);
    var session=active.get(id);
    switch(args[1]) {
     case "scan","timer"->{
      if(idleProbe==null){var sf=manager.getClass().getDeclaredField("settings");sf.setAccessible(true);idleProbe=new com.cloudxmc.cloudaircraft.manager.IdleAircraftService((com.cloudxmc.cloudaircraft.config.Settings)sf.get(manager),manager,scheduler,getLogger());}
      if(args[1].equals("timer"))idleProbe.start();else idleProbe.scan();p.sendMessage("AUDIT scan requested");
     }
     case "busy"->{session.busy.set(Boolean.parseBoolean(args[2]));}
     case "age"->{
      if(!scheduler.owned(session.base))throw new IllegalStateException("wrong owner");
      long when=System.currentTimeMillis()-Long.parseLong(args[2])*86_400_000L;
      PlaneData d=session.data;var aged=new PlaneData(d.id(),d.owner(),d.type(),d.status(),d.world(),d.x(),d.y(),d.z(),d.yaw(),d.fuel(),d.health(),d.locked(),d.trusted(),d.upgrades(),d.cargo(),d.dye(),d.banner(),d.slots(),d.boilerFuel(),when,when,0,"");
      session.data=aged;session.last=aged;
      var sf=manager.getClass().getDeclaredField("store");sf.setAccessible(true);var store=(com.cloudxmc.cloudaircraft.storage.PlaneStore)sf.get(manager);
      // 测试调整时钟：直接更新存储快照，以便不触发防止活动时间倒退的生产保护。
      var df=store.getClass().getDeclaredField("data");df.setAccessible(true);((Map<UUID,PlaneData>)df.get(store)).put(id,aged);store.save(aged);
     }
     case "idledelete"->{manager.delete(id,System.currentTimeMillis()-7*86_400_000L).thenAccept(r->scheduler.entity(p,()->p.sendMessage("AUDIT_DELETE "+r)));}
     case "offlineold"->{
      long when=System.currentTimeMillis()-8*86_400_000L;UUID newId=UUID.randomUUID();
      var d=new PlaneData(newId,p.getUniqueId(),"biplane",args[2],"unloaded_aircraft_test_world",10,80,10,0,0,100,true,Set.of(),Map.of(),List.of(),"white","",Map.of(),List.of(),when,when,0,"");
      var sf=manager.getClass().getDeclaredField("store");sf.setAccessible(true);((com.cloudxmc.cloudaircraft.storage.PlaneStore)sf.get(manager)).save(d).thenRun(()->scheduler.entity(p,()->p.sendMessage("AUDIT_OFFLINE "+newId)));
     }
     case "copies"->{
      List<Map<String,Object>> entities=new ArrayList<>();
      for(Entity e:p.getNearbyEntities(100,100,100))if(scheduler.owned(e)&&e instanceof Slime){
       var plane=e.getPersistentDataContainer().get(new NamespacedKey("cloudaircraft","plane"),org.bukkit.persistence.PersistentDataType.STRING);
       if(plane!=null)entities.add(Map.of("plane",plane,"uuid",e.getUniqueId(),"entityId",e.getEntityId(),"persistent",e.isPersistent()));
      }
      var registries=kr.toxicity.model.api.tracker.EntityTrackerRegistry.registries().stream().filter(r->r.trackers().stream().anyMatch(t->t.renderer().name().startsWith("ca_"))).map(r->Map.of("uuid",r.uuid(),"trackers",r.trackers().size(),"id",r.id(),"closed",r.isClosed())).toList();
      p.sendMessage("AUDIT_COPIES "+gson.toJson(Map.of("entities",entities,"registries",registries)));
     }
     case "rates"->{
      var textField=manager.getClass().getDeclaredField("text");textField.setAccessible(true);
      var texts=(com.cloudxmc.cloudaircraft.text.TextService)textField.get(manager);
      for(int n=0;n<12;n++){texts.send(p,"rate-limited");texts.actionBar(p,"<yellow>rate115");}
      p.sendMessage("AUDIT_RATES sent");
     }
     case "collision"->{
      var service=new com.cloudxmc.cloudaircraft.flight.CollisionService(scheduler);
      var w=p.getWorld();int x=p.getLocation().getBlockX()+4,z=p.getLocation().getBlockZ()+4;
      var block=w.getBlockAt(x,10,z);var before=block.getBlockData();
      block.setBlockData(Bukkit.createBlockData("minecraft:stone_slab[type=bottom]"),false);
      var at=new Location(w,x+.5,11,z+.5);var box=com.cloudxmc.cloudaircraft.flight.CollisionBox.aircraft("biplane",at.getX(),11,at.getZ());
      var slab=service.resolve(at,box,new org.bukkit.util.Vector(0,-2,0));
      block.setBlockData(Bukkit.createBlockData("minecraft:oak_fence"),false);
      at.setY(12);box=com.cloudxmc.cloudaircraft.flight.CollisionBox.aircraft("biplane",at.getX(),12,at.getZ());
      var fence=service.resolve(at,box,new org.bukkit.util.Vector(0,-2,0));block.setBlockData(before,false);
      var remote=new Location(w,5007.9,80,5000.5);var remoteBox=com.cloudxmc.cloudaircraft.flight.CollisionBox.aircraft("biplane",remote.getX(),80,remote.getZ());
      var velocity=new org.bukkit.util.Vector(.2,-.1,.1);boolean local=service.resolve(remote,remoteBox,velocity).known();
      service.queryMotion(remote,remoteBox,velocity,result->scheduler.entity(p,()->p.sendMessage("AUDIT_COLLISION "+gson.toJson(Map.of("slab",slab,"fence",fence,"remoteDirectKnown",local,"remoteQuery",result)))));
     }
     case "hold"->{
      var storeField=manager.getClass().getDeclaredField("store");storeField.setAccessible(true);
      Object store=storeField.get(manager);var ioField=store.getClass().getDeclaredField("io");ioField.setAccessible(true);
      reviewGate=new java.util.concurrent.CountDownLatch(1);var gate=reviewGate;
      ((java.util.concurrent.Executor)ioField.get(store)).execute(()->{try{gate.await(15,java.util.concurrent.TimeUnit.SECONDS);}catch(InterruptedException e){Thread.currentThread().interrupt();}});
      p.sendMessage("AUDIT storage held for at most 15 seconds");
     }
     case "release"->{if(reviewGate!=null)reviewGate.countDown();}
     case "hit"->{if(scheduler.owned(session.base))session.base.damage(9,p);}
     case "terrain"->{
      scheduler.entity(session.base,()->{
       var b=session.base;var loc=b.getLocation();List<Map<String,Object>> solids=new ArrayList<>();
       for(int x=loc.getBlockX()-4;x<=loc.getBlockX()+4;x++)for(int y=loc.getBlockY()-1;y<=loc.getBlockY()+2;y++)for(int z=loc.getBlockZ()-4;z<=loc.getBlockZ()+4;z++){
        Location q=new Location(loc.getWorld(),x,y,z);if(!scheduler.owned(q)||!q.getWorld().isChunkLoaded(x>>4,z>>4))continue;var block=q.getBlock();
        if(block.getType().isSolid())solids.add(Map.of("x",x,"y",y,"z",z,"type",block.getType().name(),"box",block.getBoundingBox().toString()));
       }
       var collision=new com.cloudxmc.cloudaircraft.flight.CollisionService(scheduler);
       String json=gson.toJson(Map.of("x",loc.getX(),"y",loc.getY(),"z",loc.getZ(),"coreGround",b.isOnGround(),"customGround",collision.solidGround(loc),"collision",collision.inspect(loc,new org.bukkit.util.Vector(session.flight.vx(),session.flight.vertical(),session.flight.vz()),session.type.radius()),"blocks",solids));
       scheduler.entity(p,()->p.sendMessage("AUDIT_TERRAIN "+json));
      });
     }
     case "visual"->{
      scheduler.entity(session.base,()->{
       var bones=session.tracker.getPipeline().stream().filter(b->b.getDisplay()!=null).map(b->{
        List<String> ancestors=new ArrayList<>();for(var a=b;a!=null;a=a.getParent())ancestors.add(a.name().name());
        return Map.of("name",b.name().name(),"ancestors",ancestors,"invisible",b.getDisplay().invisible(),"entityId",b.getDisplay().id());
       }).toList();String json=gson.toJson(bones);scheduler.entity(p,()->p.sendMessage("AUDIT_VISUAL "+json));
      });
     }
     case "frame"->{
      scheduler.entity(session.base,()->{
       var b=session.base;var loc=b.getLocation();
       var data=Map.of("busy",session.busy.get(),"tick",session.ticks,"health",session.last.health(),"water",b.isInWater(),"submerged",b.isUnderWater(),"liveY",loc.getY(),"savedY",session.last.y(),"engine",session.flight.enginePower(),"valid",b.isValid());
       String json=gson.toJson(data);getLogger().info("AUDIT_FRAME "+id+" "+json);
       scheduler.entity(p,()->p.sendMessage("AUDIT_FRAME "+json));
      });
     }
     case "fire"->{
      if(!scheduler.owned(session.base))throw new IllegalStateException("wrong owner");
      var at=session.base.getLocation();p.performCommand("aircraft fire "+id+" "+args[2]);
      var arrows=p.getNearbyEntities(30,30,30).stream().filter(e->scheduler.owned(e)&&e instanceof Arrow&&e.getPersistentDataContainer().has(new NamespacedKey("cloudaircraft","weapon")))
       .map(e->Map.of("x",e.getX()-at.getX(),"y",e.getY()-at.getY(),"z",e.getZ()-at.getZ())).toList();
      p.sendMessage("AUDIT_SHOTS "+gson.toJson(arrows));
     }
     case "retire"->{scheduler.entity(session.base,()->session.base.remove());}
     case "high"->{
      if(!scheduler.owned(session.base))throw new IllegalStateException("wrong owner");
      session.flight=session.flight.velocity(0,1,0);var loc=session.base.getLocation();loc.setY(4095.8);
      session.base.teleportAsync(loc).thenAccept(ok->getLogger().info("AUDIT high teleport "+id+" "+ok));
     }
    }
   }
   case "seed"->{String type=args[1];Set<UUID> old=new HashSet<>();api.owned(p.getUniqueId()).forEach(d->old.add(d.id()));double testX=args.length>2?Double.parseDouble(args[2]):8.5+old.size()*32;double testY=args.length>3?Double.parseDouble(args[3]):-60;double testZ=args.length>4?Double.parseDouble(args[4]):2.5;p.closeInventory();p.leaveVehicle();p.teleportAsync(new Location(p.getWorld(),testX,testY,testZ,0,0)).thenRun(()->scheduler.entity(p,()->{p.setGameMode(GameMode.CREATIVE);p.getInventory().clear();p.getInventory().setHeldItemSlot(0);ItemStack token=items.token(type,UUID.randomUUID());p.getInventory().setItem(0,token);var block=p.getWorld().getBlockAt(p.getLocation().getBlockX(),(int)testY-1,(int)testZ+6);if(args.length<=2)block.setType(Material.STONE);getServer().getPluginManager().callEvent(new PlayerInteractEvent(p,Action.RIGHT_CLICK_BLOCK,token,block,BlockFace.UP,EquipmentSlot.HAND));scheduler.globalDelayed(()->scheduler.entity(p,()->{api.owned(p.getUniqueId()).stream().filter(d->!old.contains(d.id())).findFirst().ifPresent(d->selected.put(p.getUniqueId(),d.id()));p.sendMessage("PROBE seeded "+type);}),35);}));}
   case "snow"->{
    PlaneData data=api.find(id).orElseThrow();World world=p.getWorld();
    int bx=(int)Math.floor(data.x()),by=(int)Math.floor(data.y()),bz=(int)Math.floor(data.z());
    for(int dx=-4;dx<=4;dx++)for(int dz=-4;dz<=4;dz++){
     Location loc=new Location(world,bx+dx,by,bz+dz);
     scheduler.region(loc,()->loc.getBlock().setType(Material.SNOW));
    }
    p.sendMessage("PROBE snow solid="+Material.SNOW.isSolid());
   }
   case "food"->{p.setFoodLevel(Integer.parseInt(args[1]));p.setSaturation(0);}
   case "select"->{if(args[1].length()>20)selected.put(p.getUniqueId(),UUID.fromString(args[1]));else api.owned(p.getUniqueId()).stream().filter(d->d.type().equals(args[1])&&d.status().equals("ACTIVE")).findFirst().ifPresent(d->selected.put(p.getUniqueId(),d.id()));}
   case "state"->{Map<String,Object> state=new HashMap<>();state.put("id",id);state.put("riding",api.riddenAircraft(p.getUniqueId()).isPresent());state.put("inside",p.isInsideVehicle());state.put("playerY",p.getY());state.put("playerPitch",p.getLocation().getPitch());state.put("playerZ",p.getZ());if(id!=null)state.put("plane",api.find(id).orElse(null));state.put("food",p.getFoodLevel());state.put("exhaustion",p.getExhaustion());if(id!=null)api.flight(id).ifPresent(f->state.put("flight",f));
   state.put("nativeInput",Map.of("forward",p.getCurrentInput().isForward(),"backward",p.getCurrentInput().isBackward(),"jump",p.getCurrentInput().isJump(),"shift",p.getCurrentInput().isSneak(),"sprint",p.getCurrentInput().isSprint()));
   for(Entity carrier:p.getNearbyEntities(30,30,30))if(scheduler.owned(carrier)&&carrier instanceof Slime&&Objects.equals(carrier.getPersistentDataContainer().get(new NamespacedKey("cloudaircraft","plane"),org.bukkit.persistence.PersistentDataType.STRING),Objects.toString(id))){state.put("carrierPitch",carrier.getLocation().getPitch());state.put("carrierVelocity",List.of(carrier.getVelocity().getX(),carrier.getVelocity().getY(),carrier.getVelocity().getZ()));}
   state.put("offhand",p.getInventory().getItemInOffHand().getType().name());state.put("mainhand",p.getInventory().getItemInMainHand().getType().name());state.put("models",BetterModel.modelKeys());state.put("inventory",java.util.stream.IntStream.range(0,36).filter(i->p.getInventory().getItem(i)!=null).mapToObj(i->{var item=p.getInventory().getItem(i);return Map.of("slot",i,"type",item.getType().name(),"count",item.getAmount(),"custom",Objects.toString(items.id(item),""));}).toList());p.sendMessage("PROBE_STATE "+gson.toJson(state));}
   case "modelaudit"->scheduler.async(()->{
    try {
     for(var file:java.nio.file.Files.list(java.nio.file.Path.of("plugins/BetterModel/models")).filter(f->f.toString().endsWith(".bbmodel")).toList()) {
      try {var d=kr.toxicity.model.api.data.raw.ModelData.GSON.fromJson(java.nio.file.Files.readString(file),kr.toxicity.model.api.data.raw.ModelData.class);d.assertSupported();d.loadBlueprint(file.getFileName().toString(),false);getLogger().info("MODEL_AUDIT_PASS "+file);}catch(Throwable error){getLogger().log(java.util.logging.Level.WARNING,"MODEL_AUDIT_FAIL "+file,error);}
     }
    }catch(Exception error){getLogger().log(java.util.logging.Level.WARNING,"MODEL_AUDIT_IO",error);}
   });
   case "cancelledleave"->{
    var listener=new org.bukkit.event.Listener(){
     @org.bukkit.event.EventHandler(priority=org.bukkit.event.EventPriority.HIGHEST)
     public void cancel(org.bukkit.event.entity.EntityDismountEvent event){if(event.getEntity().getUniqueId().equals(p.getUniqueId()))event.setCancelled(true);}
    };
    getServer().getPluginManager().registerEvents(listener,this);
    try{p.performCommand("aircraft leave");}finally{org.bukkit.event.HandlerList.unregisterAll(listener);}
   }
   case "nativeleave"->p.leaveVehicle();
   case "seatstate"->{
    for(Entity e:p.getNearbyEntities(25,25,25)) if(scheduler.owned(e)&&e instanceof Slime&&Objects.equals(e.getPersistentDataContainer().get(new NamespacedKey("cloudaircraft","plane"),org.bukkit.persistence.PersistentDataType.STRING),Objects.toString(id))) {
     var reg=kr.toxicity.model.api.tracker.EntityTrackerRegistry.registry(e.getUniqueId());
     p.sendMessage("PROBE_SEAT "+gson.toJson(Map.of("cache",reg.mountedHitBox().containsKey(p.getUniqueId()),"inside",p.isInsideVehicle(),"riding",api.riddenAircraft(p.getUniqueId()).isPresent(),"playerId",p.getEntityId(),"vehicleId",p.getVehicle()==null?-1:p.getVehicle().getEntityId(),"total",reg.mountedHitBox().size())));
    }
   }
   case "carrier"->{
    for(Entity e:p.getNearbyEntities(25,25,25))if(scheduler.owned(e)&&e instanceof Slime&&Objects.equals(e.getPersistentDataContainer().get(new NamespacedKey("cloudaircraft","plane"),org.bukkit.persistence.PersistentDataType.STRING),Objects.toString(id))){
     p.sendMessage("PROBE_CARRIER "+e.getEntityId());
     if(args.length>1&&args[1].equals("event"))getServer().getPluginManager().callEvent(new PlayerInteractEntityEvent(p,e,EquipmentSlot.HAND));
    }
   }
   case "body"->{
    PlaneData d=api.find(id).orElseThrow();
    for(Entity e:p.getNearbyEntities(20,20,20)) if(scheduler.owned(e)&&e instanceof Slime&&Objects.equals(e.getPersistentDataContainer().get(new NamespacedKey("cloudaircraft","plane"),org.bukkit.persistence.PersistentDataType.STRING),id.toString())){
     var reg=kr.toxicity.model.api.tracker.EntityTrackerRegistry.registry(e.getUniqueId());
     var boxes=reg.hitBoxes().stream().filter(h->h.groupName().rawName().contains("body_hitbox")).toList();
     p.sendMessage("PROBE_BODY "+gson.toJson(boxes.stream().map(h->Map.of("id",h.id(),"name",h.groupName().rawName())).toList()));
    }
   }
   case "item"->{int slot=Integer.parseInt(args[2]),count=args.length>3?Integer.parseInt(args[3]):1;ItemStack item=args[1].startsWith("ce:")?items.item(args[1].substring(3)):new ItemStack(Material.valueOf(args[1]));item.setAmount(count);p.getInventory().setItem(slot,item);p.sendMessage("PROBE item");}
   case "held"->p.getInventory().setHeldItemSlot(Integer.parseInt(args[1]));
   case "cursor"->{ItemStack stack=args[1].startsWith("ce:")?items.item(args[1].substring(3)):new ItemStack(Material.valueOf(args[1]));stack.setAmount(Integer.parseInt(args[2]));p.setItemOnCursor(stack);}
   case "guistate"->{
    var inv=p.getOpenInventory().getTopInventory();Map<String,Object> state=new HashMap<>();
    var plain=net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText();
    state.put("title",plain.serialize(p.getOpenInventory().title()));
    state.put("slots",java.util.stream.IntStream.range(0,inv.getSize()).filter(i->inv.getItem(i)!=null).mapToObj(i->{var item=inv.getItem(i);var meta=item.getItemMeta();return Map.of("slot",i,"material",item.getType().name(),"name",meta.hasDisplayName()?plain.serialize(meta.displayName()):"","lore",meta.hasLore()?meta.lore().stream().map(plain::serialize).toList():List.of());}).toList());
    ItemStack carried=p.getItemOnCursor();state.put("cursor",carried.getType().name());state.put("cursorCount",carried.getAmount());
    p.sendMessage("PROBE_GUI "+gson.toJson(state));
   }
   case "far"->p.teleportAsync(new Location(p.getWorld(),5000.5,-60,5000.5));
   case "craft"->{
    p.closeInventory();var view=p.openWorkbench(p.getLocation(),true);var crafting=(CraftingInventory)view.getTopInventory();
    ItemStack[] matrix=new ItemStack[9];matrix[1]=items.item("hull");matrix[3]=items.item("hull");matrix[4]=items.item("engine");matrix[5]=items.item("propeller");matrix[7]=items.item("hull");crafting.setMatrix(matrix);p.updateInventory();
    scheduler.globalDelayed(()->scheduler.entity(p,()->p.sendMessage("PROBE_CRAFT "+Objects.toString(items.id(crafting.getResult()),"none"))),10);
   }
   case "carry"->{p.closeInventory();for(Entity e:p.getNearbyEntities(15,15,15))if(scheduler.owned(e)&&e instanceof Slime&&e.getPersistentDataContainer().has(new NamespacedKey("cloudaircraft","plane"))){p.sendMessage("PROBE_CARRIER "+e.getUniqueId());}}
   case "do"->{String tail=args.length>2?" "+String.join(" ",Arrays.copyOfRange(args,2,args.length)):"";p.performCommand("aircraft "+args[1]+" "+id+tail);}
   case "codec"->{var original=items.item("hull");var encoded=ItemCodec.encode(original);if(!original.isSimilar(ItemCodec.decode(encoded)))throw new IllegalStateException("codec");p.sendMessage("PROBE codec ok");}
   case "input"->{boolean forward=args[1].equals("fly");float pitch=args.length>2?Float.parseFloat(args[2]):-20;p.setRotation(0,pitch);getServer().getPluginManager().callEvent(new PlayerInputEvent(p,new Input(){public boolean isForward(){return forward;}public boolean isBackward(){return !forward;}public boolean isLeft(){return false;}public boolean isRight(){return false;}public boolean isJump(){return forward;}public boolean isSneak(){return false;}public boolean isSprint(){return false;}}));}
   case "mode"->p.setGameMode(GameMode.valueOf(args[1]));
   case "look"->p.setRotation(Float.parseFloat(args[1]),Float.parseFloat(args[2]));
   case "attack"->{
    for(Entity e:p.getNearbyEntities(15,15,15))if(scheduler.owned(e)&&e instanceof Slime&&Objects.equals(e.getPersistentDataContainer().get(new NamespacedKey("cloudaircraft","plane"),org.bukkit.persistence.PersistentDataType.STRING),Objects.toString(id))){
      var boxes=kr.toxicity.model.api.tracker.EntityTrackerRegistry.registry(e.getUniqueId()).hitBoxes().stream().filter(h->h.groupName().rawName().contains("body_hitbox")).toList();
      p.sendMessage("PROBE_BODY "+gson.toJson(boxes.stream().map(h->Map.of("id",h.id(),"name",h.groupName().rawName())).toList()));
    }
   }
   case "damage"->{PlaneData d=api.find(id).orElseThrow();for(Entity entity:p.getNearbyEntities(15,15,15))if(scheduler.owned(entity)&&entity instanceof Slime slime&&entity.getPersistentDataContainer().has(new NamespacedKey("cloudaircraft","plane"))){slime.damage(Double.parseDouble(args[1]),p);break;}}
   case "replay"->{int testY=-60;double testZ=2.5;PlaneData d=api.find(id).orElseThrow();ItemStack token=items.token(d.type(),id);p.getInventory().setItem(0,token);p.getInventory().setHeldItemSlot(0);var block=p.getWorld().getBlockAt(p.getLocation().getBlockX(),(int)testY-1,(int)testZ+6);getServer().getPluginManager().callEvent(new PlayerInteractEvent(p,Action.RIGHT_CLICK_BLOCK,token,block,BlockFace.UP,EquipmentSlot.HAND));}
   case "near"->{PlaneData d=api.find(id).orElseThrow();World world=Bukkit.getWorld(d.world());p.teleportAsync(new Location(world,d.x(),d.y()+1,d.z()-3));}
  }
 }catch(Throwable e){getLogger().log(java.util.logging.Level.SEVERE,"PROBE ERROR",e);p.sendMessage("PROBE_ERROR "+e.getClass().getSimpleName()+" "+e.getMessage());}return true;}
}


