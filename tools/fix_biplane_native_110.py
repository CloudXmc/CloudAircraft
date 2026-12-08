"""双翼机的原97面均为轴向矩形；恢复原UV原生方块，避免逐面旋转/重烘焙。"""
from pathlib import Path
import copy,json,uuid,zipfile,itertools
import numpy as np

ROOT=Path(__file__).resolve().parent.parent
P=ROOT;TARGET=P/'distribution/plugins/BetterModel/models/ca_biplane.bbmodel'
with zipfile.ZipFile(ROOT/'tools/baseline-models-1.0.8.zip')as z:
 model=json.loads(z.read('CloudAircraft-1.0.8/distribution/plugins/BetterModel/models/ca_biplane.bbmodel'))
def uid(value):return str(uuid.uuid5(uuid.NAMESPACE_URL,'cloudaircraft:native110:'+value))
SIDES={0:('west','east'),1:('down','up'),2:('north','south')}
def corners(side,lo,hi):
 x0,y0,z0=lo;x1,y1,z1=hi
 return {
  'north':[[x1,y1,z0],[x0,y1,z0],[x0,y0,z0],[x1,y0,z0]],
  'south':[[x0,y1,z1],[x1,y1,z1],[x1,y0,z1],[x0,y0,z1]],
  'east':[[x1,y1,z1],[x1,y1,z0],[x1,y0,z0],[x1,y0,z1]],
  'west':[[x0,y1,z0],[x0,y1,z1],[x0,y0,z1],[x0,y0,z0]],
  'up':[[x0,y1,z0],[x1,y1,z0],[x1,y1,z1],[x0,y1,z1]],
  'down':[[x0,y0,z1],[x1,y0,z1],[x1,y0,z0],[x0,y0,z0]]}[side]
def signature(lo,hi):return tuple(round(float(v),6)for v in [*lo,*hi])
report={'source_faces':0,'native_cubes':0,'closed_cubes':0,'remaining_planes':0,'represented_source_faces':0,'max_uv_error':0,'atlas_baking':False,'surface_cube_rotations':0}
replacement={};elements=[]
for element in model['elements']:
 if element['type']!='mesh':elements.append(element);continue
 faces={};by_bounds={}
 for key,face in element['faces'].items():
  points=np.array([element['vertices'][v]for v in face['vertices']],float)
  lo=points.min(0);hi=points.max(0);axis=int(np.argmin(hi-lo))
  assert len(points)==4 and sorted(len(set(points[:,i]))for i in range(3))==[1,2,2]
  n=np.cross(points[1]-points[0],points[2]-points[0]);side=SIDES[axis][int(n[axis]>0)]
  faces[key]={'face':face,'points':points,'lo':lo,'hi':hi,'axis':axis,'side':side}
  by_bounds.setdefault(signature(lo,hi),[]).append(key)
 report['source_faces']+=len(faces)
 used=set();children=[]
 def mapped(source,side,lo,hi):
  # 点对点保留上游UV；允许90度旋转和镜像，不经过栅格化采样。
  axis=source['axis'];coords=[i for i in range(3)if i!=axis]
  lookup={tuple(p[coords]):source['face']['uv'][v]for p,v in zip(source['points'],source['face']['vertices'])}
  wanted=np.array([lookup[tuple(np.array(p)[coords])]for p in corners(side,lo,hi)],float)
  uvmin=wanted.min(0);uvmax=wanted.max(0)
  for flip_u,flip_v,rotation in itertools.product([False,True],[False,True],range(4)):
   u0,u1=(uvmax[0],uvmin[0])if flip_u else(uvmin[0],uvmax[0])
   v0,v1=(uvmax[1],uvmin[1])if flip_v else(uvmin[1],uvmax[1])
   actual=np.roll(np.array([[u0,v0],[u1,v0],[u1,v1],[u0,v1]]),rotation,axis=0)
   error=float(np.max(np.abs(actual-wanted)))
   if error<1e-7:
    result={'uv':[float(u0),float(v0),float(u1),float(v1)],'texture':source['face']['texture']}
    if rotation:result['rotation']=rotation*90
    report['max_uv_error']=max(report['max_uv_error'],error)
    return result
  raise ValueError(('UV not a native rectangle',element['name'],source))
 def append_cube(lo,hi,assigned,source_keys):
  index=len(children);origin=np.array(element.get('origin',[0,0,0]),float)
  sides={side:{'uv':[0,0,0,0],'texture':None}for side in ['north','south','east','west','up','down']}
  for side,source_key in assigned.items():sides[side]=mapped(faces[source_key],side,lo,hi)
  cube={'uuid':uid(element['uuid']+str(index)),'name':element['name']+'_native_'+str(index),'type':'cube','from':(lo+origin).tolist(),'to':(hi+origin).tolist(),'origin':origin.tolist(),'rotation':[0,0,0],'faces':sides,'visibility':True,'export':True}
  elements.append(cube);children.append(cube['uuid']);used.update(source_keys)
  report['represented_source_faces']+=len(source_keys);report['native_cubes']+=1
 candidates={}
 for ka,a in faces.items():
  axis=a['axis'];coords=[i for i in range(3)if i!=axis]
  for kb,b in faces.items():
   if ka==kb or b['axis']!=axis or not np.array_equal(a['lo'][coords],b['lo'][coords])or not np.array_equal(a['hi'][coords],b['hi'][coords]):continue
   lo=np.minimum(a['lo'],b['lo']);hi=np.maximum(a['hi'],b['hi'])
   if np.any(hi-lo<=1e-7):continue
   matches={}
   for ax in range(3):
    for high,side in enumerate(SIDES[ax]):
     low=lo.copy();highs=hi.copy();low[ax]=highs[ax]=hi[ax]if high else lo[ax]
     keys=by_bounds.get(signature(low,highs),[])
     if not keys:break
     matches[side]=keys[0]
   if len(matches)==6 and len(set(matches.values()))==6:candidates[signature(lo,hi)]=(lo,hi,matches)
 for lo,hi,matches in sorted(candidates.values(),key=lambda c:float(np.prod(c[1]-c[0]))):
  if used.intersection(matches.values()):continue
  append_cube(lo,hi,matches,set(matches.values()));report['closed_cubes']+=1
 for key,source in faces.items():
  if key in used:continue
  same=[k for k in by_bounds[signature(source['lo'],source['hi'])]if k not in used]
  assert len(same)<=2
  lo=source['lo'].copy();hi=source['hi'].copy();axis=source['axis']
  lo[axis]-=1/64;hi[axis]+=1/64
  assigned={source['side']:key}
  other=next(side for side in SIDES[axis]if side!=source['side'])
  assigned[other]=same[1]if len(same)>1 else key
  append_cube(lo,hi,assigned,set(same));report['remaining_planes']+=1
 assert len(used)==len(faces)
 replacement[element['uuid']]={'uuid':element['uuid'],'name':'native_'+element['name']+'_'+element['uuid'][:8],'origin':element.get('origin',[0,0,0]),'rotation':element.get('rotation',[0,0,0]),'children':children,'visibility':True,'export':True}
def replace(nodes):
 return [copy.deepcopy(replacement[n])if isinstance(n,str)and n in replacement else{**n,'children':replace(n.get('children',[]))}if isinstance(n,dict)else n for n in nodes]
model['outliner']=replace(model['outliner']);model['elements']=elements
assert report['source_faces']==report['represented_source_faces']==97
assert not any(e['type']!='cube'for e in elements)
TARGET.write_text(json.dumps(model,ensure_ascii=False,separators=(',',':')),encoding='utf-8')
(P/'BIPLANE_AUDIT_1.0.10.json').write_text(json.dumps(report,indent=2),encoding='utf-8')
print(json.dumps(report))
