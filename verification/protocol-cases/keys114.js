const fs=require('fs');let source=fs.readFileSync(__dirname+'/client.js','utf8');source=source.slice(0,source.indexOf('(async()=>{try{'));
source=source.replace("username:'AircraftTest'","username:'AircraftKeys114'").replace("__dirname+'/runtime-report.json'","__dirname+'/fix114/keys-'+(process.env.AIRCRAFT_CORE||'luminol')+'-report.json'");
source+=`
report.jarSha=require('crypto').createHash('sha256').update(fs.readFileSync(__dirname+'/../CloudAircraft/target/CloudAircraft-1.0.14.jar')).digest('hex');let body=[],seat; const passengers=new Map();
c.on('set_passengers',p=>passengers.set(p.entityId,p.passengers));
c.on('system_chat',p=>{const t=text(p.content);if(t.startsWith('PROBE_BODY '))body=JSON.parse(t.substring(11));if(t.startsWith('PROBE_SEAT '))seat=JSON.parse(t.substring(11));});
async function close(){if(gui.id)c.write('close_window',{windowId:gui.id});gui.id=0;await sleep(250);}
async function swap(){c.write('block_dig',{status:6,location:{x:0,y:0,z:0},face:0,sequence:0});await sleep(650);}
async function board(){await chat('airprobe near',650);await chat('airprobe body',250);c.write('use_entity',{target:body[0].id,mouse:2,x:0,y:0,z:0,hand:0,sneaking:false});await sleep(700);}
async function seats(){await chat('airprobe seatstate',400);return seat;}
async function input(bits,ms=700){c.write('player_input',{inputs:bits});await sleep(ms);}
const amount=(s,t)=>s.inventory.filter(x=>x.type===t).reduce((a,x)=>a+x.count,0);
(async()=>{try{
 for(let i=0;i<150&&!ready;i++)await sleep(200);check(ready,'input protocol client joins');await rcon('op AircraftKeys114');
 await chat('airprobe seed biplane',2500);await chat('airprobe item DIAMOND 0 3',150);await chat('airprobe held 0',150);
 await swap();let s=await status();check(s.mainhand==='AIR'&&s.offhand==='DIAMOND'&&!gui.id,'on-foot F swaps hands normally');await swap();
 await board();check((await seats()).inside,'test pilot boards');await swap();s=await status();
 check(gui.id>0&&gui.title.includes('双翼'),'F opens original biplane GUI');check(s.mainhand==='DIAMOND'&&s.offhand==='AIR','F aboard preserves both hands');
 await chat('airprobe cursor ce:heavy_crossbow 1',150);await click(2);s=await status();check(s.plane.upgrades.heavy_crossbow===1,'crossbow installed in original weapon slot');await close();
 await chat('airprobe item ARROW 0 5',150);await chat('airprobe held 0',150);await swap();s=await status();check(gui.id>0&&amount(s,'ARROW')===5,'F with ammunition opens menu without firing');await close();
 c.write('use_item',{hand:0,sequence:1,rotation:{x:0,y:0}});await sleep(700);s=await status();check(amount(s,'ARROW')===4,'right click air fires exactly once');check(!gui.id,'firing does not open GUI');
 await sleep(500);await chat('airprobe body',250);c.write('use_entity',{target:body[0].id,mouse:2,x:0,y:0,z:0,hand:0,sneaking:false});await sleep(700);s=await status();check(amount(s,'ARROW')===3&&s.inside&&s.riding,'right click model fires once and keeps existing seat');
 await chat('airprobe item AIR 0',150);c.write('use_item',{hand:0,sequence:2,rotation:{x:0,y:0}});await sleep(600);check(!gui.id,'empty hand right click no longer steals menu input');
 await chat('airprobe item SPYGLASS 0',150);c.write('use_item',{hand:0,sequence:3,rotation:{x:0,y:0}});await sleep(600);s=await status();check(!gui.id&&s.mainhand==='SPYGLASS'&&s.inside,'ordinary right click item use remains available');
 await input({jump:true},1100);s=await status();check(s.flight.throttle>.5&&s.inside,'space increases throttle');await input({sprint:true},1100);s=await status();check(s.flight.throttle===0&&s.nativeInput.sprint&&s.inside,'sprint input reduces throttle to zero without leaving');
 let b=await seats();await input({shift:true,jump:true,sprint:true},700);let a=await seats();check(!a.inside&&!a.cache&&!a.riding,'Shift overrides simultaneous throttle inputs and clears all seat state');check(!(passengers.get(b.vehicleId)||[]).includes(b.playerId),'Shift sends passenger removal to client');await input({},150);await board();check((await seats()).inside,'immediate reboard survives old exit tasks');await input({shift:true},500);await input({},100);
 await chat('airprobe seed airship',2500);await board();await input({jump:true},8000);s=await status();const startY=s.playerY;check(s.inside&&s.flight.enginePower>0,'airship ascends with running engine');await input({sprint:true},1100);s=await status();check(s.inside&&s.flight.yInput<0&&(s.flight.vertical<0||s.playerY<startY),'sprint input descends airship without dismount');await input({shift:true},600);a=await seats();check(!a.inside&&!a.cache&&!a.riding,'airship Shift exits and clears registry');
 check(!report.messages.some(t=>t.includes('PROBE_ERROR')),'no test driver errors');finish();
}catch(e){finish(e.stack||e);}})();setTimeout(()=>finish('control suite timeout'),160000);
`;
new Function('require','__dirname',source)(require,__dirname);


