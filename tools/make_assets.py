"""Generates Ground Zero's textures, icons, models and data. Run from the repo root."""
import json, math, os, random
from PIL import Image, ImageDraw

R = 'neoforge-26.4/src/main/resources'
A = 'common/resources/assets/groundzero'
D = f'{R}/data/groundzero'
R120 = 'forge-1.20.1/src/main/resources'
D120 = f'{R120}/data/groundzero'


def w(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w') as f:
        json.dump(obj, f, indent=2)


def noise_tex(seed, base, var, size=16, speck=None, specks=0.0):
    rnd = random.Random(seed)
    img = Image.new('RGBA', (size, size))
    px = img.load()
    for y in range(size):
        for x in range(size):
            f = 1 + (rnd.random() - 0.5) * 2 * var
            c = tuple(max(0, min(255, int(v * f))) for v in base)
            if speck and rnd.random() < specks:
                c = speck
            px[x, y] = c + (255,)
    return img


def save(img, path):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path)


def shade(c, f):
    return tuple(max(0, min(255, int(v * f))) for v in c)


# ---- blocks --------------------------------------------------------------------------------------
T = f'{A}/textures/block'
save(noise_tex(1, (74, 58, 44), 0.22, speck=(28, 24, 20), specks=0.12), f'{T}/scorched_earth.png')

# charred log: dark crazed bark with glowing-ember-free alligator cracks
img = noise_tex(2, (34, 30, 28), 0.25)
d = ImageDraw.Draw(img)
rnd = random.Random(3)
for y in range(0, 16, 3):
    for x in range(0, 16, 4):
        ox = (y // 3) % 2 * 2
        d.rectangle([x + ox, y, x + ox + 2, y + 1], fill=(48, 43, 40, 255))
for _ in range(14):
    x, y = rnd.randrange(16), rnd.randrange(16)
    img.putpixel((x, y), (14, 12, 11, 255))
save(img, f'{T}/charred_log.png')
top = noise_tex(4, (40, 34, 30), 0.2)
d = ImageDraw.Draw(top)
d.ellipse([3, 3, 12, 12], outline=(26, 22, 20, 255))
d.ellipse([6, 6, 9, 9], outline=(56, 48, 42, 255))
d.rectangle([0, 0, 15, 15], outline=(20, 18, 17, 255))
save(top, f'{T}/charred_log_top.png')

pl = noise_tex(5, (44, 38, 34), 0.18)
d = ImageDraw.Draw(pl)
for y in (3, 7, 11, 15):
    d.line([0, y, 15, y], fill=(20, 18, 16, 255))
for x, y in ((5, 0), (11, 4), (3, 8), (13, 12)):
    d.line([x, y, x, y + 2], fill=(22, 20, 18, 255))
save(pl, f'{T}/charred_planks.png')

# granite and stone blistered by the heat: darker, with pale pits and dark crazing
st = noise_tex(6, (96, 92, 88), 0.14, speck=(150, 144, 136), specks=0.07)
rnd = random.Random(7)
for _ in range(10):
    x, y = rnd.randrange(16), rnd.randrange(16)
    st.putpixel((x, y), (52, 50, 48, 255))
save(st, f'{T}/scorched_stone.png')


def cobble(seed, base):
    rnd = random.Random(seed)
    img = noise_tex(seed, base, 0.15)
    d = ImageDraw.Draw(img)
    for _ in range(9):
        x, y = rnd.randrange(-2, 14), rnd.randrange(-2, 14)
        s = rnd.randrange(4, 7)
        d.rounded_rectangle([x, y, x + s, y + s - 1], radius=2, outline=shade(base, 0.55) + (255,))
    return img


save(cobble(8, (88, 84, 80)), f'{T}/scorched_cobblestone.png')


def bricks(seed, base, mortar, h=4, wdt=8):
    img = noise_tex(seed, base, 0.13)
    d = ImageDraw.Draw(img)
    for row, y in enumerate(range(0, 16, h)):
        d.line([0, y + h - 1, 15, y + h - 1], fill=mortar + (255,))
        off = (row % 2) * (wdt // 2)
        for x in range(off, 16 + wdt, wdt):
            d.line([x % 16, y, x % 16, y + h - 2], fill=mortar + (255,))
    return img


save(bricks(9, (92, 88, 84), (54, 52, 50), h=8, wdt=16), f'{T}/scorched_stone_bricks.png')
save(bricks(10, (94, 52, 40), (58, 54, 50)), f'{T}/scorched_bricks.png')
save(noise_tex(11, (102, 100, 98), 0.08, speck=(60, 58, 56), specks=0.05), f'{T}/scorched_concrete.png')
# trinitite: bottle-green glass fused from sand, with bubbles and dark flecks
tr = noise_tex(12, (70, 112, 66), 0.22, speck=(28, 40, 26), specks=0.1)
rnd = random.Random(13)
for _ in range(7):
    x, y = rnd.randrange(16), rnd.randrange(16)
    tr.putpixel((x, y), (150, 190, 140, 255))
save(tr, f'{T}/trinitite.png')
ash = Image.new('RGBA', (16, 16))
rnd = random.Random(14)
for y in range(16):
    for x in range(16):
        v = 78 + int(10 * math.sin(x * 0.9 + y * 0.4) * math.cos(y * 0.7)) + rnd.randint(-6, 6)
        if rnd.random() < 0.05:
            v += 40  # flecks of white ash
        ash.putpixel((x, y), (v, v - 2, v - 4, 255))
save(ash, f'{T}/ash.png')
save(cobble(15, (118, 112, 104)), f'{T}/rubble.png')

simple = ['scorched_earth', 'charred_planks', 'scorched_stone', 'scorched_cobblestone', 'scorched_stone_bricks', 'scorched_bricks',
          'scorched_concrete', 'trinitite']
# ground-like blocks get a random rotation per block, as vanilla grass, dirt and sand do, so the
# pattern never visibly repeats
ROTATE = {'scorched_earth', 'scorched_stone', 'trinitite', 'scorched_concrete'}
def spun(model):
    return [{'model': model}, {'model': model, 'y': 90}, {'model': model, 'y': 180}, {'model': model, 'y': 270}]
for b in simple:
    w(f'{A}/models/block/{b}.json', {'parent': 'minecraft:block/cube_all', 'textures': {'all': f'groundzero:block/{b}'}})
    w(f'{A}/blockstates/{b}.json', {'variants': {'': spun(f'groundzero:block/{b}') if b in ROTATE else {'model': f'groundzero:block/{b}'}}})
    w(f'{A}/items/{b}.json', {'model': {'type': 'minecraft:model', 'model': f'groundzero:block/{b}'}})
    w(f'{A}/models/item/{b}.json', {'parent': f'groundzero:block/{b}'})
w(f'{A}/models/item/charred_log.json', {'parent': 'groundzero:block/charred_log'})
w(f'{A}/models/item/ash.json', {'parent': 'groundzero:block/ash_height2'})
w(f'{A}/models/item/rubble.json', {'parent': 'groundzero:block/rubble_height2'})
w(f'{A}/models/item/trinitite_layer.json', {'parent': 'groundzero:block/trinitite_layer_height2'})
w(f'{A}/models/block/charred_log.json', {'parent': 'minecraft:block/cube_column', 'textures': {'end': 'groundzero:block/charred_log_top', 'side': 'groundzero:block/charred_log'}})
w(f'{A}/models/block/charred_log_horizontal.json', {'parent': 'minecraft:block/cube_column_horizontal', 'textures': {'end': 'groundzero:block/charred_log_top', 'side': 'groundzero:block/charred_log'}})
w(f'{A}/blockstates/charred_log.json', {'variants': {
    'axis=x': {'model': 'groundzero:block/charred_log_horizontal', 'x': 90, 'y': 90},
    'axis=y': {'model': 'groundzero:block/charred_log'},
    'axis=z': {'model': 'groundzero:block/charred_log_horizontal', 'x': 90}}})
w(f'{A}/items/charred_log.json', {'model': {'type': 'minecraft:model', 'model': 'groundzero:block/charred_log'}})
for b in ('ash', 'rubble', 'trinitite_layer'):
    variants = {}
    for n in range(1, 9):
        h = n * 2
        if n < 8:
            w(f'{A}/models/block/{b}_height{h}.json', {'parent': f'minecraft:block/snow_height{h}',
                                                     'textures': {'particle': f'groundzero:block/{b}', 'texture': f'groundzero:block/{b}'}})
            variants[f'layers={n}'] = spun(f'groundzero:block/{b}_height{h}')
        else:
            w(f'{A}/models/block/{b}_block.json', {'parent': 'minecraft:block/cube_all', 'textures': {'all': f'groundzero:block/{b}'}})
            variants['layers=8'] = spun(f'groundzero:block/{b}_block')
    w(f'{A}/blockstates/{b}.json', {'variants': variants})
    w(f'{A}/items/{b}.json', {'model': {'type': 'minecraft:model', 'model': f'groundzero:block/{b}_height2'}})

# loot: blocks drop themselves; ash and rubble drop nothing
for b in simple + ['charred_log', 'trinitite_layer']:
    w(f'{D}/loot_table/blocks/{b}.json', {'type': 'minecraft:block', 'pools': [{'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': f'groundzero:{b}'}],
                                                                          'condition': {'type': 'minecraft:survives_explosion'}}]})
    w(f'{D120}/loot_tables/blocks/{b}.json', {'type': 'minecraft:block', 'pools': [{'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': f'groundzero:{b}'}],
                                                                              'conditions': [{'condition': 'minecraft:survives_explosion'}]}]})

# ---- weapon icons, drawn from the same outlines as the 3D models ----------------------------------
shapes = json.load(open(f'{A}/shapes.json'))
I = f'{A}/textures/item'
for wid, s in shapes.items():
    if wid.startswith('_'):
        continue
    N = 64
    img = Image.new('RGBA', (N, N), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    p = s.get('paint', {})
    base = tuple(int(p.get('base', '#777777')[i:i + 2], 16) for i in (1, 3, 5))
    if 'sphere' in s:
        d.ellipse([8, 8, 56, 56], fill=base + (255,), outline=shade(base, 0.5) + (255,))
        rnd = random.Random(1)
        for _ in range(26):
            a, rr = rnd.random() * 6.283, rnd.random() * 20
            x, y = 32 + rr * math.cos(a), 32 + rr * math.sin(a)
            d.rectangle([x - 2, y - 2, x + 2, y + 2], fill=(43, 42, 39, 255))
        d.ellipse([14, 12, 30, 24], fill=shade(base, 1.3) + (120,))
    else:
        L = s['lathe'][-1][0]
        maxr = max(r for _, r in s['lathe'])
        for f in s.get('fins', []):
            maxr = max(maxr, f['r1'] * 0.75)
        for b in s.get('box', []):
            maxr = max(maxr, b['half'])
        scale = min(56 / L, 24 / max(maxr, 0.01))
        # drawn diagonally, nose to the upper right like vanilla tools
        ang = -math.radians(45)
        ca, sa = math.cos(ang), math.sin(ang)

        def tp(x, y):
            x = (x - L / 2) * scale
            y = y * scale
            return (32 + x * ca - y * sa, 32 + x * sa + y * ca)

        def poly(pts, col):
            d.polygon([tp(-x + L, y) for x, y in pts], fill=col + (255,), outline=shade(col, 0.55) + (255,))

        for f in s.get('fins', []):
            sw = f.get('sweep', 0)
            ox0 = f['x0'] + (f['x1'] - f['x0']) * sw
            r1 = f['r1'] * 0.8
            poly([(f['x0'], f['r0']), (f['x1'], f['r0']), (f['x1'], r1), (ox0, r1)], shade(base, 0.8))
            poly([(f['x0'], -f['r0']), (f['x1'], -f['r0']), (f['x1'], -r1), (ox0, -r1)], shade(base, 0.8))
        for b in s.get('box', []):
            poly([(b['x0'], b['half']), (b['x1'], b['half']), (b['x1'], -b['half']), (b['x0'], -b['half'])], shade(base, 0.7))
            poly([(b['x0'] + 0.05, b['half'] - 0.08), (b['x1'] - 0.05, b['half'] - 0.08), (b['x1'] - 0.05, -b['half'] + 0.08),
                  (b['x0'] + 0.05, -b['half'] + 0.08)], shade(base, 0.45))
        top = [(x, r) for x, r in s['lathe']]
        bot = [(x, -r) for x, r in reversed(s['lathe'])]
        poly(top + bot, base)
        # a highlight along the top of the casing
        hl = [(x, r * 0.55) for x, r in s['lathe']] + [(x, r * 0.25) for x, r in reversed(s['lathe'])]
        d.polygon([tp(-x + L, y) for x, y in hl], fill=shade(base, 1.22) + (255,))
        for b in p.get('bands', []):
            x0, x1 = b[0], b[1]
            col = tuple(int(b[2][i:i + 2], 16) for i in (1, 3, 5))
            pts = [(x, r) for x, r in s['lathe'] if x0 <= x <= x1]
            rr = max([r for x, r in s['lathe'] if x <= x1] or [0.1])
            poly([(x0, rr * 0.98), (x1, rr * 0.98), (x1, -rr * 0.98), (x0, -rr * 0.98)], col)
    img = img.resize((32, 32), Image.LANCZOS)
    save(img, f'{I}/{wid}.png')
    w(f'{A}/models/item/{wid}.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': f'groundzero:item/{wid}'}})
    w(f'{A}/items/{wid}.json', {'model': {'type': 'minecraft:model', 'model': f'groundzero:item/{wid}'}})

# ---- data: damage types and their tags (same format on both versions) --------------------------------
_w = w
def w(path, obj):
    _w(path, obj)
    if path.startswith(R + '/data/'):
        _w(path.replace(R, R120, 1), obj)
w(f'{D}/damage_type/vaporized.json', {'message_id': 'groundzero.vaporized', 'exhaustion': 0.0, 'scaling': 'never', 'effects': 'burning'})
w(f'{D}/damage_type/thermal_flash.json', {'message_id': 'groundzero.thermal_flash', 'exhaustion': 0.1, 'scaling': 'never', 'effects': 'burning'})
w(f'{D}/damage_type/blast_wave.json', {'message_id': 'groundzero.blast_wave', 'exhaustion': 0.1, 'scaling': 'never'})
w(f'{D}/damage_type/overpressure.json', {'message_id': 'groundzero.overpressure', 'exhaustion': 0.1, 'scaling': 'never'})
w(f'{D}/damage_type/radiation.json', {'message_id': 'groundzero.radiation', 'exhaustion': 0.0, 'scaling': 'never'})
MT = f'{R}/data/minecraft/tags/damage_type'
w(f'{MT}/is_fire.json', {'replace': False, 'values': ['groundzero:thermal_flash', 'groundzero:vaporized']})
w(f'{MT}/is_explosion.json', {'replace': False, 'values': ['groundzero:overpressure', 'groundzero:blast_wave']})
w(f'{MT}/bypasses_armor.json', {'replace': False, 'values': ['groundzero:radiation', 'groundzero:vaporized', 'groundzero:thermal_flash', 'groundzero:overpressure']})
w(f'{MT}/bypasses_shield.json', {'replace': False, 'values': ['groundzero:radiation', 'groundzero:vaporized', 'groundzero:thermal_flash', 'groundzero:overpressure', 'groundzero:blast_wave']})
w(f'{MT}/bypasses_cooldown.json', {'replace': False, 'values': ['groundzero:radiation', 'groundzero:vaporized', 'groundzero:thermal_flash', 'groundzero:overpressure', 'groundzero:blast_wave']})
w(f'{MT}/bypasses_enchantments.json', {'replace': False, 'values': ['groundzero:radiation', 'groundzero:vaporized']})
w(f'{MT}/bypasses_resistance.json', {'replace': False, 'values': ['groundzero:radiation', 'groundzero:vaporized']})
# Corpse Decay: nothing is left of anything caught inside the fireball (only its shadow)
w(f'{R}/data/corpsedecay/tags/damage_type/leaves_no_body.json', {'replace': False, 'values': ['groundzero:vaporized']})

# tools: shovels dig ash, rubble and baked earth; pickaxes the stone; axes the charred wood
for folder, root in (('block', R), ('blocks', R120)):
    T_ = f'{root}/data/minecraft/tags/{folder}/mineable'
    _w(f'{T_}/shovel.json', {'replace': False, 'values': ['groundzero:ash', 'groundzero:rubble', 'groundzero:scorched_earth']})
    _w(f'{T_}/pickaxe.json', {'replace': False, 'values': ['groundzero:scorched_stone', 'groundzero:scorched_cobblestone', 'groundzero:scorched_stone_bricks',
                                                          'groundzero:scorched_bricks', 'groundzero:scorched_concrete', 'groundzero:trinitite', 'groundzero:trinitite_layer']})
    _w(f'{T_}/axe.json', {'replace': False, 'values': ['groundzero:charred_log', 'groundzero:charred_planks']})
w = _w
# ---- language ------------------------------------------------------------------------------------
lang = {
    'itemGroup.groundzero.weapons': 'Ground Zero',
    'entity.groundzero.bomb': 'Nuclear weapon',
    'entity.groundzero.flash_shadow': 'Flash shadow',
    'block.groundzero.scorched_earth': 'Scorched Earth',
    'block.groundzero.charred_log': 'Charred Log',
    'block.groundzero.charred_planks': 'Charred Planks',
    'block.groundzero.scorched_stone': 'Scorched Stone',
    'block.groundzero.scorched_cobblestone': 'Scorched Cobblestone',
    'block.groundzero.scorched_stone_bricks': 'Scorched Stone Bricks',
    'block.groundzero.scorched_bricks': 'Scorched Bricks',
    'block.groundzero.scorched_concrete': 'Scorched Concrete',
    'block.groundzero.trinitite': 'Trinitite',
    'block.groundzero.ash': 'Ash',
    'block.groundzero.trinitite_layer': 'Trinitite Layer',
    'item.groundzero.screwdriver': 'Screwdriver',
    'item.groundzero.plutonium_core': 'Plutonium Core',
    'item.groundzero.beryllium_shell': 'Beryllium Reflector Hemisphere',
    'block.groundzero.rubble': 'Rubble',
    'death.attack.groundzero.vaporized': '%1$s was vaporized in the fireball',
    'death.attack.groundzero.thermal_flash': '%1$s was burned by the flash',
    'death.attack.groundzero.blast_wave': '%1$s was thrown by the blast',
    'death.attack.groundzero.overpressure': '%1$s was crushed by the shockwave',
    'death.attack.groundzero.radiation': '%1$s died of radiation sickness',
    'subtitles.groundzero.geiger': 'Geiger counter clicks',
    'item.groundzero.geiger_counter': 'Geiger Counter (CD V-700)',
    'item.groundzero.geiger_counter.desc': 'Clicks for every count. Reads to 50 mR/h; jams in heavy fallout.',
    'item.groundzero.survey_meter': 'Survey Meter (CD V-715)',
    'item.groundzero.survey_meter.desc': 'Ion chamber, 0-500 R/h. The one to trust after an attack.',
    'item.groundzero.dosimeter': 'Pocket Dosimeter (CD V-742)',
    'item.groundzero.dosimeter.desc': 'Shows the total dose you have taken, 0-200 R.',
    'subtitles.groundzero.boom': 'Nuclear detonation',
    'subtitles.groundzero.wind': 'Blast wind',
    'subtitles.groundzero.rumble': 'Rumbling',
    'subtitles.groundzero.switch': 'Switch clicks',
}
names = {'gadget': 'The Gadget (Trinity)', 'little_boy': 'Little Boy', 'fat_man': 'Fat Man', 'mk17': 'Mark 17', 'tsar_bomba': 'Tsar Bomba',
         'b61': 'B61', 'b83': 'B83', 'w76': 'W76 Warhead (Mk4)', 'w88': 'W88 Warhead (Mk5)', 'w87': 'W87 Warhead (Mk21)',
         'w9': 'W9 280mm Atomic Shell', 'w48': 'W48 155mm Atomic Shell', 'm388': 'M388 Davy Crockett', 'sadm': 'SADM Backpack Nuke'}
for k, v in names.items():
    lang[f'item.groundzero.{k}'] = v
w(f'{A}/lang/en_us.json', lang)
print('assets written')

# ---- launcher icons ----------------------------------------------------------------------------------
def launcher(name, barrel, body, length, thick):
    img = Image.new('RGBA', (64, 64), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    ang = -math.radians(35)
    ca, sa = math.cos(ang), math.sin(ang)
    def tp(x, y):
        return (32 + x * ca - y * sa, 34 + x * sa + y * ca)
    def rect(x0, y0, x1, y1, col):
        d.polygon([tp(x0, y0), tp(x1, y0), tp(x1, y1), tp(x0, y1)], fill=col + (255,), outline=shade(col, 0.5) + (255,))
    rect(-length / 2, -thick, length / 2, thick, barrel)
    rect(-length / 2 + 4, thick, -length / 2 + 16, thick + 6, body)
    rect(-4, thick, 2, thick + 14, shade(body, 0.8))
    rect(-length / 2, -thick - 1, -length / 2 + 3, thick + 1, shade(barrel, 0.7))
    img = img.resize((32, 32), Image.LANCZOS)
    save(img, f'{I}/{name}.png')
    w(f'{A}/models/item/{name}.json', {'parent': 'minecraft:item/handheld', 'textures': {'layer0': f'groundzero:item/{name}'}})
    w(f'{A}/items/{name}.json', {'model': {'type': 'minecraft:model', 'model': f'groundzero:item/{name}'}})

launcher('davy_crockett', (88, 96, 62), (60, 66, 44), 44, 4)
launcher('atomic_cannon', (80, 88, 60), (56, 62, 42), 58, 5)
lang = json.load(open(f'{A}/lang/en_us.json'))
lang['item.groundzero.davy_crockett'] = 'Davy Crockett M28 Launcher'
lang['item.groundzero.atomic_cannon'] = 'M65 Atomic Cannon'
w(f'{A}/lang/en_us.json', lang)
exec(open('tools/textures.py').read())
exec(open('tools/make_demon_core.py').read())
exec(open('tools/make_radiation.py').read())
exec(open('tools/make_power.py').read())
