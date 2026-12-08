"""原网格与原生薄片使用同一相机离线核对；不冒充游戏客户端截图。"""
from pathlib import Path
import json, base64, io, math, zipfile
import numpy as np
from PIL import Image, ImageDraw, ImageFont
from render_preview import faces_for, rotation

ROOT=Path(__file__).resolve().parent.parent;P=ROOT
OUTPUT=ROOT/'verification/visual-audit';OUTPUT.mkdir(exist_ok=True)
OLD=zipfile.ZipFile(ROOT/'tools/baseline-models-1.0.8.zip')
def rot(angles):return rotation('x',angles[0])@rotation('y',angles[1])@rotation('z',angles[2])
def transform(matrix,origin,angles):
 o=np.array(origin);r=rot(angles);local=np.eye(4);local[:3,:3]=r;local[:3,3]=o-r@o;return matrix@local
def points(matrix,vertices):
 v=np.array(vertices,float);return v@matrix[:3,:3].T+matrix[:3,3]
def polygons(model):
 elements={e['uuid']:e for e in model['elements']};result=[];textures={}
 for i,t in enumerate(model['textures']):textures[i]=np.array(Image.open(io.BytesIO(base64.b64decode(t['source'].split(',',1)[1]))).convert('RGBA'))
 def visit(nodes,matrix):
  lods=[n for n in nodes if isinstance(n,dict) and n['name'].startswith('lod')]
  def count(n):return sum(count(x) if isinstance(x,dict) else len(elements[x].get('faces',{})) for x in n.get('children',[]))
  best=max(lods,key=count) if lods else None
  for node in nodes:
   if isinstance(node,dict):
    if node['name'].startswith(('weapon_','sp_seat','b_body','banner_slot')) or node['name']=='colored':continue
    if node in lods and node is not best:continue
    visit(node.get('children',[]),transform(matrix,node.get('origin',[0,0,0]),node.get('rotation',[0,0,0])))
   else:
    e=elements[node]
    if e['name'] in ['engine_1','colored']:continue
    origin=np.array(e.get('origin',[0,0,0]));r=rot(e.get('rotation',[0,0,0]))
    if e.get('type')=='mesh':
     for f in e['faces'].values():
      if f.get('texture') is None:continue
      vs=np.array([e['vertices'][v] for v in f['vertices']])@r.T+origin
      result.append((points(matrix,vs),np.array([f['uv'][v] for v in f['vertices']]),int(f['texture'])))
    elif e.get('type')=='cube':
     for side,vs in faces_for(e).items():
      f=e.get('faces',{}).get(side)
      if not f or f.get('texture') is None:continue
      a,b,c,d=f.get('uv',[0,0,0,0]);uv=np.array([[a,b],[c,b],[c,d],[a,d]])
      uv=np.roll(uv,f.get('rotation',0)//90,axis=0)
      result.append((points(matrix,(np.array(vs)-origin)@r.T+origin),uv,int(f['texture'])))
 visit(model['outliner'],np.eye(4))
 return [(v,uv/np.array([model['textures'][t].get('uv_width') or model['resolution']['width'],model['textures'][t].get('uv_height') or model['resolution']['height']]),textures[t]) for v,uv,t in result]

def render(poly,yaw,size=450,frame=None):
 view=rotation('x',22)@rotation('y',yaw);allv=np.concatenate([v@view.T for v,_,_ in poly])
 if frame is None:
  lo=allv[:,:2].min(0);hi=allv[:,:2].max(0);frame=((lo+hi)/2,(size*.88)/max(hi-lo))
 center,scale=frame;out=np.zeros((size,size,4),np.uint8);depth=np.full((size,size),-np.inf)
 for vs,uv,tex in poly:
  p=vs@view.T;p[:,0]=(p[:,0]-center[0])*scale+size/2;p[:,1]=-(p[:,1]-center[1])*scale+size/2
  normal=np.cross(vs[1]-vs[0],vs[-1]-vs[0]);length=np.linalg.norm(normal)
  if length<1e-9:continue
  light=.75+.25*abs(np.dot(normal/length,[-.25,.75,.6]))
  for k in range(1,len(vs)-1):
   ids=[0,k,k+1];a,b,c=p[ids];t=uv[ids]
   xmin,ymin=np.maximum(np.floor(p[ids,:2].min(0)).astype(int),0);xmax,ymax=np.minimum(np.ceil(p[ids,:2].max(0)).astype(int),size-1)
   if xmin>xmax or ymin>ymax:continue
   yy,xx=np.mgrid[ymin:ymax+1,xmin:xmax+1];xx=xx+.5;yy=yy+.5
   det=(b[1]-c[1])*(a[0]-c[0])+(c[0]-b[0])*(a[1]-c[1])
   if abs(det)<1e-9:continue
   w0=((b[1]-c[1])*(xx-c[0])+(c[0]-b[0])*(yy-c[1]))/det;w1=((c[1]-a[1])*(xx-c[0])+(a[0]-c[0])*(yy-c[1]))/det;w2=1-w0-w1
   z=w0*a[2]+w1*b[2]+w2*c[2];tx=np.clip(((w0*t[0,0]+w1*t[1,0]+w2*t[2,0])*tex.shape[1]).astype(int),0,tex.shape[1]-1);ty=np.clip(((w0*t[0,1]+w1*t[1,1]+w2*t[2,1])*tex.shape[0]).astype(int),0,tex.shape[0]-1)
   color=tex[ty,tx].copy();color[:,:,:3]=np.clip(color[:,:,:3]*light,0,255)
   target=out[ymin:ymax+1,xmin:xmax+1];dt=depth[ymin:ymax+1,xmin:xmax+1]
   mask=(w0>=-1e-7)&(w1>=-1e-7)&(w2>=-1e-7)&(color[:,:,3]>100)&(z>dt)
   target[mask]=color[mask];dt[mask]=z[mask]
 return Image.fromarray(out),frame

report={};sheet=Image.new('RGB',(2000,7*520+100),'#202830');draw=ImageDraw.Draw(sheet);font=ImageFont.truetype('C:/Windows/Fonts/msyh.ttc',24)
draw.text((25,20),'原模型 / 原生薄片 · 相同相机离线核对（不是客户端截图）',font=font,fill='white')
for row,path in enumerate(sorted((P/'distribution/plugins/BetterModel/models').glob('ca_*.bbmodel'))):
 new=json.loads(path.read_text('utf-8'));old=json.loads(OLD.read('CloudAircraft-1.0.8/distribution/plugins/BetterModel/models/'+path.name));before=polygons(old);after=polygons(new);scores=[]
 for col,yaw in enumerate([-35,145]):
  a,frame=render(before,yaw);b,_=render(after,yaw,frame=frame);a.save(OUTPUT/(path.stem+f'-original-{yaw}.png'));b.save(OUTPUT/(path.stem+f'-surface-{yaw}.png'))
  ma=np.array(a)[:,:,3]>100;mb=np.array(b)[:,:,3]>100;scores.append(float(np.sum(ma&mb)/max(1,np.sum(ma|mb))))
  for j,art in enumerate([a,b]):sheet.paste(art,(col*1000+j*480+20,row*520+150),art)
 draw.text((20,row*520+90),path.stem+'  原模型 → 薄片                          反面：原模型 → 薄片',font=font,fill='white')
 report[path.stem]={'silhouette_iou_two_angles':scores,'source_polygons':len(before),'surface_polygons':len(after)}
 print(path.stem,scores)
sheet.save(OUTPUT/'all-aircraft-comparison.jpg',quality=94)
(OUTPUT/'comparison.json').write_text(json.dumps(report,indent=2))
