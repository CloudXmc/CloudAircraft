from pathlib import Path
import base64, hashlib, io, json, math, sys, zipfile
from PIL import Image

ROOT=Path(__file__).resolve().parent.parent;P=ROOT;T=ROOT/'verification'
sys.path.insert(0,str(ROOT/'work/yamlcheck'));import yaml
report={'version':'1.0.10','models':{},'languages':{},'pack':{}}
old=zipfile.ZipFile(ROOT/'tools/baseline-models-1.0.8.zip')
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
src=ROOT/'tools/original-gui-resources/assets/immersive_aircraft/lang'
for locale in ['zh_cn','en_us']:
 data=(P/f'src/main/resources/lang/{locale}.json').read_bytes();assert data==(src/f'{locale}.json').read_bytes()
 report['languages'][locale]={'keys':len(json.loads(data)),'sha256':hashlib.sha256(data).hexdigest(),'unchanged_from_mod':True}
for directory in [P/'src/main/resources',P/'distribution']:
 for path in directory.rglob('*.yml'):yaml.safe_load(path.read_text('utf-8-sig'))

pack=ROOT/'verification/client-pack.zip'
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
(P/'package-checks-1.0.10.json').write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding='utf-8')
print(json.dumps(report,ensure_ascii=True))
