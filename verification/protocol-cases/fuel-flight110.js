const fs=require('fs');
let source=fs.readFileSync(__dirname+'/client.js','utf8');source=source.slice(0,source.indexOf('(async()=>{try{'));
source=source.replace("__dirname+'/runtime-report.json'","__dirname+'/fuel-flight110-report.json'");
source+=`
report.target=process.env.AIRCRAFT_TARGET||'Luminol 1.21.11 / BetterModel 3.5.1';
report.jarSha=require('crypto').createHash('sha256').update(fs.readFileSync(__dirname+'/../CloudAircraft/target/CloudAircraft-1.0.10.jar')).digest('hex');
let view,body=[];
c.on('action_bar',p=>{report.hud??=[];report.hud.push(text(p.text));});
c.on('system_chat',p=>{const t=text(p.content);if(t.startsWith('PROBE_GUI '))view=JSON.parse(t.substring(10));if(t.startsWith('PROBE_BODY '))body=JSON.parse(t.substring(11));});
async function guiState(){await chat('airprobe guistate',450);return view;}
async function packetClick(slot,button=0,mode=0){c.write('window_click',{windowId:gui.id,stateId:gui.state,slot,mouseButton:button,mode,changedSlots:[],cursorItem:undefined});await sleep(850);}
async function mountBody(){await chat('airprobe near',700);await chat('airprobe body',500);c.write('use_entity',{target:body[0].id,mouse:2,x:0,y:0,z:0,hand:0,sneaking:false});await sleep(800);}
(async()=>{try{
 for(let i=0;i<160&&!ready;i++)await sleep(200);check(ready,'native-input client joins target with BetterModel 3.5.1');await rcon('op AircraftTest');
 await chat('airprobe seed biplane',2400);if(process.env.AIRCRAFT_SNOW)await chat('airprobe snow',1000);await chat('airprobe near',700);await chat('airprobe do manage',650);
 let g=await guiState();check(g.slots.some(v=>v.slot===9&&v.material==='COAL'&&v.name==='燃料槽'),'original boiler position has visible coal and original fuel label');
 check(g.title.includes('燃料 0/1600'),'GUI title shows current fuel and capacity before input');
 check(g.slots.find(v=>v.slot===9).lore.some(t=>t.includes('0 / 1600')),'fuel slot tooltip contains readable numeric state');
 await chat('airprobe item COAL 9 6');await packetClick(36);let s=await status();
 check(s.plane.fuel===160&&s.inventory.some(v=>v.slot===9&&v.count===5),'ordinary manage click consumes exactly one coal and adds 160 fuel without selecting command mode');
 check(s.plane.cargo.every(v=>v===''),'automatic fuel input does not hide coal in cargo');
 g=await guiState();check(g.title.includes('160/1600'),'successful fuel transaction refreshes visible title');
 await packetClick(36,0,1);s=await status();check(s.plane.fuel===320&&s.inventory.some(v=>v.slot===9&&v.count===4),'native shift click adds one fuel unit exactly once');
 await chat('airprobe cursor COAL 3');await packetClick(9);s=await status();g=await guiState();
 check(s.plane.fuel===480,'cursor fuel click on original boiler adds fuel');
 const coal=s.inventory.filter(v=>v.type==='COAL').reduce((n,v)=>n+v.count,0)+(g.cursor==='COAL'?g.cursorCount:0);
 check(coal===6,'cursor and backpack retain exact remaining coal without duplication');
 await chat('airprobe cursor DIAMOND 2');await packetClick(9);s=await status();g=await guiState();
 check(s.plane.fuel===480&&g.cursor==='DIAMOND'&&g.cursorCount===2,'invalid cursor fuel is rejected without consumption');
 await chat('airprobe cursor AIR 1');
 await packetClick(5);await chat('airprobe item COAL 10 3');await packetClick(37);s=await status();
 check(s.plane.fuel===480&&s.plane.cargo.some(v=>v.length>0),'explicit cargo selection can still store coal as cargo');
 await packetClick(5);s=await status();check(s.plane.cargo.every(v=>v===''),'explicit cargo fuel can be withdrawn');
 await chat('airprobe item COAL 9 64');await chat('airprobe do fuel',600);
 for(let i=0;i<7;i++)await packetClick(36);
 s=await status();check(s.plane.fuel===1600,'repeated fuel transactions cap at actual capacity');
 const before=s.inventory.filter(v=>v.type==='COAL').reduce((n,v)=>n+v.count,0);await packetClick(36);s=await status();
 check(s.plane.fuel===1600&&s.inventory.filter(v=>v.type==='COAL').reduce((n,v)=>n+v.count,0)===before,'full fuel rejects further clicks without losing coal');
 // 正常协议上车；不用 airprobe input / engine 命令模拟启动或抬升。
 c.write('close_window',{windowId:gui.id});await sleep(300);await mountBody();s=await status();check(s.inside&&s.riding,'body use-entity packet seats real protocol player');
 c.write('player_input',{inputs:{forward:true,jump:true}});await sleep(6000);let fly=await status();
 check(fly.plane.z>s.plane.z+8&&fly.plane.y>s.plane.y+1,'native W plus space automatically starts engine, advances and climbs');
 check(fly.plane.fuel<1600&&fly.plane.fuel>0,'real input flight burns previously displayed fuel');
 check(report.messages.some(t=>t.includes('发动机已启动')),'automatic W ignition is confirmed to player');
 check(report.hud?.some(t=>t.includes('油门')&&!t.includes('油门 0%')&&t.includes('运行')&&t.includes('燃料')),'basic actionbar exposes nonzero throttle, engine and fuel');
 await chat('aircraft engine',700);let stopped=await status();await sleep(1200);let held=await status();
 check(held.plane.fuel===stopped.plane.fuel,'manual engine stop is not overridden while W remains held');
 c.write('player_input',{inputs:{}});await sleep(500);c.write('player_input',{inputs:{forward:true,jump:true}});await sleep(1600);let restarted=await status();
 check(restarted.plane.fuel<held.plane.fuel,'release and press W again intentionally restarts engine');
 c.write('player_input',{inputs:{}});await sleep(300);await chat('aircraft leave',700);
 await chat('airprobe seed airship',2400);await mountBody();s=await status();c.write('player_input',{inputs:{forward:true,jump:true}});await sleep(4500);fly=await status();
 check(fly.plane.y<=s.plane.y+.5&&fly.plane.fuel===0,'native W cannot start empty-fuel aircraft');
 check(report.messages.some(t=>t.includes('没有燃料')),'empty-fuel ignition explains missing fuel');
 c.write('player_input',{inputs:{}});await chat('aircraft leave',700);
 check(!report.messages.some(t=>t.includes('PROBE_ERROR')),'no fixture errors');finish();
}catch(e){finish(e.stack||e);}})();setTimeout(()=>finish('fuel-flight110 timeout'),180000);
`;
if(process.env.AIRCRAFT_SNOW)source=source.replaceAll('fuel-flight110-report.json','fuel-flight110-folia351-snow-report.json');
new Function('require','__dirname',source)(require,__dirname);
