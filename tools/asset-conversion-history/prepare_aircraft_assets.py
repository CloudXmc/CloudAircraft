from pathlib import Path
import json,sys,shutil,base64,uuid,copy,re
from PIL import Image
W=Path(__file__).resolve().parent;P=W/'CloudAircraft';R=P/'src/main/resources';B=W/'aircraft-research/ImmersiveAircraft-1.21.1/common/src/main/resources'
sys.path.insert(0,str(W/'yamlcheck'));import yaml
T=B/'assets/immersive_aircraft';D=B/'data/immersive_aircraft';OUT=P/'distribution';CE=OUT/'plugins/CraftEngine/resources/cloudaircraft';BM=OUT/'plugins/BetterModel/models'
zh=json.loads((T/'lang/zh_cn.json').read_text(encoding='utf8'))
def label(id):return zh.get('item.immersive_aircraft.'+id,id)
def comment_yaml(path,data):
 text=yaml.safe_dump(data,allow_unicode=True,sort_keys=False,width=180)
 descriptions={'aircraft':'机型定义；键必须与 CraftEngine 物品标识对应。','name':'沿用 Immersive Aircraft 简体中文翻译。','model':'BetterModel 模型名；对应 models 下的 .bbmodel 文件名。','hover':'true 允许垂直悬停；false 使用固定翼升力。','seats':'座位数，整数 1–6；改动后须同步模型座位骨骼。','cargo':'货仓堆叠槽数，整数 0–54。','speed':'基础最大速度，方块/tick，范围 0.1–1.5；1 方块/tick 约 72 km/h。','acceleration':'每 tick 加速度，范围 0.001–0.05。','turn':'每 tick 基础转向角度，范围 0.1–6 度。','climb':'最大垂直速度，范围 0.05–0.8 方块/tick。','fuel':'基础燃料容量，范围 1–100000。','burn':'每 tick 基础燃料消耗，范围 0–10。','health':'基础机体耐久，范围 1–10000。','radius':'碰撞检测水平半径，范围 0.4–12 方块。','weapons':'支持的武器挂载数量，整数 0–6。','enabled':'true 启用，false 关闭。','pvp':'是否允许机载武器伤害玩家，true/false。','block-damage':'炸弹是否破坏方块，true/false。','server':'服务器最多活动飞机数，范围 1–1000。','player':'单玩家拥有上限，范围 1–100。','ceiling':'飞行高度上限，范围 32–1024，且不超过世界高度。','autosave-ticks':'活动飞机自动保存间隔，整数 20–1200 tick；存取事务另外即时保存。','disabled-worlds':'禁用世界名称列表；空列表表示允许所有世界。','fuel-values':'原版燃料材质到单个燃料值的映射；值须为非负整数。','namespace':'资源包命名空间，固定 cloudaircraft。','material':'原版物品载体，小写原版材质名。','item_name':'物品名称，直接沿用模组译名；<!i> 取消斜体。','lore':'沿用原模组简介或操作说明；MiniMessage 文本列表。','models':'模型列表；顺序依载体类型由 CraftEngine 定义。','model':'外部模型路径或 BetterModel 模型名。','type':'资源定义类型；配方使用 shaped/shapeless。','ingredients':'配方原料映射或列表；命名空间替换为 cloudaircraft。','pattern':'有序配方，最多 3 行，每行最多 3 个字符，空格代表空槽。','result':'配方产物定义。','count':'产物数量，正整数 1–64。','id':'完整命名空间标识。','source':'分类成员来源。','list':'分类成员列表。','icon':'分类图标物品标识。','priority':'分类排序整数，较小者靠前。','enable':'true 启用资源包。','version':'资源包版本。','author':'作者/移植维护者署名。','prefix':'消息前缀；留空可隐藏。','gui-prefix':'原模组背包贴图的字体背景；关闭时设为空字符串。'}
 lines=[]
 for line in text.splitlines():
  stripped=line.strip()
  if ':' in stripped and not stripped.startswith('-'):
   key=stripped.split(':',1)[0];desc=descriptions.get(key,'本项对应 '+key+'；文本支持 MiniMessage 和 <变量>，数值按所属分区说明设置。')
   lines.append(' '*(len(line)-len(line.lstrip()))+'# '+desc)
  lines.append(line)
 path.parent.mkdir(parents=True,exist_ok=True);path.write_text('\n'.join(lines)+'\n',encoding='utf8')

types={}
defaults={'biplane':(False,1,16,.8,.012,2.3,.32,1600,.13,100,3.6,1),'airship':(True,2,18,.38,.006,1.8,.22,2200,.15,160,2,1),'cargo_airship':(True,2,54,.3,.005,1.4,.18,3200,.2,220,2.5,1),'gyrodyne':(True,2,9,.42,.008,2.5,.24,1,0,80,1.5,0),'quadrocopter':(True,1,9,.45,.01,3,.3,1400,.12,90,1.8,1),'bamboo_hopper':(False,3,27,.65,.009,1.8,.25,2200,.14,160,3,2),'warship':(True,4,54,.28,.004,1,.16,5000,.25,400,5,6)}
for id,values in defaults.items():
 types[id]=dict(zip(('hover','seats','cargo','speed','acceleration','turn','climb','fuel','burn','health','radius','weapons'),values));types[id]={'name':label(id),'model':'ca_'+id,**types[id]}
comment_yaml(R/'config.yml',{'limits':{'server':100,'player':8},'flight':{'ceiling':300},'combat':{'enabled':True,'pvp':False,'block-damage':False},'autosave-ticks':100,'disabled-worlds':[],'fuel-values':{'coal':160,'charcoal':160,'coal_block':1600,'blaze_rod':240,'dried_kelp_block':200,'oak_planks':30},'aircraft':types})

messages={
 'prefix':'<gray>[沉浸式飞机] </gray>','enabled':'CloudAircraft 已启用，飞机数据正在异步恢复。','dependency-missing':'缺少依赖 <dependency>，请安装后重新启动。','storage-fatal':'飞机数据库加载失败，已停止飞机操作；请检查损坏数据文件与服务器日志。','storage-error':'<red>数据保存失败，操作未完成，请检查磁盘与日志。</red>','not-ready':'飞机数据仍在加载或系统已停止。','no-permission':'你没有执行此操作的权限。','player-only':'此操作只能由玩家执行。','location-blocked':zh['immersive_aircraft.tooltip.no_space'],'model-missing':'飞机模型尚未加载：<model>。请检查 BetterModel。','limit':'已达到飞机数量上限。','token-used':'这架飞机已被放置、损毁或不属于你。','busy':'飞机正在处理另一项操作，请稍候。','changed':'物品或位置已改变，请重试。','placed':'已组装<name>。','model-load-error':'飞机模型加载失败：','not-active':'这架飞机当前未放置。','too-far':'请靠近飞机后操作。','not-owner':'只有机主可以执行此操作。','locked':'飞机已上锁，你不在信任名单中。','already-riding':'你已乘坐其他载具。','seats-full':'没有可用座位。','seat-not-ready':'座位尚未就绪，请稍后重试。','controls':'W/S 调整油门，A/D 转向，鼠标控制方向，空格爬升，低头下降，Shift 下机；空手右键打开飞机界面。','pilot-only':'此操作仅限驾驶员或机主。','no-fuel':zh['immersive_aircraft.fuel.none'],'engine-on':'发动机已启动。','engine-off':'发动机已关闭。','land-empty':'请先停稳并让全部乘客下机。','land-first':'请先降落停稳。','inventory-full':'背包空间不足。','item-missing':'CraftEngine 飞机资源尚未加载。','packed':'飞机已回收，燃料、升级和货仓保留。','invalid-fuel':'请选择背包中的煤、木炭等原版燃料。','fuel-full':'燃料已满。','refueled':'已添加燃料。','upgrade-max':'已达到该升级的上限。','weapon-unsupported':'该机型没有武器挂载点。','missing-component':'需要升级部件：<name>。','upgraded':'已安装飞机升级。','health-full':'飞机耐久已满。','repair-cost':'维修需要铁锭。','repaired':'已修复！','lock-on':'飞机已上锁。','lock-off':'飞机已向其他玩家开放。','trust-full':'信任名单最多 32 人。','trust-changed':'信任名单已更新。','invalid-dye':'请选择背包中的染料。','dyed':'已更改飞机颜色。','cargo-full':'货仓已满。','cargo-deposited':'已存入货仓。','cargo-withdrawn':'已从货仓取出。','combat-disabled':'机载武器已禁用或你没有使用权限。','board-first':'请先登机。','weapon-missing':'飞机尚未安装该武器。','no-ammo':zh['immersive_aircraft.out_of_ammo']+' 需要<ammo>。','craft-single':'飞机请逐个左键合成，不能批量或快捷合成。','craft-packed':'不能把已有身份的飞机用作合成材料，请使用零件配方。','reloaded':'配置与语言已重载；已放置飞机保留当前机型参数，回收再放置后更新。','config-error':'配置存在错误，请检查日志和 YAML 格式。','give-usage':'/aircraft give <在线玩家> <物品标识>','player-offline':'玩家不在线。','received':'已获得飞机或部件。','select-plane':'请从飞机列表选择，或在指令后填写完整飞机 UUID。','fire-usage':'/aircraft fire [飞机UUID] <heavy_crossbow|rotary_cannon|bomb_bay>','trust-usage':'/aircraft trust 或 untrust [飞机UUID] <在线玩家>','usage':'/aircraft menu | catalog | manage | engine | cargo | fuel | upgrade | pack | trust | fire | leave','hud':'<white><name>  <speed> km/h  油门 <throttle>%  燃料 <fuel>  耐久 <hp></white>','hud-advanced':'<white>高度 <altitude>  航向 <heading>°  燃料 <percentage>%</white>'}
comment_yaml(R/'messages.yml',messages)

buttons={}
def button(id,name,*lore):buttons[id]={'name':name,'lore':list(lore)}
button('filler',' ',' ');button('hangar-info','沉浸式飞机','飞机：<count>');button('catalog','合成','查看飞机与部件');button('help','操作说明','查看驾驶操作');button('recipe-help','合成配方','飞机、部件沿用原模组配方。','货运飞船使用零件配方，避免吞掉已保存飞机。','配方可在 CraftEngine 浏览器中查看。')
button('status','<name>','燃料：<fuel>','耐久：<hp>','<lock>','<world>  <x>, <z>')
button('engine','发动机','启动 / 关闭发动机');button('fuel',zh['immersive_aircraft.slot.boiler'],'燃料：<fuel>','点击选择燃料');button('cargo','物品栏','查看机载物品栏');button('upgrades',zh['immersive_aircraft.slot.upgrade'],'安装飞机升级');button('board','座位','登上空闲座位');button('lock','锁定','<lock>','切换其他玩家登机权限');button('repair','修复','使用背包中的铁锭维修');button('pack','回收飞机','保存燃料、装备和物品栏');button('weapons',zh['immersive_aircraft.slot.weapon'],'安装武器后可使用');button('dye',zh['immersive_aircraft.slot.dye'],'更改飞机颜色');button('trust','乘客','使用 /aircraft trust <飞机UUID> <玩家>','将玩家加入信任名单');button('empty-cargo','空槽','点击背包物品存入');button('cargo-info','物品栏','点击物品取出，点击背包物品存入','存取前请降落停稳');button('upgrade','<upgrade>','等级：<level>','<effect>','点击安装背包中的对应部件');button('crossbow',label('heavy_crossbow'),zh['item.immersive_aircraft.heavy_crossbow.description']);button('cannon',label('rotary_cannon'),zh['item.immersive_aircraft.rotary_cannon.description']);button('bomb',label('bomb_bay'),zh['item.immersive_aircraft.bomb_bay.description']);button('confirm','回收','需要停稳且全部乘客下机');button('cancel','取消');button('previous','上一页');button('next','下一页');button('back','返回');button('close','关闭');button('fuel-help',zh['immersive_aircraft.slot.boiler'],'点击背包中的燃料添加','每次添加一个');button('dye-help',zh['immersive_aircraft.slot.dye'],'点击背包中的染料使用');button('controls','操作说明','W/S：增加 / 减少油门','A/D：转向；鼠标：控制方向','空格：爬升；低头：下降','Shift：下机','空手右键：打开飞机界面','手持箭 / 火药 / TNT 右键：使用对应武器')
effects={'enhanced_propeller':'提高加速度，每级 12%','eco_engine':'降低燃料消耗','nether_engine':'提高最大速度，每级 12%','steel_boiler':'增加燃料容量，每级 30%','industrial_gears':'提高加速度，每级 12%','sturdy_pipes':'降低燃料消耗','gyroscope':'抑制俯仰变化，提高稳定性','gyroscope_hud':zh['immersive_aircraft.upgrade.hud'],'gyroscope_dials':zh['immersive_aircraft.upgrade.dials'],'hull_reinforcement':'提高机体抗伤害能力','improved_landing_gear':'降低碰撞损伤','heavy_crossbow':zh['item.immersive_aircraft.heavy_crossbow.description'],'rotary_cannon':zh['item.immersive_aircraft.rotary_cannon.description'],'bomb_bay':zh['item.immersive_aircraft.bomb_bay.description']}
comment_yaml(R/'menus.yml',{'gui-prefix':'<font:cloudaircraft:gui>\ue000\ue001\ue002</font>','titles':{'hangar':'沉浸式飞机','catalog':'合成','help':'操作说明','manage':'<name>','cargo':'物品栏','upgrades':zh['immersive_aircraft.slot.upgrade'],'weapons':zh['immersive_aircraft.slot.weapon'],'confirm-pack':'回收飞机','fuel':zh['immersive_aircraft.slot.boiler'],'dye':zh['immersive_aircraft.slot.dye']},'states':{'locked':'已锁定','public':'允许登机','ACTIVE':'已放置','ITEM':'已回收','DESTROYED':'已损毁'},'buttons':buttons,'plane-lore':['<state>','燃料：<fuel>  耐久：<hp>','<world>  <x>, <z>','点击查看飞机'],'catalog-lore':['<name>','座位：<seats>','在工作台使用零件合成'],'upgrade-names':{id:label(id) for id in effects},'upgrade-effects':effects,'ammo':{'ARROW':'箭','GUNPOWDER':'火药','TNT':'TNT'}})

plugin={'name':'CloudAircraft','version':'1.0.0','main':'com.cloudxmc.cloudaircraft.CloudAircraftPlugin','api-version':'1.21.11','folia-supported':True,'author':'xWtree','website':'https://github.com/CloudXmc','description':'Immersive Aircraft 服务端玩法移植，BetterModel 与 CraftEngine 联动。','depend':['BetterModel','CraftEngine'],'softdepend':['Vault','PlaceholderAPI'],'libraries':['com.google.code.gson:gson:2.11.0','net.kyori:adventure-text-minimessage:4.26.1'],'commands':{'aircraft':{'description':'飞机管理','usage':'/aircraft help','aliases':['plane','ca'],'permission':'cloudaircraft.use'}},'permissions':{'cloudaircraft.use':{'description':'使用飞机和菜单','default':True},'cloudaircraft.combat':{'description':'使用机载武器','default':'op'},'cloudaircraft.admin':{'description':'给予飞机物品与重载配置','default':'op'}}}
comment_yaml(R/'plugin.yml',plugin)

# 原模组物品图标与配方迁移。保留名称/叙事文本，不另行添加渐变或新译名。
assets=CE/'resourcepack/assets';namespace=assets/'cloudaircraft';allitems={};recipes={}
for recipefile in sorted((D/'recipe').glob('*.json')):
 recipe=json.loads(recipefile.read_text(encoding='utf8'));id=recipefile.stem;modelpath=T/'models/item'/f'{id}.json'
 if not modelpath.exists():continue
 model=json.loads(modelpath.read_text(encoding='utf8'))
 def relocate(obj):
  if isinstance(obj,dict):return {k:relocate(v) for k,v in obj.items()}
  if isinstance(obj,list):return [relocate(v) for v in obj]
  if isinstance(obj,str):return obj.replace('immersive_aircraft:','cloudaircraft:')
  return obj
 model=relocate(model)
 dest=namespace/'models/item'/f'{id}.json';dest.parent.mkdir(parents=True,exist_ok=True);dest.write_text(json.dumps(model),encoding='utf8')
 data={'item_name':'<!i>'+label(id)}
 description=zh.get('item.immersive_aircraft.'+id+'.description')
 if description:data['lore']=['<!i><gray>'+description]
 allitems['cloudaircraft:'+id]={'material':'spyglass' if id=='telescope' else 'paper','data':data,'model':f'cloudaircraft:item/{id}'}
 def ingredient(v):
  if isinstance(v,list):return [ingredient(x) for x in v]
  if isinstance(v,str):return relocate(v)
  if 'tag' in v:return '#'+v['tag']
  return relocate(v['item'])
 def flatten(v):
  out=[]
  for x in v:
   out.extend(flatten(x) if isinstance(x,list) else [x])
  return out
 if recipe['type']=='minecraft:crafting_shaped':
  parsed={'type':'shaped','pattern':recipe['pattern'],'ingredients':{k:flatten([ingredient(v)]) for k,v in recipe['key'].items()}}
  # 避免将带身份/货仓的已组装飞艇作为原料；替换为机身与风帆零件。
  if id=='cargo_airship':parsed={'type':'shaped','pattern':['CSC','CHC',' E '],'ingredients':{'C':['minecraft:chest'],'S':['cloudaircraft:sail'],'H':['cloudaircraft:hull'],'E':['cloudaircraft:engine']}}
 elif recipe['type']=='minecraft:crafting_shapeless':parsed={'type':'shapeless','ingredients':flatten([ingredient(v) for v in recipe['ingredients']])}
 else:raise ValueError(recipe['type'])
 parsed['result']={'id':'cloudaircraft:'+id,'count':recipe['result'].get('count',1)};recipes['cloudaircraft:'+id]=parsed
for source in (T/'textures/item').glob('*.png'):
 target=namespace/'textures/item'/source.name;target.parent.mkdir(parents=True,exist_ok=True);shutil.copy2(source,target)
for lang in (T/'lang').glob('*.json'):
 translation=json.loads(lang.read_text(encoding='utf8'));out={k.replace('immersive_aircraft','cloudaircraft'):v for k,v in translation.items()}
 target=namespace/'lang'/lang.name;target.parent.mkdir(parents=True,exist_ok=True);target.write_text(json.dumps(out,ensure_ascii=False),encoding='utf8')
comment_yaml(CE/'configuration/items.yml',{'items':allitems});comment_yaml(CE/'configuration/recipes.yml',{'recipes':recipes});comment_yaml(CE/'pack.yml',{'enable':True,'namespace':'cloudaircraft','author':'xWtree / Luke100000','version':'1.0.0'})
upgrades=json.loads((D/'tags/item/upgrades.json').read_text(encoding='utf8'))['values'];weapons=json.loads((D/'tags/item/weapons.json').read_text(encoding='utf8'))['values']
categories={}
for i,(id,name,members) in enumerate([('aircraft','沉浸式飞机',['cloudaircraft:'+x for x in types]),('upgrades','飞机升级',[v.replace('immersive_aircraft:','cloudaircraft:') for v in upgrades]),('weapons','飞机武器',[v.replace('immersive_aircraft:','cloudaircraft:') for v in weapons]),('parts','飞机零件',[v for v in allitems if v.split(':')[1] in ('hull','engine','sail','propeller','boiler')])]):
 members=[m for m in members if m in allitems];categories['cloudaircraft:'+id]={'name':name,'icon':members[0],'priority':i,'source':{'type':'list','list':members}}
comment_yaml(CE/'configuration/categories.yml',{'categories':categories})

# 原模组 GUI 图集重新拼装为原版六行容器尺寸，字体背景保持原图的灰色界面。
atlas=Image.open(T/'textures/gui/container/inventory.png').convert('RGBA');gui=atlas.crop((0,0,176,222))
slot=atlas.crop((284,0,302,18))
for row in range(6):
 for col in range(9):gui.alpha_composite(slot,(7+18*col,17+18*row))
target=namespace/'textures/gui/inventory.png';target.parent.mkdir(parents=True,exist_ok=True);gui.save(target)
font={'providers':[{'type':'space','advances':{'\ue000':-8,'\ue002':-177}},{'type':'bitmap','file':'cloudaircraft:gui/inventory.png','height':222,'ascent':13,'chars':['\ue001']}]}
(namespace/'font').mkdir(parents=True,exist_ok=True);(namespace/'font/gui.json').write_text(json.dumps(font),encoding='utf8')

# BetterModel 支持自由网格；补齐嵌入贴图、明确座位，移除原模组专有 Molang 变量并改为标准动画。
objects=T/'objects';BM.mkdir(parents=True,exist_ok=True)
def texture_sources(model):
 for t in model.get('textures',[]):
  if not t.get('source','').startswith('data:image/'):
   paths=[p for p in (T/'textures').rglob(t['name'])]
   if not paths:raise ValueError(t['name'])
   t['source']='data:image/png;base64,'+base64.b64encode(paths[0].read_bytes()).decode()
  t['uuid']=t.get('uuid',str(uuid.uuid4()));t['render_mode']='default'
def walk(nodes):
 for n in nodes:
  if isinstance(n,dict):yield n;yield from walk(n.get('children',[]))
def keys(axis,angle):
 return [{'channel':'rotation','data_points':[{a:str(angle if a==axis else 0) for a in 'xyz'}],'uuid':str(uuid.uuid4()),'time':0,'interpolation':'linear'}]
def animation(name,animators,length=1):return {'uuid':str(uuid.uuid4()),'name':name,'loop':'loop','override':False,'length':length,'snapping':20,'animators':animators}
for id,t in types.items():
 model=json.loads((objects/(id+'.bbmodel')).read_text(encoding='utf8'));texture_sources(model)
 oldanim=copy.deepcopy(model.get('animations',[]));groups=list(walk(model['outliner']));engine={}
 for a in oldanim:
  for uid,anim in a.get('animators',{}).items():
   for k in anim.get('keyframes',[]):
    dp=k.get('data_points',[{}])[0]
    rotor=[axis for axis in 'xyz' if 'engine_rotation' in str(dp.get(axis,''))]
    if rotor:
     axis=rotor[0];sign=-1 if str(dp[axis]).lstrip().startswith('-') else 1
     frames=[]
     for step in range(5):
      f=keys(axis,sign*90*step)[0];f['time']=step*.125;frames.append(f)
     engine[uid]={'name':anim['name'],'type':'bone','keyframes':frames}
 model['animations']=[animation('engine',engine,.5)]
 rootuid=str(uuid.uuid4());model['outliner']=[{'name':'airframe','origin':[0,0,0],'rotation':[0,0,0],'uuid':rootuid,'export':True,'visibility':True,'children':model['outliner']}]
 for name,angle in [('turn_left',-12),('turn_right',12),('pitch_up',-12),('pitch_down',12)]:
  mapping={}
  if name.startswith('turn'):mapping[rootuid]={'name':'airframe','type':'bone','keyframes':keys('z',angle)}
  for g in groups:
   if ('rudder' in g['name'] and name.startswith('turn')) or ('elevator' in g['name'] and name.startswith('pitch')):mapping[g['uuid']]={'name':g['name'],'type':'bone','keyframes':keys('y' if name.startswith('turn') else 'x',angle)}
  model['animations'].append(animation(name,mapping))
 definition=json.loads((D/'aircraft'/f'{id}.json').read_text(encoding='utf8'));positions=max(definition['passengerPositions'],key=len)
 assert len(positions)==t['seats'],(id,positions)
 for i,pos in enumerate(positions):
  uid=str(uuid.uuid4());bone=str(uuid.uuid4());x,y,z=pos['x']*16,pos['y']*16,pos['z']*16
  cube={'name':'seat_box','uuid':uid,'type':'cube','from':[x-2,y,z-2],'to':[x+2,y+2,z+2],'origin':[x,y,z],'rotation':[0,0,0],'faces':{face:{'uv':[0,0,0,0],'texture':None} for face in ['north','south','east','west','up','down']},'export':True,'visibility':True}
  model['elements'].append(cube);model['outliner'].append({'name':'sp_seat'+str(i),'uuid':bone,'origin':[x,y,z],'rotation':[0,0,0],'export':True,'visibility':True,'children':[uid]})
 # 武器外观随安装显示；原文件单独合并以保留原模组枪炮造型。
 if t['weapons']:
  for weapon in ('heavy_crossbow','rotary_cannon','bomb_bay'):
   addon=json.loads((objects/(weapon+'.bbmodel')).read_text(encoding='utf8'));texture_sources(addon);offset=len(model['textures']);model['textures'].extend(addon['textures'])
   for e in addon['elements']:
    for face in e.get('faces',{}).values():
     if isinstance(face.get('texture'),int):face['texture']+=offset
    model['elements'].append(e)
   model['outliner'].append({'name':'weapon_'+weapon,'uuid':str(uuid.uuid4()),'origin':[0,0,0],'rotation':[0,0,0],'export':True,'visibility':True,'children':addon['outliner']})
 model['name']='ca_'+id;model['variable_placeholders']='';model['meta']['model_format']='free';model['meta']['format_version']='4.9'
 (BM/f'ca_{id}.bbmodel').write_text(json.dumps(model,separators=(',',':')),encoding='utf8')

shutil.copy2(W/'aircraft-research/ImmersiveAircraft-1.21.1/LICENSE',P/'LICENSE')
(OUT/'licenses').mkdir(exist_ok=True);shutil.copy2(P/'LICENSE',OUT/'licenses/ImmersiveAircraft-GPL-3.0.txt')
(OUT/'licenses/ATTRIBUTION.txt').write_text('Immersive Aircraft: Luke100000 / Conczin and contributors\nhttps://github.com/Luke100000/ImmersiveAircraft\nSource branch: 1.21.1; assets, original recipes and translations adapted under GPL-3.0-only.\nChanges: namespace relocation; model texture embedding, seat bones and animation conversion; GUI adapted for vanilla containers; cargo-airship ingredient adaptation.\nCloudAircraft plugin implementation: xWtree / CloudXmc\nhttps://github.com/CloudXmc\n',encoding='utf8')
print(json.dumps({'types':len(types),'items':len(allitems),'recipes':len(recipes),'models':len(list(BM.glob('*.bbmodel'))),'distribution':str(OUT)},ensure_ascii=True))
