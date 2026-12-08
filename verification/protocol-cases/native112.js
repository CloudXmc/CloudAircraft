const fs=require('fs');let source=fs.readFileSync(__dirname+'/client.js','utf8');source=source.slice(0,source.indexOf('(async()=>{try{'));
source=source.replace("__dirname+'/runtime-report.json'","__dirname+'/'+(process.env.AIRCRAFT_REPORT||'native112-luminol351-report.json')");
source=source.replace("username:'AircraftTest'","username:'AircraftTest112'");
source+=`
report.target=process.env.AIRCRAFT_TARGET||'Luminol 1.21.11 / BetterModel 3.5.1';
report.jarSha=require('crypto').createHash('sha256').update(fs.readFileSync(__dirname+'/../CloudAircraft/target/CloudAircraft-1.0.12.jar')).digest('hex');
let view,body=[];c.on('system_chat',p=>{const t=text(p.content);if(t.startsWith('PROBE_GUI '))view=JSON.parse(t.substring(10));if(t.startsWith('PROBE_BODY '))body=JSON.parse(t.substring(11));});
c.on('action_bar',p=>{report.hud??=[];report.hud.push(text(p.text));});
async function g(){await chat('airprobe guistate',350);return view;}
async function nativeClick(slot,button=0,mode=0,delay=550){c.write('window_click',{windowId:gui.id,stateId:gui.state,slot,mouseButton:button,mode,changedSlots:[],cursorItem:undefined});await sleep(delay);}
async function close(){if(gui.id)c.write('close_window',{windowId:gui.id});await sleep(250);}
async function seed(type='biplane'){await chat('airprobe seed '+type,2200);await chat('airprobe near',600);}
async function mount(){await chat('airprobe body',400);check(body.length>0,'model body hitboxes are available');c.write('use_entity',{target:body[0].id,mouse:2,x:0,y:0,z:0,hand:0,sneaking:false});await sleep(700);}
async function attack(){await chat('airprobe attack',300);c.write('use_entity',{target:body[0].id,mouse:1,sneaking:false});await sleep(750);}
const slotAmount=(s,key)=>{const value=s.plane.slots[key];return value?true:false;};
(async()=>{try{
 for(let i=0;i<160&&!ready;i++)await sleep(200);check(ready,'native 1.21.11 client joins target');await rcon('op AircraftTest112');
 await seed();await chat('airprobe do manage',550);
 await chat('airprobe cursor COAL 8',200);await nativeClick(9);let s=await status();let v=await g();
 check(s.plane.fuel===0&&slotAmount(s,'boiler:0')&&v.slots.find(x=>x.slot===9)?.material==='COAL'&&v.cursor==='AIR','fuel stack enters original boiler instead of immediate numeric conversion');
 check(!s.plane.cargo.some(Boolean),'boiler insertion does not deposit into cargo');
 await nativeClick(9,1);v=await g();check(v.cursor==='COAL'&&v.cursorCount===4,'right click picks up half the fuel stack');
 await nativeClick(9,1);v=await g();check(v.cursorCount===3,'right click places exactly one fuel');
 await chat('airprobe cursor AIR 1',200);await nativeClick(9);v=await g();check(v.cursor==='COAL'&&v.cursorCount===5,'left click picks up remaining fuel stack');
 await nativeClick(9);v=await g();check(v.cursor==='AIR','left click returns whole fuel stack');
 await chat('airprobe item DIAMOND 9 6',200);await nativeClick(36);v=await g();check(v.cursor==='DIAMOND'&&v.cursorCount===6,'ordinary player-inventory click picks up stack normally');
 await nativeClick(9);v=await g();check(v.cursor==='DIAMOND'&&v.cursorCount===6,'wrong material does not enter fuel slot');
 await nativeClick(5);v=await g();check(v.cursor==='AIR'&&v.slots.some(x=>x.slot===5&&x.material==='DIAMOND'),'cursor can place into an exact cargo slot');
 await nativeClick(5,1);v=await g();check(v.cursor==='DIAMOND'&&v.cursorCount===3,'right click picks up half cargo');
 await nativeClick(6);v=await g();check(v.cursor==='AIR','cargo can be moved into another exact slot');
 await nativeClick(5,0,1);s=await status();check(s.inventory.some(x=>x.type==='DIAMOND'&&x.count===3),'shift click withdraws cargo to backpack');
 await chat('airprobe cursor ce:enhanced_propeller 2',200);await nativeClick(29);s=await status();v=await g();
 check(s.plane.upgrades.propeller===1&&v.cursorCount===1&&v.slots.some(x=>x.slot===29&&x.material==='PAPER'),'upgrade places one item into clicked original slot');
 await chat('airprobe cursor AIR 1',200);await nativeClick(29);s=await status();v=await g();check(!s.plane.upgrades.propeller&&v.cursorCount===1,'left click takes installed upgrade back to cursor');
 await chat('airprobe cursor AIR 1',200);await chat('airprobe item COAL 10 9',200);await nativeClick(37,0,1);v=await g();s=await status();
 check(v.cursor==='AIR'&&!s.inventory.some(x=>x.slot===10)&&s.plane.fuel===0,'shift fuel transfer stores reserves without consuming fuel yet');
 await close();await seed();await chat('airprobe do manage',450);await chat('airprobe cursor DIAMOND 8',200);
 await nativeClick(-999,0,5,50);await nativeClick(5,1,5,50);await nativeClick(6,1,5,50);await nativeClick(-999,2,5,700);
 v=await g();check(v.cursor==='AIR'&&v.slots.filter(x=>[5,6].includes(x.slot)&&x.material==='DIAMOND').length===2,'native drag distributes cargo between original slots');
 await nativeClick(5,0,1);await nativeClick(6,0,1);s=await status();check(s.inventory.filter(x=>x.type==='DIAMOND').reduce((n,x)=>n+x.count,0)===8,'drag and withdrawal preserve exact item total');
 await chat('airprobe cursor COAL 4',200);await nativeClick(9);await close();await mount();

 await chat('airprobe mode SURVIVAL',150);
 c.write('look',{yaw:0,pitch:75,flags:{onGround:false,horizontalCollision:false}});
 c.write('player_input',{inputs:{forward:true}});await sleep(1500);let taxi=await status();
 check(taxi.plane.fuel===1600&&taxi.plane.boilerFuel[0]===1600,'one coal yields original 1600 burn ticks and W alone does not burn throttle');
 check(taxi.flight.throttle===0,'W is ground push instead of throttle');
 c.write('player_input',{inputs:{jump:true}});let start=await status();await sleep(7000);let fly=await status();
 check(fly.plane.y>start.plane.y+.5&&fly.plane.z>start.plane.z+8,'original space throttle takes off using ground-pitch lift');
 check(fly.carrierPitch<0,'fixed-wing ground pitch points nose upward');
 check(fly.plane.fuel>1000&&fly.plane.fuel<1600,'running engine consumes original burn ticks');
 c.write('player_input',{inputs:{}});let beforeLook=await status();
 c.write('look',{yaw:120,pitch:-75,flags:{onGround:false,horizontalCollision:false}});await sleep(800);let afterLook=await status();
 check(Math.abs(afterLook.plane.yaw-beforeLook.plane.yaw)<15,'default keyboard mode does not snap aircraft yaw to camera');
 c.write('player_input',{inputs:{backward:true}});await sleep(800);let pull=await status();
 check(pull.carrierPitch<afterLook.carrierPitch-8,'S pulls nose up with real protocol input');
 c.write('player_input',{inputs:{forward:true}});await sleep(2000);let push=await status();
 check(push.carrierPitch>pull.carrierPitch+8,'W pushes nose down with real protocol input');
 c.write('player_input',{inputs:{shift:true}});await sleep(900);let shifted=await status();
 check(shifted.riding&&shifted.inside,'Shift brakes instead of dismounting');
 check(shifted.flight.throttle===0,'Shift lowers original throttle to zero');
 c.write('player_input',{inputs:{}});await chat('aircraft leave',650);let left=await status();
 check(!left.riding&&!left.inside,'explicit leave clears passenger and aircraft state');
 await seed();await chat('airprobe do manage',450);await chat('airprobe cursor COAL 7',200);await nativeClick(9);await close();
 await chat('airprobe item DIAMOND_AXE 0 1',200);await chat('airprobe held 0',100);await chat('airprobe mode CREATIVE',150);await attack();s=await status();
 check(s.plane.status==='DESTROYED','creative left attack on actual model hitbox destroys aircraft');
 await chat('airprobe do recover',800);s=await status();check(s.inventory.some(x=>x.type==='COAL'&&x.count===7),'destroyed aircraft fuel reserves recover once');
 const total=s.inventory.filter(x=>x.type==='COAL').reduce((n,x)=>n+x.count,0);await chat('airprobe do recover',650);s=await status();
 check(s.inventory.filter(x=>x.type==='COAL').reduce((n,x)=>n+x.count,0)===total,'repeated recovery does not duplicate reserves');
 await seed();await chat('airprobe item DIAMOND_AXE 0 1',200);await chat('airprobe held 0',100);await chat('airprobe mode SURVIVAL',150);await attack();s=await status();
 check(s.plane.health>0&&s.plane.health<100,'survival model attack reduces aircraft durability');
 for(let i=0;i<24&&s.plane.status==='ACTIVE';i++){await attack();s=await status();}
 check(s.plane.status==='DESTROYED','repeated survival model attacks destroy aircraft');
 await seed('warship');await chat('airprobe do manage',450);await chat('airprobe cursor COAL 2',200);await nativeClick(4);await close();await mount();
 c.write('player_input',{inputs:{forward:true,jump:true}});await sleep(3000);s=await status();
 check(s.plane.fuel>0&&s.plane.fuel<1600,'warship can consume fuel from its second original boiler slot');
 c.write('player_input',{inputs:{}});await chat('aircraft leave',600);
 check(!report.messages.some(t=>t.includes('PROBE_ERROR')),'no fixture failures');finish();
}catch(e){finish(e.stack||e);}})();setTimeout(()=>finish('native112 timeout'),240000);
`;
new Function('require','__dirname',source)(require,__dirname);
