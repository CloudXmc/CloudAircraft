from pathlib import Path
import json,uuid
W=Path(__file__).parent;P=W/'CloudAircraft'
definitions=W/'aircraft-research/ImmersiveAircraft-1.21.1/common/src/main/resources/data/immersive_aircraft/aircraft'
for path in (P/'distribution/plugins/BetterModel/models').glob('*.bbmodel'):
    model=json.loads(path.read_text());name=path.stem[3:]
    boxes=json.loads((definitions/f'{name}.json').read_text())['boundingBoxes']
    if not boxes:boxes=[{'width':2,'height':2,'x':0,'y':1,'z':0}]
    for index,b in enumerate(boxes):
        width=b['width'];height=b['height'];x=b.get('x',0);y=b.get('y',0);z=b.get('z',0);uid=str(uuid.uuid4())
        # BetterModel 3.7.1 的原生 bounding_box 类型创建交互与伤害体，不生成可见物品。
        model['elements'].append({'name':f'body_hitbox_{index}','uuid':uid,'type':'bounding_box','from':[(x-width/2)*16,(y-height/2)*16,(z-width/2)*16],'to':[(x+width/2)*16,(y+height/2)*16,(z+width/2)*16]})
        model['outliner'].append(uid)
    path.write_text(json.dumps(model,separators=(',',':')))
print('original body bounding boxes imported for all seven types')
