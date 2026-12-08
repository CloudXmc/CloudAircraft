const fs=require('fs');
let source=fs.readFileSync(__dirname+'/client.js','utf8');
source=source.slice(0,source.indexOf('(async()=>{try{'));
const suite=process.env.AIRCRAFT_COMPAT_SUITE||'luminol351';
source=source.replace("target:'Folia 1.21.11-14 / 529aabc'", "target:"+JSON.stringify(suite));
source=source.replace("__dirname+'/runtime-report.json'", "__dirname+"+JSON.stringify('/compatibility109-'+suite+'-report.json'));
source+=`
report.target=${JSON.stringify(suite)}; report.jarSha=require('crypto').createHash('sha256').update(fs.readFileSync(__dirname+'/../CloudAircraft/target/CloudAircraft-1.0.9.jar')).digest('hex');
let body=[],freshBiplane;
c.on('system_chat',p=>{const t=text(p.content);if(t.startsWith('PROBE_BODY '))body=JSON.parse(t.substring(11));});
(async()=>{try{
 for(let i=0;i<130&&!ready;i++)await sleep(200);
 check(ready,'1.0.9 protocol client joins compatibility server');await rcon('op AircraftTest');
 const types={biplane:14,airship:1,cargo_airship:1,gyrodyne:8,quadrocopter:1,bamboo_hopper:27,warship:1};
 for(const [type,count] of Object.entries(types)){
  await chat('airprobe seed '+type,2300);let s=await status();
  if(type==='biplane')freshBiplane=s.plane.id;
  check(s.plane?.type===type&&s.plane?.status==='ACTIVE','places '+type+' with compatible model');
  check(s.models.includes('ca_'+type),'renderer loaded '+type);
  await chat('airprobe near',750);body=[];await chat('airprobe body',500);
  check(body.length===count,type+' creates '+count+' original body hitboxes');
 }
 await chat('airprobe select '+freshBiplane);await chat('airprobe near',1000);await chat('airprobe body',500);
 check(body.length===14,'existing aircraft retains independent body hitboxes');
 c.write('use_entity',{target:body[0].id,mouse:2,x:0,y:0,z:0,hand:0,sneaking:false});await sleep(1200);
 let s=await status();check(s.inside&&s.riding,'actual body-interaction packet mounts pilot');
 await chat('airprobe item COAL 9 4');await chat('airprobe do fuel');await click(36);s=await status();
 check(s.plane.fuel>0,'fuel menu and transaction work on compatibility target');
 const before={...s.plane};await chat('airprobe do engine');await chat('airprobe input fly -20',2500);s=await status();
 check(s.plane.z>before.z+0.3&&s.plane.y>before.y+0.15,'compatible hitbox aircraft moves and climbs');
 await chat('aircraft leave');await chat('aircraft reload',1300);
 check(report.messages.some(t=>t.includes('配置与语言已重载')),'configuration reload succeeds');
 check(!report.messages.some(t=>t.includes('PROBE_ERROR')),'no compatibility driver errors');finish();
}catch(e){finish(e.stack||e);}})();setTimeout(()=>finish('compatibility timeout'),125000);
`;
new Function('require','__dirname',source)(require,__dirname);
