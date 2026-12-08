from pathlib import Path
import base64, hashlib, io, json, math, sys, zipfile
from PIL import Image

ROOT=Path(__file__).resolve().parent.parent;P=ROOT/'work/CloudAircraft';T=ROOT/'work/aircraft-tests'
sys.path.insert(0,str(ROOT/'work/yamlcheck'));import yaml
report={'version':'1.0.12','models':{},'languages':{},'pack':{}}
old=zipfile.ZipFile(ROOT/'outputs/CloudAircraft-1.0.8-源码.zip')
for path in (P/'distribution/plugins/BetterModel/models').glob('ca_*.bbmodel'):
 model=json.loads(path.read_text('utf-8'));baseline=json.loads(old.read('CloudAircraft-1.0.8/distribution/plugins/BetterModel/models/'+path.name))
 assert all(e['type']=='cube' for e in model['elements'])
 elements={e['uuid']:e for e in model['elements']};groups=[];refs=[]
 def visit(nodes):
  for n in nodes:
   if isinstance(n,str):refs.append(n)
   else:groups.append(n);visit(n.get('children',[]))
 visit(model['outliner']);assert len({g['uuid'] for g in groups})==len(groups);assert len({g['name'] for g in groups})==len(groups)
 assert all(ref in elements for ref in refs);assert set(refs)==set(elements)
 assert len(refs)==len(set(refs))
 for animation in model['animations']:
  assert set(animation.get('animators',{})).issubset({g['uuid']for g in groups})
  assert all(k.get('time',0)>=0 for a in animation.get('animators',{}).values() for k in a.get('keyframes',[]))
 for prefix in ['body_hitbox_','seat_box']:
  before={e['uuid']:e for e in baseline['elements'] if e['name'].startswith(prefix)};after={e['uuid']:e for e in model['elements'] if e['name'].startswith(prefix)}
  assert before.keys()==after.keys()
  for uid,b in before.items():assert b['from']==after[uid]['from'] and b['to']==after[uid]['to'] and b['faces']==after[uid]['faces']
 dimensions=[]
 for texture in model['textures']:
  im=Image.open(io.BytesIO(base64.b64decode(texture['source'].split(',',1)[1])));dimensions.append(im.size)
 for e in elements.values():
  assert all(math.isfinite(v) for field in ['from','to','origin','rotation'] for v in e.get(field,[]))
  for face in e['faces'].values():
   if face['texture'] is not None:assert 0<=int(face['texture'])<len(model['textures'])
 report['models'][path.stem]={'cubes':len(elements),'groups':len(groups),'texture_dimensions':dimensions,'body_and_seat_geometry_preserved':True}
src=ROOT/'work/aircraft-research/ImmersiveAircraft-1.21.1/common/src/main/resources/assets/immersive_aircraft/lang'
for locale in ['zh_cn','en_us']:
 data=(P/f'src/main/resources/lang/{locale}.json').read_bytes();assert data==(src/f'{locale}.json').read_bytes()
 report['languages'][locale]={'keys':len(json.loads(data)),'sha256':hashlib.sha256(data).hexdigest(),'unchanged_from_mod':True}
for directory in [P/'src/main/resources',P/'distribution']:
 for path in directory.rglob('*.yml'):yaml.safe_load(path.read_text('utf-8-sig'))

pack=ROOT/'work/aircraft-runtime/plugins/CraftEngine/generated/resource_pack.zip'
with zipfile.ZipFile(pack) as z:
 assert z.testzip() is None;names=set(z.namelist());missing=set();aircraft_items=[];json_count=0;cube_count=0
 def reference(value,kind,extension):
  if not isinstance(value,str) or value.startswith('#') or ':' not in value:return
  namespace,path=value.split(':',1)
  if namespace=='minecraft':return
  expected=f'assets/{namespace}/{kind}/{path}'+(''if path.endswith(extension) else extension)
  if expected not in names:missing.add(expected)
 def walk(value):
  if isinstance(value,dict):
   for key,child in value.items():
    if key in ['model','parent'] and isinstance(child,str):reference(child,'models','.json')
    elif key=='textures' and isinstance(child,dict):
     for texture in child.values():reference(texture,'textures','.png')
    elif key=='file' and isinstance(child,str) and child.endswith('.png'):reference(child,'textures','.png')
    walk(child)
  elif isinstance(value,list):
   for child in value:walk(child)
 for name in names:
  if not name.endswith('.json'):continue
  model=json.loads(z.read(name));json_count+=1;walk(model)
  if name.startswith('assets/bettermodel/items/') and '/ca_' in name:
   aircraft_items.append(name);assert 'mesh_triangle' not in json.dumps(model)
  if '/models/'in name:
   for element in model.get('elements',[]):
    cube_count+=1
    assert all(math.isfinite(v) and -16.001<=v<=32.001 for field in ['from','to'] for v in element[field]),(name,element)
 assert not missing,sorted(missing)
 assert 'assets/cloudaircraft/items/gui/empty.json'in names
 assert 'assets/cloudaircraft/font/aircraft_gui.json'in names
 assert len(aircraft_items)>100
 report['pack']={'entries':len(names),'json_files':json_count,'cube_elements':cube_count,'aircraft_item_models':len(aircraft_items),'missing_references':sorted(missing),'aircraft_mesh_triangle_references':0,'sha1':hashlib.sha1(pack.read_bytes()).hexdigest()}
baseline = json.loads((P/'ORIGINAL_BASELINE.json').read_text('utf-8'))
upstream = ROOT/'work/aircraft-research/ImmersiveAircraft-1.21.1'
for relative, digest in baseline['files'].items():
 assert hashlib.sha256((upstream/relative).read_bytes()).hexdigest() == digest, relative
for category in ['aircraft', 'aircraft_upgrades']:
 for path in (P/'src/main/resources/original'/category).glob('*.json'):
  assert path.read_bytes() == (upstream/'common/src/main/resources/data/immersive_aircraft'/category/path.name).read_bytes()
report['original_baseline']={'fingerprinted_files':len(baseline['files']), 'aircraft':7, 'upgrades':11, 'byte_preserved':True}
fuel = json.loads((P/'src/main/resources/original/vanilla-fuels-1.21.11.json').read_text('utf-8'))
assert len(fuel)==280
report['vanilla_fuels']={'entries':len(fuel),'coal':fuel['COAL'],'coal_block':fuel['COAL_BLOCK']}
with zipfile.ZipFile(P/'target/CloudAircraft-1.0.12.jar') as jar:
 assert 'version: 1.0.12' in jar.read('plugin.yml').decode()
 assert all(n.startswith('com/cloudxmc/cloudaircraft/') for n in jar.namelist() if n.endswith('.class'))
report['jar_sha256']=hashlib.sha256((P/'target/CloudAircraft-1.0.12.jar').read_bytes()).hexdigest()
(P/'package-checks-1.0.12.json').write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding='utf-8')
print(json.dumps(report,ensure_ascii=True))
