"""以原模组图集与 inventorySlots 生成原生容器对应表，记录像素位置适配。"""
from pathlib import Path
import json, shutil, sys
from PIL import Image

ROOT=Path(__file__).resolve().parent.parent
P=ROOT;R=P/'src/main/resources'
SRC=ROOT/'tools/original-gui-resources'
ASSETS=P/'distribution/plugins/CraftEngine/resources/cloudaircraft/resourcepack/assets/cloudaircraft'
atlas=Image.open(SRC/'assets/immersive_aircraft/textures/gui/container/inventory.png').convert('RGBA')

def entries(typ,slots):return [{'slot':i,'type':typ,'index':n}for n,i in enumerate(slots)]
layouts={
 'biplane':(36,entries('boiler',[9])+entries('booster',[27])+entries('weapon',[2])+entries('banner',[3])+entries('upgrade',[11,12,29,30])+entries('inventory',[r*9+c for r in range(4) for c in range(5,9)])),
 'airship':(36,entries('boiler',[18])+entries('weapon',[2])+entries('upgrade',[3,20,21])+entries('banner',[29])+entries('dye',[30])+entries('inventory',[r*9+c for r in range(4) for c in range(5,9)])),
 'cargo_airship':(54,entries('boiler',[18])+entries('upgrade',[2,3,20,21])+entries('banner',[29])+entries('dye',[30])+entries('inventory',[r*9+c for r in range(4) for c in range(5,9)])),
 'gyrodyne':(36,entries('weapon',[0])+entries('upgrade',[1,18,19])+entries('inventory',[r*9+c for r in range(3) for c in range(3,9)])),
 'quadrocopter':(27,entries('boiler',[9])+entries('weapon',[2])+entries('upgrade',[3])+entries('inventory',[r*9+c for r in range(2) for c in range(5,8)])),
 'bamboo_hopper':(36,entries('boiler',[13])+entries('booster',[31])+entries('weapon',[2,6])+entries('upgrade',[11,15,29,33])+entries('inventory',[r*9+c for c in [0,1,7,8] for r in range(4)])),
 'warship':(54,entries('boiler',[2,4,6])+entries('upgrade',[20,21,22,38,39,40])+entries('weapon',[23,41])+entries('dye',[24])+entries('booster',[42])+entries('inventory',[r*9+c for c in [0,1,7,8] for r in range(5)]))
}
data={};providers=[{'type':'space','advances':{'\ue000':-8,'\ue002':-169}}]
for n,(typ,(size,slots))in enumerate(layouts.items()):
 assert len({s['slot'] for s in slots})==len(slots)
 definition=json.loads((SRC/f'data/immersive_aircraft/aircraft/{typ}.json').read_text())
 for kind in ['boiler','booster','weapon','banner','upgrade','dye']:
  assert sum(s['type']==kind for s in slots)==sum(s['type']==kind for s in definition['inventorySlots'])
 rows=size//9;height=114+rows*18
 image=Image.new('RGBA',(176,height));image.alpha_composite(atlas.crop((0,0,176,rows*18+28)),(0,0));image.alpha_composite(atlas.crop((0,136,176,222)),(0,rows*18+28))
 for slot in slots:
  x,y=7+(slot['slot']%9)*18,17+(slot['slot']//9)*18
  kind=slot['type']
  if kind=='inventory':icon=atlas.crop((284,0,302,18))
  elif kind=='boiler':
   icon=atlas.crop((318,0,342,39));image.alpha_composite(icon,(x-3,y-17));continue
  else:
   v={'weapon':22,'upgrade':44,'banner':66,'dye':88,'booster':110}[kind]
   icon=atlas.crop((262,v,284,v+22)).resize((18,18),Image.Resampling.NEAREST)
  image.alpha_composite(icon,(x,y))
 dest=ASSETS/f'textures/gui/{typ}.png';image.save(dest)
 char=chr(0xe101+n);providers.append({'type':'bitmap','file':f'cloudaircraft:gui/{typ}.png','height':height,'ascent':13,'chars':[char]})
 data[typ]={'size':size,'glyph':char,'slots':slots,'source_slots':definition['inventorySlots']}
(ASSETS/'font/aircraft_gui.json').write_text(json.dumps({'providers':providers}),encoding='utf-8')
(R/'gui-layouts.json').write_text(json.dumps(data,ensure_ascii=False,indent=2),encoding='utf-8')
for locale in ['zh_cn','en_us']:
 shutil.copy2(SRC/f'assets/immersive_aircraft/lang/{locale}.json',R/f'lang/{locale}.json')
# 空槽的命中物品仅存在于受保护菜单中；图标由原始图集绘制。
empty=ASSETS/'items/gui/empty.json';empty.parent.mkdir(parents=True,exist_ok=True);empty.write_text(json.dumps({'model':{'type':'minecraft:empty'}}),encoding='utf-8')
sys.path.insert(0,str(ROOT/'work/yamlcheck'));import yaml
def write_yml(path,data):
 text=yaml.safe_dump(data,allow_unicode=True,sort_keys=False,width=120)
 lines=[]
 for line in text.splitlines():
  if line.strip() and not line.lstrip().startswith('-') and ':' in line:
   indent=line[:len(line)-len(line.lstrip())];key=line.strip().split(':',1)[0]
   desc={'language':'原模组语言：zh_cn 简体中文，en_us 英文；插件新增提示仍由 messages.yml 配置。','gui-prefix':'辅助列表使用原版原生背包；飞机主界面使用各机型原图集。','name':'显示名；@ 开头读取 lang/ 中的原模组键，否则按 MiniMessage 解析。','lore':'物品说明，MiniMessage 文本列表；@ 开头读取原模组语言键。'}.get(key,'界面/消息配置；文本支持 MiniMessage，@ 开头读取原模组语言键，<变量> 由插件替换。')
   lines.append(indent+'# '+desc)
  lines.append(line)
 path.write_text('\n'.join(lines)+'\n',encoding='utf-8')
menus=yaml.safe_load((R/'menus.yml').read_text('utf-8-sig'));menus['gui-prefix']=''
for key,original in {'hangar-info':'itemGroup.immersive_aircraft.immersive_aircraft_tab','fuel':'immersive_aircraft.slot.boiler','fuel-help':'immersive_aircraft.slot.boiler','upgrades':'immersive_aircraft.slot.upgrade','upgrade':'immersive_aircraft.slot.upgrade','weapons':'immersive_aircraft.slot.weapon','banner':'immersive_aircraft.slot.banner','dye':'immersive_aircraft.slot.dye','dye-help':'immersive_aircraft.slot.dye','booster':'immersive_aircraft.slot.booster'}.items():
 menus['buttons'][key]['name']='@'+original
for key in menus.get('upgrade-names',{}):menus['upgrade-names'][key]='@item.immersive_aircraft.'+key
menus['titles']['hangar']='@itemGroup.immersive_aircraft.immersive_aircraft_tab'
menus['original-slot-hint']='<slot>：点击背包中的对应物品；货仓物品点击取出。'
menus['buttons']['original-empty']={'name':'<slot>','lore':[]}
write_yml(R/'menus.yml',menus)
config=(R/'config.yml').read_text('utf-8-sig')
if '\nlanguage:' not in '\n'+config:config='# 原模组语言：zh_cn 简体中文，en_us 英文；新增提示配置在 messages.yml。\nlanguage: zh_cn\n'+config
(R/'config.yml').write_text(config,encoding='utf-8')
messages=yaml.safe_load((R/'messages.yml').read_text('utf-8-sig'))
for key,original in {'location-blocked':'immersive_aircraft.tooltip.no_space','no-fuel':'immersive_aircraft.fuel.none','no-ammo':'immersive_aircraft.out_of_ammo'}.items():messages[key]='@'+original
write_yml(R/'messages.yml',messages)
print('Original languages and seven slot layouts prepared.')
