"""把 3.7 专用盒转换为 3.5.1 / 3.7.1 通用的官方 b_ 骨骼；可重复运行。"""
from pathlib import Path
import json
import uuid

root = Path(__file__).resolve().parent / 'CloudAircraft/distribution/plugins/BetterModel/models'
report = {}
for path in sorted(root.glob('ca_*.bbmodel')):
    model = json.loads(path.read_text('utf-8'))
    replacement = {}
    for element in model['elements']:
        if element.get('type') != 'bounding_box':
            continue
        element['type'] = 'cube'
        element['origin'] = [0, 0, 0]
        element['rotation'] = [0, 0, 0]
        element['export'] = True
        element['visibility'] = True
        element['faces'] = {face: {'uv': [0, 0, 0, 0], 'texture': None}
                            for face in ['north', 'south', 'east', 'west', 'up', 'down']}
        group_id = str(uuid.uuid5(uuid.NAMESPACE_URL, path.stem + '/' + element['uuid']))
        replacement[element['uuid']] = {
            'name': 'b_' + element['name'], 'uuid': group_id,
            'origin': [0, 0, 0], 'rotation': [0, 0, 0],
            'export': True, 'visibility': True, 'children': [element['uuid']],
        }

    def replace(items):
        return [replacement.get(item, item) if isinstance(item, str)
                else dict(item, children=replace(item.get('children', []))) for item in items]

    model['outliner'] = replace(model['outliner'])
    assert not any(e.get('type') == 'bounding_box' for e in model['elements'])
    path.write_text(json.dumps(model, ensure_ascii=False, separators=(',', ':')), encoding='utf-8')
    report[path.stem] = len(replacement)
print(json.dumps(report))
