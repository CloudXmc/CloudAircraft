from pathlib import Path
import hashlib,json,re,shutil

ROOT=Path(__file__).resolve().parent.parent
UP=ROOT/'work/aircraft-research/ImmersiveAircraft-1.21.1'
PROJECT=ROOT/'work/CloudAircraft'
RES=PROJECT/'src/main/resources/original'
manifest={'source':'https://github.com/Luke100000/ImmersiveAircraft','baseline':'previously downloaded 1.21.1 branch snapshot; exact release/commit not verified','files':{}}
for folder in ['aircraft','aircraft_upgrades']:
 for src in sorted((UP/'common/src/main/resources/data/immersive_aircraft'/folder).glob('*.json')):
  dst=RES/folder/src.name;dst.parent.mkdir(parents=True,exist_ok=True);shutil.copy2(src,dst)
  manifest['files'][src.relative_to(UP).as_posix()]=hashlib.sha256(src.read_bytes()).hexdigest()
stats=UP/'common/src/main/java/immersive_aircraft/item/upgrade/VehicleStat.java'
defaults={}
for name,number in re.findall(r'register\("([^"]+)",\s*(?:true|false)(?:,\s*([\-\d.]+)f)?\)',stats.read_text('utf-8')):
 defaults[name]=float(number)if number else 0
assert len(defaults)==26,len(defaults)
(RES/'vehicle-stat-defaults.json').write_text(json.dumps(defaults,indent=2)+'\n',encoding='utf-8')
for src in (UP/'common/src/main/java/immersive_aircraft').rglob('*.java'):
 manifest['files'][src.relative_to(UP).as_posix()]=hashlib.sha256(src.read_bytes()).hexdigest()
(PROJECT/'ORIGINAL_BASELINE.json').write_text(json.dumps(manifest,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
print({'types':len(list((RES/'aircraft').glob('*.json'))),'upgrades':len(list((RES/'aircraft_upgrades').glob('*.json'))),'default_stats':len(defaults),'fingerprinted_files':len(manifest['files'])})
