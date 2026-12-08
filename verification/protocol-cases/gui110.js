const fs=require('fs');let source=fs.readFileSync(__dirname+'/client.js','utf8');source=source.slice(0,source.indexOf('(async()=>{try{'));
const suite=process.env.AIRCRAFT_GUI_SUITE||'luminol351';source=source.replace("__dirname+'/runtime-report.json'",'__dirname+'+JSON.stringify('/gui110-'+suite+'-report.json'));
source+=`
report.target=${JSON.stringify(suite)}; report.jarSha=require('crypto').createHash('sha256').update(fs.readFileSync(__dirname+'/../CloudAircraft/target/CloudAircraft-1.0.10.jar')).digest('hex');
(async()=>{try{
 for(let i=0;i<130&&!ready;i++)await sleep(200);check(ready,'GUI client joins target');await rcon('op AircraftTest');
 const layouts=JSON.parse(fs.readFileSync(__dirname+'/../CloudAircraft/src/main/resources/gui-layouts.json','utf8'));
 const zh=JSON.parse(fs.readFileSync(__dirname+'/../CloudAircraft/src/main/resources/lang/zh_cn.json','utf8'));
 for(const [type,layout] of Object.entries(layouts)){
  await chat('airprobe seed '+type,2300);let s=await status();check(s.plane?.type===type&&s.plane?.status==='ACTIVE','native-surface model spawns '+type);
  await chat('airprobe near',600);await chat('airprobe do manage',600);
  check(gui.title.includes(zh['entity.immersive_aircraft.'+type]),'original translated aircraft title '+type);
  check(gui.items.length===layout.size+36,'native inventory size matches '+type+' original slot mapping');
  const expected=layout.slots.filter(slot=>slot.type!=='inventory').length;
  const occupied=gui.items.slice(0,layout.size).filter(v=>v&&v.itemCount>0).length;
  check(occupied>=expected,'typed original slots reach client '+type);
 }
 await chat('airprobe seed biplane',2300);await chat('airprobe near',600);
 await chat('airprobe item COAL 9 4');await chat('airprobe do fuel');await click(36);let s=await status();check(s.plane.fuel>0,'fuel click uses original boiler slot input mode');
 await chat('airprobe item ce:enhanced_propeller 10 1');await chat('airprobe do upgrade');await click(37);s=await status();check(s.plane.upgrades.propeller===1,'upgrade installs from player inventory in original GUI');
 await click(11,1);s=await status();check(!s.plane.upgrades.propeller,'original equipped slot right-click refunds upgrade once');
 await chat('airprobe item DIAMOND 11 17');await chat('airprobe do cargo');await click(38);s=await status();check(s.plane.cargo.some(v=>v.length>0),'original cargo grid accepts transaction');await click(5);s=await status();check(s.plane.cargo.every(v=>v===''),'original cargo slot withdrawal persists');check(s.inventory.filter(v=>v.type==='DIAMOND').reduce((n,v)=>n+v.count,0)===17,'cargo returns exact stack');await click(5);s=await status();check(s.inventory.filter(v=>v.type==='DIAMOND').reduce((n,v)=>n+v.count,0)===17,'repeat empty cargo click cannot duplicate');
 await chat('airprobe do manage');check(!gui.items.slice(0,36).some(v=>v?.itemId===0),'menu still populated');
 await chat('aircraft reload',1100);check(report.messages.some(t=>t.includes('配置与语言已重载')),'original language JSON reload succeeds');
 check(!report.messages.some(t=>t.includes('PROBE_ERROR')),'no GUI driver errors');finish();
}catch(e){finish(e.stack||e);}})();setTimeout(()=>finish('GUI109 timeout'),150000);
`;
new Function('require','__dirname',source)(require,__dirname);
