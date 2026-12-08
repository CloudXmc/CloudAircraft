from pathlib import Path
import runpy, json, math, uuid, copy

scope=runpy.run_path(str(Path(__file__).with_name('prepare_aircraft_assets.py')))
globals().update({k:v for k,v in scope.items() if not k.startswith('__')})
VERSION='1.0.1'

def read_yml(path):return yaml.safe_load(path.read_text(encoding='utf8'))

config=read_yml(R/'config.yml')
for ident,typ in config['aircraft'].items():
    definition=json.loads((D/'aircraft'/f'{ident}.json').read_text())
    slots=definition['inventorySlots']
    typ['upgrade-slots']=sum(s['type']=='upgrade' for s in slots)
    typ['weapons']=sum(s['type']=='weapon' for s in slots)
    typ['banner-slots']=sum(s['type']=='banner' for s in slots)
    typ['booster']=any(s['type']=='booster' for s in slots)
    typ['cargo']=sum(s.get('rows',1)*s.get('cols',1) for s in slots if s['type']=='inventory')
    typ['weapon-mounts']=[{kind.lower():positions for kind,positions in group.items()} for group in definition.get('weaponMounts',[])]
comment_yaml(R/'config.yml',config)
messages=read_yml(R/'messages.yml')
messages.update({
    'upgrade-slots-full':'飞机的升级槽已满，请先拆下其他升级。',
    'weapon-slots-full':'飞机的武器槽已满，请先拆下其他武器。',
    'removed-upgrade':'已拆下升级部件并返还。',
    'upgrade-absent':'飞机没有安装这个部件。',
    'booster-unsupported':'该机型没有助推器槽。',
    'booster-empty':'助推需要背包中的烟花火箭。',
    'boosted':'已消耗一枚烟花火箭，助推持续 5 秒。',
    'banner-unsupported':'该机型没有旗帜槽。',
    'invalid-banner':'请手持一面旗帜。',
    'banner-set':'已安装旗帜；旧旗帜已返还。',
    'seat-switched':'已切换到座位 <seat>。',
    'seat-usage':'/aircraft seat [飞机UUID] <1–6>；1 为驾驶位。',
    'booster-usage':'/aircraft boost [飞机UUID]；消耗背包中一枚烟花火箭。',
    'destroyed':'飞机已损毁，货仓可在飞机菜单中领取。',
    'recovered':'已取回损毁飞机中的物品。',
    'recover-usage':'损毁后点击飞机列表中的飞机领取货仓和已安装部件。',
    'config-load-error':'配置加载失败，请检查配置文件后重新启动 CloudAircraft。',
    'store-corrupt':'飞机数据文件损坏，保留原文件并拒绝自动覆盖：',
    'store-write-error':'飞机数据写入失败：',
    'hud-basic':'<white><name>  <speed> km/h  油门 <throttle>%</white>',
    'hud-advanced':'<white><name>  <speed> km/h  高度 <altitude>  航向 <heading>°  油量 <percentage>%  耐久 <hp></white>',
    'hud-dials':'<white><name>  速度 <speed>  油门 <throttle>%  油量 <fuel>  耐久 <hp></white>',
    'controls':'W/S 调整油门，A/D 转向，鼠标控制方向，空格爬升，低头下降；Shift 下机；空手右键打开界面；/aircraft boost 使用烟花助推。',
    'usage':'/aircraft menu | catalog | manage | engine | cargo | fuel | upgrade | pack | seat | boost | banner | recover | trust | fire | leave',
})
comment_yaml(R/'messages.yml',messages)
menus=read_yml(R/'menus.yml')
menus['gui-prefix']='<white><font:cloudaircraft:gui>\ue000\ue001\ue002</font></white><black>'
menus['buttons']['upgrade']['lore']+=['左键安装，右键拆卸返还']
menus['buttons'].update({
 'booster':{'name':zh['immersive_aircraft.slot.booster'],'lore':['消耗背包中一枚烟花火箭','提供 5 秒助推']},
 'banner':{'name':zh['immersive_aircraft.slot.banner'],'lore':['手持旗帜后点击安装','再次安装时返还原旗帜']},
 'recover':{'name':'取回残骸','lore':['取回货仓、已安装部件与旗帜','损毁飞机不能重新放置']},
 'seat':{'name':'座位 <seat>','lore':['点击切换到此座位','座位 1 为驾驶位']},
})
menus['titles']['seats']='座位'
menus['upgrade-effects']['gyroscope']='限制俯仰变化速度，提高飞行稳定性'
menus['catalog-lore']=['<name>','座位：<seats>','点击查看配方']
menus['titles']['recipe']='合成'
comment_yaml(R/'menus.yml',menus)
plugin=read_yml(R/'plugin.yml');plugin['version']=VERSION
comment_yaml(R/'plugin.yml',plugin)
pack=read_yml(CE/'pack.yml');pack['version']=VERSION;comment_yaml(CE/'pack.yml',pack)
fontpath=namespace/'font/gui.json';font=json.loads(fontpath.read_text());font['providers'][0]['advances']['\ue002']=-169;fontpath.write_text(json.dumps(font))

def add(a,b):return [x+y for x,y in zip(a,b)]
def sub(a,b):return [x-y for x,y in zip(a,b)]
def cross(a,b):return [a[1]*b[2]-a[2]*b[1],a[2]*b[0]-a[0]*b[2],a[0]*b[1]-a[1]*b[0]]
def norm(a):return sum(x*x for x in a)

def clean(model):
    removed=0
    for element in model['elements']:
        faces=element.get('faces',{})
        for key,face in list(faces.items()):
            tex=face.get('texture')
            if isinstance(tex,bool):face['texture']=None
            if element.get('type')!='mesh':continue
            verts=list(dict.fromkeys(face['vertices']))
            pts=[element['vertices'][v] for v in verts]
            normal=[0,0,0]
            for i in range(1,len(pts)-1):
                n=cross(sub(pts[i],pts[0]),sub(pts[i+1],pts[0]))
                if norm(n)>norm(normal):normal=n
            if norm(normal)<1e-12 or face.get('texture') is None:
                del faces[key];removed+=1;continue
            # Blockbench 的顶点列表可以无序；按平面角排序，避免蝴蝶四边形在 MeshShape 中被当作退化面。
            axis=max(range(3),key=lambda i:abs(normal[i]));u=(axis+1)%3;v=(axis+2)%3
            center=[sum(p[i] for p in pts)/len(pts) for i in range(3)]
            order=sorted(verts,key=lambda k:math.atan2(element['vertices'][k][v]-center[v],element['vertices'][k][u]-center[u]))
            if normal[axis]<0:order.reverse()
            face['vertices']=order
    return removed

report={}
for ident,typ in config['aircraft'].items():
    path=BM/f'ca_{ident}.bbmodel';model=json.loads(path.read_text())
    # 替换初版在原点的附加武器：每个原模组武器槽分别保留各挂点位置。
    existing={g['uuid'] for root in model['outliner'] if isinstance(root,dict) and root['name'].startswith('weapon_') for g in walk([root])}
    def leaves(nodes):
        for n in nodes:
            if isinstance(n,str):yield n
            elif isinstance(n,dict):yield from leaves(n.get('children',[]))
    weaponroots=[g for g in model['outliner'] if isinstance(g,dict) and g['name'].startswith('weapon_')]
    remove=set(leaves(weaponroots));model['elements']=[e for e in model['elements'] if e['uuid'] not in remove]
    model['outliner']=[g for g in model['outliner'] if g not in weaponroots]
    for index,group in enumerate(typ['weapon-mounts']):
        if index>=typ['weapons']:break
        for weapon,kind in [('heavy_crossbow','front'),('rotary_cannon','rotating'),('bomb_bay','drop')]:
            roots=[]
            for mountindex,pos in enumerate(group.get(kind,[])):
                addon=json.loads((objects/f'{weapon}.bbmodel').read_text());texture_sources(addon)
                offset=len(model['textures']);model['textures'].extend(addon['textures'])
                mapping={v:str(uuid.uuid4()) for v in [e['uuid'] for e in addon['elements']]+[g['uuid'] for g in walk(addon['outliner'])]}
                def remap(o):
                    if isinstance(o,str):return mapping.get(o,o)
                    if isinstance(o,list):return [remap(x) for x in o]
                    if isinstance(o,dict):return {k:remap(v) for k,v in o.items()}
                    return o
                addon=remap(addon);position=[pos.get(k,0)*16 for k in 'xyz']
                for e in addon['elements']:
                    for key in ('from','to','origin'):
                        if key in e:e[key]=add(e[key],position)
                    # mesh vertices 局部于 origin，无需重复平移。
                    for face in e.get('faces',{}).values():
                        if type(face.get('texture')) is int:face['texture']+=offset
                for g in walk(addon['outliner']):
                    g['origin']=add(g.get('origin',[0,0,0]),position)
                    g['name']=f'w{index}_{weapon}_{mountindex}_'+g['name']
                model['elements'].extend(addon['elements'])
                roots.append({'name':f'w{index}_{weapon}_mount{mountindex}','uuid':str(uuid.uuid4()),'origin':position,'rotation':[pos.get('pitch',0),pos.get('yaw',0),pos.get('roll',0)],'children':addon['outliner']})
            model['outliner'].append({'name':f'weapon_{weapon}_{index}','uuid':str(uuid.uuid4()),'origin':[0,0,0],'rotation':[0,0,0],'children':roots})
    report[ident]={'removed_degenerate_or_untextured_faces':clean(model),'upgrade_slots':typ['upgrade-slots'],'weapon_slots':typ['weapons'],'cargo':typ['cargo']}
    path.write_text(json.dumps(model,separators=(',',':')))
(P/'model-conversion-report.json').write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding='utf8')
print(json.dumps(report))
