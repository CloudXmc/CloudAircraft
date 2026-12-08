const fs=require('fs');let source=fs.readFileSync(__dirname+'/client.js','utf8');source=source.slice(0,source.indexOf('(async()=>{try{'));
source=source.replace("username:'AircraftTest'","username:'AircraftOri112b'");
source=source.replace("__dirname+'/runtime-report.json'","__dirname+'/'+(process.env.AIRCRAFT_REPORT||'original112-folia351-report.json')");
source+=`
report.target=process.env.AIRCRAFT_TARGET||'Folia 1.21.11-14 / BetterModel 3.5.1';
report.jarSha=require('crypto').createHash('sha256').update(fs.readFileSync(__dirname+'/../CloudAircraft/target/CloudAircraft-1.0.12.jar')).digest('hex');
const layouts=JSON.parse(fs.readFileSync(__dirname+'/../CloudAircraft/src/main/resources/gui-layouts.json'));
let body=[],seat;const passengers=new Map();
c.on('set_passengers',p=>passengers.set(p.entityId,p.passengers));
c.on('system_chat',p=>{const t=text(p.content);if(t.startsWith('PROBE_BODY '))body=JSON.parse(t.substring(11));if(t.startsWith('PROBE_SEAT '))seat=JSON.parse(t.substring(11));});
async function mount(){await chat('airprobe body',350);check(body.length>0,'original model has body hitbox');c.write('use_entity',{target:body[0].id,mouse:2,x:0,y:0,z:0,hand:0,sneaking:false});await sleep(650);}
async function seed(type){c.write('player_input',{inputs:{}});await chat('aircraft leave',400);await chat('airprobe seed '+type,2300);await chat('airprobe near',450);await rcon('kill @e[type=minecraft:creeper]');await rcon('kill @e[type=minecraft:skeleton]');}
async function clickNative(slot,button=0,mode=0){c.write('window_click',{windowId:gui.id,stateId:gui.state,slot,mouseButton:button,mode,changedSlots:[],cursorItem:undefined});await sleep(550);}
async function close(){if(gui.id)c.write('close_window',{windowId:gui.id});await sleep(200);}
(async()=>{try{
 for(let n=0;n<160&&!ready;n++)await sleep(200);check(ready,'original mechanics client joins');await rcon('op AircraftOri112b');
 for(const type of ['biplane','bamboo_hopper','airship','cargo_airship','warship','quadrocopter','gyrodyne']){
  await seed(type);await mount();let start=await status();check(start.riding&&start.inside,type+' mounts');
  if(type==='gyrodyne'){
   c.write('player_input',{inputs:{jump:true}});await sleep(800);let unpedalled=await status();
   check(unpedalled.flight.throttle===0,'gyrodyne does not start from space without pedalling');
   c.write('player_input',{inputs:{forward:true}});await sleep(4300);let pedal=await status();
   check(pedal.flight.throttle===1&&pedal.plane.y>start.plane.y,'gyrodyne W pedalling reaches required speed and launches');
   c.write('player_input',{inputs:{jump:true}});
  }else c.write('player_input',{inputs:{jump:true}});
  if(['biplane','bamboo_hopper'].includes(type)){await sleep(6500);c.write('player_input',{inputs:{jump:true,backward:true}});await sleep(1000);c.write('player_input',{inputs:{jump:true}});await sleep(1800);}else await sleep(8500);let fly=await status();
  check(fly.plane.y>start.plane.y+.3,type+' uses original lift/ascent without fuel in creative');
  check(fly.plane.fuel===0&&fly.flight.throttle===1,type+' original creative fuel exemption');
  if(['biplane','bamboo_hopper'].includes(type)){
   c.write('player_input',{inputs:{right:true}});await sleep(1000);let turn=await status();
   check(turn.plane.yaw>fly.plane.yaw+5,type+' D changes heading');
  }else if(type==='quadrocopter'){
   c.write('player_input',{inputs:{right:true}});await sleep(1300);let strafe=await status();
   check(strafe.plane.x<fly.plane.x-.5,'quadrocopter D strafes to the right');
   c.write('player_input',{inputs:{}});c.write('look',{yaw:75,pitch:0,flags:{onGround:false,horizontalCollision:false}});await sleep(1000);let yaw=await status();
   check(yaw.plane.yaw>40,'quadrocopter follows pilot head yaw as upstream requires');
  }else{
   c.write('player_input',{inputs:{forward:true}});await sleep(1300);let forward=await status();
   check(Math.hypot(forward.plane.x-fly.plane.x,forward.plane.z-fly.plane.z)>.5,type+' horizontal input produces thrust');
  }
  c.write('player_input',{inputs:{shift:true}});await sleep(1200);let shift=await status();
  check(shift.inside&&shift.riding,type+' Shift stays mounted');
  c.write('player_input',{inputs:{}});
  // 原版不要求落地才能访问机载槽位；高空也能放入/取出货物。
  await chat('airprobe do manage',400);check(gui.id>0,type+' inventory opens after original flight');
  const cargo=layouts[type].slots.find(s=>s.type==='inventory');
  await chat('airprobe cursor DIAMOND 3',150);await clickNative(cargo.slot);let cargoState=await status();
  check(cargoState.plane.cargo.some(Boolean),type+' cargo insertion succeeds');
  await close();await chat('aircraft leave',600);let left=await status();check(!left.inside&&!left.riding,type+' explicit dismount clears caches');
 }
 // 原版 UpgradeSlot 禁止同类型跨槽重复，允许不同升级；Shift 依原始 inventorySlots 顺序。
 await seed('biplane');await chat('airprobe do manage',400);
 const upgrades=layouts.biplane.slots.filter(s=>s.type==='upgrade');
 await chat('airprobe cursor ce:enhanced_propeller 2',150);await clickNative(upgrades[0].slot);await clickNative(upgrades[1].slot);
 let duplicate=await status();check(duplicate.plane.upgrades.propeller===1,'same upgrade cannot occupy another original upgrade slot');
 await chat('airprobe cursor ce:eco_engine 1',150);await clickNative(upgrades[1].slot);let distinct=await status();
 check(distinct.plane.upgrades.propeller===1&&distinct.plane.upgrades.economy===1,'different upgrades coexist using original properties');
 await close();await mount();await chat('airprobe mode SURVIVAL',150);
 c.write('player_input',{inputs:{jump:true}});await sleep(900);let empty=await status();
 check(empty.flight.throttle===0&&empty.plane.fuel===0,'survival empty boiler cannot start');
 await chat('aircraft leave',500);await seed('gyrodyne');await mount();await chat('airprobe mode SURVIVAL',150);await chat('airprobe food 5',150);
 c.write('player_input',{inputs:{forward:true}});await sleep(1800);let hungry=await status();check(hungry.flight.throttle===0,'gyrodyne at five food cannot pedal engine up');
 await chat('airprobe food 20',150);await sleep(4500);let fed=await status();
 check(fed.flight.throttle===1&&fed.exhaustion>0,'fed gyrodyne pedals and spends player exhaustion');
 c.write('player_input',{inputs:{}});await chat('aircraft leave',500);
 check(!report.messages.some(t=>t.includes('PROBE_ERROR')),'no original fixture errors');finish();
}catch(e){finish(e.stack||e);}})();setTimeout(()=>finish('original mechanics timeout'),300000);
`;
new Function('require','__dirname',source)(require,__dirname);




