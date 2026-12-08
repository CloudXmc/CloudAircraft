"""从 1.0.8 基线重建原生贴图薄片，避免客户端依赖 java-mesh 三角模型。

几何与 UV 取自原模型；每个平面烘焙为透明贴图矩形，保留原骨骼和动画。
相同平面的正反面合并，避免双面网格重叠。仅操作本工作区发行源。
"""
from pathlib import Path
import base64, copy, io, json, math, uuid, zipfile
import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
PROJECT = ROOT
DEST = PROJECT/'distribution/plugins/BetterModel/models'
BASELINE = zipfile.ZipFile(ROOT/'tools/baseline-models-1.0.8.zip')
REPORT = {}

def uid(value):
    return str(uuid.uuid5(uuid.NAMESPACE_URL, 'cloudaircraft:surface:'+value))

def euler(matrix):
    # JOML rotationXYZ 对应 Rx * Ry * Rz。
    y = math.asin(float(np.clip(matrix[0,2], -1, 1)))
    if abs(math.cos(y)) > 1e-7:
        x, z = math.atan2(-matrix[1,2], matrix[2,2]), math.atan2(-matrix[0,1], matrix[0,0])
    else:
        x, z = math.atan2(matrix[2,1], matrix[1,1]), 0
    result = [math.degrees(v) for v in (x,y,z)]
    # 重建矩阵验证，避免旋转顺序误用导致错位。
    a,b,c = [math.radians(v) for v in result]
    rx=np.array([[1,0,0],[0,math.cos(a),-math.sin(a)],[0,math.sin(a),math.cos(a)]])
    ry=np.array([[math.cos(b),0,math.sin(b)],[0,1,0],[-math.sin(b),0,math.cos(b)]])
    rz=np.array([[math.cos(c),-math.sin(c),0],[math.sin(c),math.cos(c),0],[0,0,1]])
    assert np.max(np.abs(rx@ry@rz-matrix)) < 1e-5
    return result

def texture(model, index):
    source=model['textures'][index]['source']
    return Image.open(io.BytesIO(base64.b64decode(source.split(',',1)[1]))).convert('RGBA')

def bake(face, element, basis, lo, hi, model):
    ids=face['vertices'];points=np.array([element['vertices'][v] for v in ids],float)
    xy=points@basis[:,:2]
    tex=texture(model,int(face['texture']));pixels=np.array(tex)
    uv=np.array([face['uv'][v] for v in ids],float)
    # 原工程各贴图的 UV 单位不同，必须逐纹理读取，不能一律除以 16。
    metadata=model['textures'][int(face['texture'])]
    uv=uv/np.array([metadata.get('uv_width') or model['resolution']['width'],metadata.get('uv_height') or model['resolution']['height']])*np.array(tex.size)
    density=max(np.linalg.norm(uv[(i+1)%len(ids)]-uv[i])/max(np.linalg.norm(xy[(i+1)%len(ids)]-xy[i]),1e-6) for i in range(len(ids)))
    w,h=[max(1,min(512,math.ceil(v*max(1,density)))) for v in hi-lo]
    xs=lo[0]+(np.arange(w)+.5)/w*(hi[0]-lo[0]);ys=hi[1]-(np.arange(h)+.5)/h*(hi[1]-lo[1])
    xx,yy=np.meshgrid(xs,ys);out=np.zeros((h,w,4),dtype=np.uint8)
    # 模型面均为凸四边形/三角形；扇形剖分，保留逐顶点 UV。
    for i in range(1,len(ids)-1):
        tri=[0,i,i+1];a,b,c=xy[tri];det=((b[0]-a[0])*(c[1]-a[1])-(b[1]-a[1])*(c[0]-a[0]))
        if abs(det)<1e-10:continue
        s=((xx-a[0])*(c[1]-a[1])-(yy-a[1])*(c[0]-a[0]))/det
        t=((b[0]-a[0])*(yy-a[1])-(b[1]-a[1])*(xx-a[0]))/det
        mask=(s>=-1e-7)&(t>=-1e-7)&(s+t<=1+1e-7)
        coords=uv[tri[0]][None,None,:]+s[:,:,None]*(uv[tri[1]]-uv[tri[0]])+t[:,:,None]*(uv[tri[2]]-uv[tri[0]])
        tx=np.clip(np.floor(coords[:,:,0]).astype(int),0,tex.width-1);ty=np.clip(np.floor(coords[:,:,1]).astype(int),0,tex.height-1)
        out[mask]=pixels[ty[mask],tx[mask]]
    return Image.fromarray(out)

for path in sorted(DEST.glob('ca_*.bbmodel')):
    model=json.loads(BASELINE.read('CloudAircraft-1.0.8/distribution/plugins/BetterModel/models/'+path.name))
    original_elements={e['uuid']:e for e in model['elements']}
    report={'source_meshes':0,'source_faces':0,'surface_cubes':0,'merged_opposite_faces':0,'lod_removed':[],'engine_alternate_removed':0,'max_planarity_error':0,'nonplanar_split':0,'transparent_faces':0}
    # 模组客户端只绘制一种 LOD；服务端固定保留面数更多的帆，避免两套同时显示。
    def descendants(nodes):
        result=[]
        for node in nodes:
            if isinstance(node,str):result.append(node)
            elif isinstance(node,dict):result+=descendants(node.get('children',[]))
        return result
    def fix_lod(nodes):
        lods=[n for n in nodes if isinstance(n,dict) and n['name'].startswith('lod')]
        if len(lods)>1:
            best=max(lods,key=lambda n:sum(len(original_elements[x].get('faces',{})) for x in descendants(n.get('children',[]))))
            for node in lods:
                if node is not best:
                    nodes.remove(node);report['lod_removed'].append(node['name'])
        for node in nodes:
            if isinstance(node,dict):fix_lod(node.get('children',[]))
    fix_lod(model['outliner'])
    if path.stem=='ca_quadrocopter':
        # 原模组交替显示 engine_0 / engine_1；静态同时绘制会完全重叠。
        def prune(nodes):
            for n in list(nodes):
                if isinstance(n,str) and original_elements[n].get('name')=='engine_1':nodes.remove(n);report['engine_alternate_removed']+=1
                elif isinstance(n,dict):prune(n.get('children',[]))
        prune(model['outliner'])
    retained=set(descendants(model['outliner']))
    meshes=[e for e in model['elements'] if e['uuid'] in retained and e.get('type')=='mesh']
    replacements={};new_elements=[e for e in model['elements'] if e['uuid'] in retained and e.get('type')!='mesh']
    # 一张图集，避免每个面产生单独纹理文件。
    atlas=Image.new('RGBA',(1024,2048));cursor=[1,1,0]
    def pack(image):
        w,h=image.size
        if cursor[0]+w+2>1024:cursor[0]=1;cursor[1]+=cursor[2]+2;cursor[2]=0
        assert cursor[1]+h+2<2048
        x,y=cursor[:2];atlas.alpha_composite(image,(x,y));cursor[0]+=w+2;cursor[2]=max(cursor[2],h)
        # 两侧复制边缘像素，减轻 mipmap 的透明边渗色。
        atlas.paste(image.crop((0,0,w,1)),(x,y-1));atlas.paste(image.crop((0,h-1,w,h)),(x,y+h))
        atlas.paste(image.crop((0,0,1,h)),(x-1,y));atlas.paste(image.crop((w-1,0,w,h)),(x+w,y))
        return [x,y,x+w,y+h]
    tex_index=len(model['textures'])
    for element in meshes:
        report['source_meshes']+=1;report['source_faces']+=len(element['faces'])
        for fid,face in list(element['faces'].items()):
            ps=np.array([element['vertices'][v] for v in face['vertices']],float)
            n=np.cross(ps[1]-ps[0],ps[2]-ps[0]);n/=np.linalg.norm(n)
            if len(ps)>3 and np.ptp(ps@n)>1e-4:
                del element['faces'][fid];report['nonplanar_split']+=1
                for t in range(1,len(ps)-1):
                    ids=[face['vertices'][v] for v in [0,t,t+1]]
                    element['faces'][fid+'_'+str(t)]={**face,'vertices':ids,'uv':{v:face['uv'][v] for v in ids}}
        grouped={}
        for fid,face in element['faces'].items():
            key=tuple(sorted(tuple(round(v,6) for v in element['vertices'][name]) for name in face['vertices']))
            grouped.setdefault(key,[]).append((fid,face))
        children=[]
        for same in grouped.values():
            fid,face=same[0];ids=face['vertices'];points=np.array([element['vertices'][v] for v in ids],float)
            edge=max((points[(i+1)%len(ids)]-points[i] for i in range(len(ids))),key=np.linalg.norm);axisx=edge/np.linalg.norm(edge)
            normals=[np.cross(points[i]-points[0],points[i+1]-points[0]) for i in range(1,len(points)-1)]
            normal=max(normals,key=np.linalg.norm);normal/=np.linalg.norm(normal)
            axisy=np.cross(normal,axisx);basis=np.stack([axisx,axisy,normal],axis=1)
            projected=points@basis;error=float(np.ptp(projected[:,2]));report['max_planarity_error']=max(report['max_planarity_error'],error)
            # 非共面四边形分别变成两个三角薄片，不能把弯曲布面压平。
            if error>1e-4:
                raise ValueError((path.name,element['name'],fid,'non planar',error))
            lo=projected[:,:2].min(axis=0);hi=projected[:,:2].max(axis=0)
            front_image=bake(face,element,basis,lo,hi,model)
            if front_image.getbbox() is None and len(same)==1:
                report['transparent_faces']+=1
                continue
            front=pack(front_image);back=front
            if len(same)>1:
                assert len(same)==2
                back=pack(bake(same[1][1],element,basis,lo,hi,model));report['merged_opposite_faces']+=1
            center=basis@np.array([*(lo+hi)/2,projected[0,2]])+np.array(element.get('origin',[0,0,0]))
            width,height=hi-lo;thickness=.015625
            cubeid=uid(path.stem+element['uuid']+fid)
            faces={n:{'uv':[0,0,0,0],'texture':None} for n in ['north','south','east','west','up','down']}
            faces['south']={'uv':front,'texture':tex_index}
            # north 的默认 U 与 south 相反；翻转 UV 以保持原世界坐标的纹理。
            faces['north']={'uv':[back[2],back[1],back[0],back[3]],'texture':tex_index}
            delta=np.array([width/2,height/2,thickness/2])
            new_elements.append({'uuid':cubeid,'name':element['name']+'_surface_'+fid,'type':'cube','from':(center-delta).tolist(),'to':(center+delta).tolist(),'origin':center.tolist(),'rotation':euler(basis),'faces':faces,'visibility':True,'export':True})
            children.append(cubeid);report['surface_cubes']+=1
        name=element['name'] if element['name'] in ['colored','uncolored'] else 'surface_'+element['name']+'_'+element['uuid'][:8]
        replacements[element['uuid']]={'uuid':element['uuid'],'name':name,'origin':element.get('origin',[0,0,0]),'rotation':element.get('rotation',[0,0,0]),'children':children,'visibility':True,'export':True}
    def replace(nodes):
        return [copy.deepcopy(replacements[n]) if isinstance(n,str) and n in replacements else {**n,'children':replace(n.get('children',[]))} if isinstance(n,dict) else n for n in nodes]
    model['outliner']=replace(model['outliner']);model['elements']=new_elements
    if meshes:
        used_width=max((max(f['uv'][0],f['uv'][2])+2 for e in new_elements for f in e.get('faces',{}).values() if f.get('texture')==tex_index),default=1)
        width=height=1
        while width<used_width:width*=2
        while height<cursor[1]+cursor[2]+2:height*=2
        atlas=atlas.crop((0,0,width,height));out=io.BytesIO();atlas.save(out,format='PNG')
        model['textures'].append({'name':path.stem+'_surfaces.png','id':str(tex_index),'uuid':uid(path.stem+'texture'),'width':width,'height':height,'uv_width':width,'uv_height':height,'source':'data:image/png;base64,'+base64.b64encode(out.getvalue()).decode(),'visible':True,'render_mode':'default'})
    for e in model['elements']:
        e['visibility']=True
    assert not any(e.get('type')=='mesh' for e in model['elements'])
    path.write_text(json.dumps(model,ensure_ascii=False,separators=(',',':')),encoding='utf-8')
    REPORT[path.stem]=report
    print(path.stem,report)
(PROJECT/'MODEL_AUDIT_1.0.9.json').write_text(json.dumps(REPORT,ensure_ascii=False,indent=2),encoding='utf-8')
