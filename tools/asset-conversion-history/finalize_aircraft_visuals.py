from pathlib import Path
import json,uuid,sys
P=Path(__file__).parent/'CloudAircraft';BM=P/'distribution/plugins/BetterModel/models'
for path in BM.glob('*.bbmodel'):
 m=json.loads(path.read_text()); elements={e['uuid']:e for e in m['elements']}
 def process(nodes):
  out=[]
  for n in nodes:
   if isinstance(n,dict):n['children']=process(n.get('children',[]));out.append(n);continue
   e=elements.get(n,{})
   name=e.get('name','')
   if 'uncolored' not in name and 'colored' in name:
    out.append({'name':'dye_'+name,'uuid':str(uuid.uuid4()),'origin':e.get('origin',[0,0,0]),'rotation':[0,0,0],'children':[n]})
   elif name=='banner_0':
    # 原版旗帜层没有固定贴图，改用原版客户端的旗帜物品渲染，保留旗帜图案。
    e.clear();e.update({'uuid':n,'name':'banner_placeholder','type':'cube','from':[-.5,0,-.5],'to':[.5,1,.5],'origin':[0,0,0],'rotation':[0,0,0],'faces':{face:{'uv':[0,0,1,1],'texture':0}for face in ['north','south','east','west','up','down']}})
    out.append({'name':'banner_slot','uuid':str(uuid.uuid4()),'origin':[0,16,-16],'rotation':[0,0,0],'children':[n]})
   else:out.append(n)
  return out
 m['outliner']=process(m['outliner']);path.write_text(json.dumps(m,separators=(',',':')))
print('split dye layers and native banner display bones')
