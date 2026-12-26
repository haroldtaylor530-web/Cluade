"""Demon core block models, built from haroldtaylor530-web's Blockbench parts. Run from the repo root."""
import json, os
A = 'common/resources/assets/groundzero'
import shutil
# block models may only use the block atlas (26.4 rejects item textures in them)
for _t in ('plutonium_core', 'beryllium_shell', 'screwdriver_handle', 'screwdriver_driver'):
    shutil.copy(f'{A}/textures/item/{_t}.png', f'{A}/textures/block/{_t}.png')
R = 'neoforge-26.4/src/main/resources'; R120 = 'forge-1.20.1/src/main/resources'
U = '/mnt/user-data/uploads/'
def w(p, o):
    os.makedirs(os.path.dirname(p), exist_ok=True); json.dump(o, open(p, 'w'), indent=1)
def r(v): return round(v, 4)
def uvfaces(f, t, tex):
    x, y, z = t[0]-f[0], t[1]-f[1], t[2]-f[2]; m = lambda a, b: [0, 0, r(min(max(a, .01), 16)), r(min(max(b, .01), 16))]
    return {'north': {'uv': m(x, y), 'texture': tex}, 'south': {'uv': m(x, y), 'texture': tex}, 'east': {'uv': m(z, y), 'texture': tex},
            'west': {'uv': m(z, y), 'texture': tex}, 'up': {'uv': m(x, z), 'texture': tex}, 'down': {'uv': m(x, z), 'texture': tex}}
def box(f, t, tex): return {'from': [r(v) for v in f], 'to': [r(v) for v in t], 'faces': uvfaces(f, t, tex)}

CX, CZ, CY = 8.0, 9.5, 1.85            # centre of the sphere; it sits on the floor
# the core (rotations baked out), centred on the sphere
core0 = [([7.3, .45, 7.3], [8.7, .95, 8.7]), ([7.75, 0, 7.3], [8.25, 1.4, 8.7]), ([7.3, 0, 7.75], [8.7, 1.4, 8.25])]
core = [box([f[0], f[1]+1.15, f[2]+1.5], [t[0], t[1]+1.15, t[2]+1.5], '#0') for f, t in core0]
shell = json.load(open('/tmp/be/Beryllium_shell.bbmodel'))['elements']   # dome, flat face up at y 1.85, centred x/z 8
def bottom(): return [box([e['from'][0], e['from'][1], e['from'][2]+1.5], [e['to'][0], e['to'][1], e['to'][2]+1.5], '#1') for e in shell]
def top(gap): return [box([e['from'][0], 2*CY+gap-e['to'][1], e['from'][2]+1.5], [e['to'][0], 2*CY+gap-e['from'][1], e['to'][2]+1.5], '#1') for e in shell]
sd = json.load(open(U + 'd3c8be3b-screwdriver.bbmodel'))['elements']
def screwdriver(dx, dy, dz):
    out = []
    for e in sd:
        f = [e['from'][0]+dx, e['from'][1]+dy, e['from'][2]+dz]; t = [e['to'][0]+dx, e['to'][1]+dy, e['to'][2]+dz]
        faces = {d: {'uv': v['uv'], 'texture': '#3' if v['texture'] == 1 else '#2'} for d, v in e['faces'].items()}
        if f[1] == t[1]: faces = {d: faces[d] for d in ('up', 'down')}          # the flat blade
        out.append({'from': [r(v) for v in f], 'to': [r(v) for v in t], 'faces': faces})
    return out
TEX = {'0': 'groundzero:block/plutonium_core', '1': 'groundzero:block/beryllium_shell', '2': 'groundzero:block/screwdriver_handle',
       '3': 'groundzero:block/screwdriver_driver', 'particle': 'groundzero:block/beryllium_shell'}
DISP = {'gui': {'rotation': [30, 225, 0], 'translation': [0, 2, 0], 'scale': [2.4]*3},
        'ground': {'rotation': [0, 0, 0], 'translation': [0, 3, 0], 'scale': [0.8]*3},
        'fixed': {'rotation': [0, 0, 0], 'translation': [0, 0, 0], 'scale': [1.5]*3},
        'thirdperson_righthand': {'rotation': [75, 45, 0], 'translation': [0, 2.5, 0], 'scale': [0.9]*3},
        'thirdperson_lefthand': {'rotation': [75, 45, 0], 'translation': [0, 2.5, 0], 'scale': [0.9]*3},
        'firstperson_righthand': {'rotation': [0, 45, 0], 'translation': [0, 4, 0], 'scale': [1.2]*3},
        'firstperson_lefthand': {'rotation': [0, 45, 0], 'translation': [0, 4, 0], 'scale': [1.2]*3}}
GAP = 0.4
# Slotin's set-up: the top hemisphere held open by the screwdriver blade under its rim
w(f'{A}/models/block/demon_core.json', {'textures': TEX, 'display': DISP,
  'elements': bottom() + core + top(GAP) + screwdriver(0.5, CY + GAP/2 - 1.5, -1.0)})
# the screwdriver slipped: shell closed, screwdriver lying on the table beside it
w(f'{A}/models/block/active_demon_core.json', {'textures': TEX, 'display': DISP,
  'elements': bottom() + core + top(0) + screwdriver(-3.0, -1.0, -1.0)})
for n in ('demon_core', 'active_demon_core'):
    w(f'{A}/blockstates/{n}.json', {'variants': {'': {'model': f'groundzero:block/{n}'}}})
    w(f'{A}/models/item/{n}.json', {'parent': f'groundzero:block/{n}'})
    w(f'{A}/items/{n}.json', {'model': {'type': 'minecraft:model', 'model': f'groundzero:item/{n}'}})
    for root, folder in ((R, 'loot_table'), (R120, 'loot_tables')):
        w(f'{root}/data/groundzero/{folder}/blocks/{n}.json', {'type': 'minecraft:block', 'pools': [{'rolls': 1,
          'entries': [{'type': 'minecraft:item', 'name': f'groundzero:{n}'}], 'conditions': [{'condition': 'minecraft:survives_explosion'}]}]})
pattern = [' B ', 'SC ', ' B ']
w(f'{R}/data/groundzero/recipe/demon_core.json', {'type': 'minecraft:crafting_shaped', 'category': 'misc', 'pattern': pattern,
  'key': {'B': 'groundzero:beryllium_shell', 'C': 'groundzero:plutonium_core', 'S': 'groundzero:screwdriver'},
  'result': {'id': 'groundzero:demon_core', 'count': 1}})
w(f'{R120}/data/groundzero/recipes/demon_core.json', {'type': 'minecraft:crafting_shaped', 'category': 'misc', 'pattern': pattern,
  'key': {'B': {'item': 'groundzero:beryllium_shell'}, 'C': {'item': 'groundzero:plutonium_core'}, 'S': {'item': 'groundzero:screwdriver'}},
  'result': {'item': 'groundzero:demon_core', 'count': 1}})
lang = json.load(open(f'{A}/lang/en_us.json'))
lang.update({'block.groundzero.demon_core': 'Demon Core', 'block.groundzero.active_demon_core': 'Active Demon Core',
             'item.groundzero.screwdriver.desc': "Don't even think about it."})
w(f'{A}/lang/en_us.json', lang)
