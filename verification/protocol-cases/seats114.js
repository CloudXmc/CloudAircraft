const fs = require('fs');
let source = fs.readFileSync(__dirname+'/client.js','utf8');
source = source.slice(0,source.indexOf('(async()=>{try{'));
source=source.replace("username:'AircraftTest'","username:'AircraftSeat112'");
const suite=process.env.AIRCRAFT_SEAT_SUITE||'luminol351';
source=source.replace("__dirname+'/runtime-report.json'",'__dirname+'+JSON.stringify('/fix114/seats-'+suite+'-report.json'));
source+=`
report.target=${JSON.stringify(suite)}; report.jarSha=require('crypto').createHash('sha256').update(fs.readFileSync(__dirname+'/../CloudAircraft/target/CloudAircraft-1.0.14.jar')).digest('hex');
let seat,body=[],passengers=new Map();
c.on('set_passengers',p=>passengers.set(p.entityId,p.passengers));
c.on('system_chat',p=>{const t=text(p.content);if(t.startsWith('PROBE_SEAT '))seat=JSON.parse(t.substring(11));if(t.startsWith('PROBE_BODY '))body=JSON.parse(t.substring(11));});
async function seats(){await chat('airprobe seatstate',650);report.seats??=[];report.seats.push(seat);return seat;}
async function board(){await chat('airprobe near',700);await chat('airprobe body',400);c.write('use_entity',{target:body[0].id,mouse:2,x:0,y:0,z:0,hand:0,sneaking:false});await sleep(750);}
(async()=>{try{
 for(let i=0;i<150&&!ready;i++)await sleep(200);check(ready,'client joined seat regression target');await rcon('op AircraftSeat112');
 await chat('airprobe seed biplane',2500);await board();let b=await seats();check(b.inside&&b.cache&&b.riding,'body packet mounts native seat and both registries');
 if(!${JSON.stringify(suite)}.startsWith('baseline')) {await chat('airprobe cancelledleave',600);let kept=await seats();check(kept.inside===kept.cache&&kept.cache===kept.riding,'third-party cancellation leaves native and both registry states consistent');if(!kept.inside)await board();}
 await chat('aircraft leave',800);let a=await seats();
 if(${JSON.stringify(suite)}.startsWith('baseline')) {report.baseline={command:a};await board();await chat('airprobe nativeleave',800);report.baseline.native=await seats();finish();return;}
 check(!a.inside&&!a.cache&&!a.riding,'leave command clears native passenger, BetterModel cache and aircraft state');
 check(!(passengers.get(b.vehicleId)||[]).includes(b.playerId),'leave packet removes player from seat on client');
 await board();b=await seats();check(b.inside&&b.cache&&b.riding,'reboard works after leave');
 c.write('player_input',{inputs:{shift:true}});await sleep(1100);c.write('player_input',{inputs:{shift:false}});a=await seats();
 check(!a.inside&&!a.cache&&!a.riding,'Shift clears native passenger and both registries');
 check(!(passengers.get(b.vehicleId)||[]).includes(b.playerId),'Shift sends client passenger removal');
 await chat('aircraft leave',650);await board();check((await seats()).inside,'explicit leave permits reboard after Shift control');await chat('airprobe nativeleave',800);a=await seats();check(a.inside&&a.cache&&a.riding,'BetterModel native dismount remains guarded; Shift uses explicit input path');await chat('aircraft leave',650);
 await chat('airprobe seed airship',2500);await board();await chat('airprobe do seat 2',800);b=await seats();check(b.inside&&b.cache&&b.riding&&b.total===1,'seat switch preserves exactly one passenger record');
 await chat('aircraft leave',800);a=await seats();check(!a.inside&&!a.cache&&!a.riding,'passenger-seat leave clears state');
 await board();await chat('airprobe far',1200);let far=await status();check(far.playerZ<4900&&far.inside&&far.riding,'target core rejects teleportAsync while still riding without corrupting seat state');
 await chat('aircraft leave',800);await chat('airprobe far',2000);for(let retry=0;retry<15;retry++){far=await status();if(far.playerZ>4900)break;await sleep(400);}check(far.playerZ>4900&&!far.inside&&!far.riding,'cross-region teleport after dismount leaves no ride ownership');await chat('airprobe near',1000);a=await seats();check(!a.cache&&a.total===0,'old aircraft retains no mounted player after cross-region teleport');
 check(!report.messages.some(t=>t.includes('PROBE_ERROR')),'no probe errors');finish();
}catch(e){finish(e.stack||e);}})();setTimeout(()=>finish('seat timeout'),120000);
`;
new Function('require','__dirname',source)(require,__dirname);
