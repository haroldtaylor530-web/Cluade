"""The nuclear fuel cycle: ore, plant blocks, materials, worldgen, recipes and language. Run from the repo root."""
import json, math, os, random
import numpy as np
from PIL import Image, ImageDraw

A = 'common/resources/assets/groundzero'
R = 'neoforge-26.4/src/main/resources'
R120 = 'forge-1.20.1/src/main/resources'
D, D120 = f'{R}/data/groundzero', f'{R120}/data/groundzero'
BT, IT = f'{A}/textures/block', f'{A}/textures/item'
os.makedirs(BT, exist_ok=True); os.makedirs(IT, exist_ok=True)


def w(p, o):
    os.makedirs(os.path.dirname(p), exist_ok=True)
    json.dump(o, open(p, 'w'), indent=2)


def rgb(h):
    h = h.lstrip('#')
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))


def noise(seed, base, var, size=16):
    rnd = np.random.default_rng(seed)
    a = np.zeros((size, size, 3))
    n = rnd.normal(0, 1, (size, size))
    # a little smoothing so it reads as stone, not static
    n = (n + np.roll(n, 1, 0) * 0.5 + np.roll(n, 1, 1) * 0.5) / 2
    for c in range(3):
        a[:, :, c] = base[c] + n * var
    return a


def img(a):
    return Image.fromarray(np.clip(a, 0, 255).astype(np.uint8), 'RGB').convert('RGBA')


STONE = rgb('7d7d7d')
DEEP = rgb('4d4d52')


def ore(name, seed, base, specks, var=10):
    a = noise(seed, base, var)
    rnd = random.Random(seed)
    for (col, n, size) in specks:
        for _ in range(n):
            x, y = rnd.randrange(1, 14), rnd.randrange(1, 14)
            for dx in range(size):
                for dy in range(size):
                    if rnd.random() < 0.8:
                        a[(y + dy) % 16, (x + dx) % 16] = np.array(col) * (0.85 + 0.3 * rnd.random())
    img(a).save(f'{BT}/{name}.png')


# pitchblende: black, pitchy lumps, crusted yellow where it has weathered (uranophane, carnotite)
# with a little orange gummite
ore('uranium_ore', 11, STONE, [(rgb('1c1c1a'), 6, 2), (rgb('e8c832'), 7, 1), (rgb('d4a426'), 4, 1), (rgb('c8742a'), 2, 1)])
ore('deepslate_uranium_ore', 12, DEEP, [(rgb('121211'), 6, 2), (rgb('e8c832'), 7, 1), (rgb('d4a426'), 4, 1), (rgb('c8742a'), 2, 1)], 8)
# spodumene in pegmatite: long greyish-white to pale lilac laths in coarse white feldspar and
# quartz, with flakes of black and silvery mica
a = noise(13, rgb('a19c95'), 8)
rnd = random.Random(13)
for _ in range(10):
    x, y = rnd.randrange(16), rnd.randrange(16)
    a[y, x] = rgb('e6e1d8'); a[y, (x + 1) % 16] = rgb('d9d3c8')  # feldspar
for _ in range(4):
    x, y = rnd.randrange(0, 14), rnd.randrange(0, 12)
    col = rgb('cdbfd0') if rnd.random() < 0.5 else rgb('c9c6bd')
    for k in range(5):
        a[(y + k) % 16, (x + k // 2) % 16] = col
        a[(y + k) % 16, (x + 1 + k // 2) % 16] = np.array(col) * 0.92
for _ in range(5):
    x, y = rnd.randrange(16), rnd.randrange(16)
    a[y, x] = rgb('232120') if rnd.random() < 0.6 else rgb('c8c8c0')  # biotite, muscovite
img(a).save(f'{BT}/spodumene_ore.png')
# nuclear graphite: a machined block, dark grey with a dull metallic sheen, bored through the
# middle for a channel or rod as in an RBMK stack
a = noise(14, rgb('3a3b3d'), 4)
yy0, xx0 = np.mgrid[0:16, 0:16]
a += ((xx0 + yy0) % 7 == 0)[..., None] * 8
for i in range(16):
    a[i, 0] = a[0, i] = rgb('4c4d50')
    a[i, 15] = a[15, i] = rgb('232425')
rr = np.hypot(xx0 - 7.5, yy0 - 7.5)
a[(rr < 1.8)] = np.array(rgb('1a1a1b'))
a[(rr >= 1.8) & (rr < 2.5)] = np.array(rgb('555659'))
img(a).save(f'{BT}/graphite_block.png')
# containment: reinforced concrete
a = noise(15, rgb('9a9a94'), 6)
rnd = random.Random(15)
for _ in range(14):
    a[rnd.randrange(16), rnd.randrange(16)] -= 22
for i in range(16):
    a[0, i] = a[i, 0] = rgb('7f7f7a')
for x, y in [(3, 3), (12, 3), (3, 12), (12, 12)]:
    a[y, x] = rgb('5c5c58')
img(a).save(f'{BT}/reactor_casing.png')
# corium: what the Elephant's Foot looks like - a dark brown-black glassy lava that ran and set,
# full of bubbles and specks of metal; cold, it does not glow
a = noise(16, rgb('2b2320'), 6)
rnd = random.Random(16)
for y in range(16):
    for x in range(16):
        a[y, x] += 10 * math.sin((y + 0.4 * x + rnd.random()) * 0.9)  # flow lines
for _ in range(9):
    x, y = rnd.randrange(16), rnd.randrange(16)
    a[y, x] = rgb('120e0c'); a[y, (x + 1) % 16] = rgb('4a3e36')  # bubble with a lit rim
for _ in range(5):
    a[rnd.randrange(16), rnd.randrange(16)] = rgb('7a6a58')  # metal specks
img(a).save(f'{BT}/corium.png')


# ---- plant blocks: steel cabinets, each with its own face --------------------------------------
STEEL, DARK, LIGHT = rgb('8e9499'), rgb('5d6267'), rgb('b8bec3')


def cabinet(seed, base=STEEL):
    a = noise(seed, base, 3)
    for i in range(16):
        a[0, i] = a[i, 0] = np.array(LIGHT)
        a[15, i] = a[i, 15] = np.array(DARK)
    for x, y in [(1, 1), (14, 1), (1, 14), (14, 14)]:
        a[y, x] = np.array(DARK)
    return a


def rect(a, x0, y0, x1, y1, col):
    a[y0:y1 + 1, x0:x1 + 1] = np.array(col)


def stripe(a, y, col=rgb('e0b21e')):
    for x in range(1, 15):
        a[y, x] = np.array(col if (x // 2) % 2 == 0 else rgb('202020'))


def save(a, name):
    img(a).save(f'{BT}/{name}.png')


# ore mill: a crushing drum behind a grille
a = cabinet(21)
rect(a, 3, 4, 12, 11, rgb('3a3d40'))
for y in range(4, 12, 2):
    rect(a, 3, y, 12, y, rgb('6e7378'))
stripe(a, 14)
save(a, 'ore_mill_side')
a = cabinet(22); rect(a, 4, 4, 11, 11, rgb('4c4f52')); rect(a, 6, 6, 9, 9, rgb('d6b43a')); save(a, 'ore_mill_top')
# conversion plant: pipework and a hazard band (hydrofluoric acid, fluorine)
a = cabinet(23)
for x in (4, 8, 12):
    rect(a, x - 1, 2, x, 13, rgb('c9ccd0'))
    rect(a, x - 1, 6, x, 6, rgb('3b6fa8'))
rect(a, 2, 9, 13, 10, rgb('c9ccd0'))
stripe(a, 13)
save(a, 'conversion_plant_side')
a = cabinet(24); rect(a, 3, 3, 6, 6, rgb('c9ccd0')); rect(a, 9, 9, 12, 12, rgb('c9ccd0')); save(a, 'conversion_plant_top')
# gas centrifuge: a tall polished rotor casing
a = np.zeros((16, 16, 3))
for x in range(16):
    t = math.cos((x - 7.5) / 8 * math.pi / 2)
    a[:, x] = np.array(rgb('70777e')) + t * 80
for y in (0, 15):
    a[y, :] = np.array(rgb('3d4247'))
a[2, :] = a[13, :] = np.array(rgb('4a5056'))
save(a, 'gas_centrifuge_side')
a = cabinet(25, rgb('5a6066'))
yy, xx = np.mgrid[0:16, 0:16]
r = np.hypot(xx - 7.5, yy - 7.5)
a[r < 6.5] = np.array(rgb('b8bec3')); a[r < 5.5] = np.array(rgb('969ca2')); a[r < 1.6] = np.array(rgb('2c2f33'))
save(a, 'gas_centrifuge_top')
# fuel fabricator: a pellet press behind a window
a = cabinet(26)
rect(a, 3, 3, 12, 9, rgb('2c3034'))
rect(a, 7, 3, 8, 6, rgb('aab0b6'))
for x in range(4, 12, 2):
    a[9, x] = np.array(rgb('6b6f3a'))
rect(a, 3, 12, 12, 13, rgb('3f6d3a'))
save(a, 'fuel_fabricator_side')
a = cabinet(27); rect(a, 5, 5, 10, 10, rgb('aab0b6')); save(a, 'fuel_fabricator_top')
# reprocessing: a hot cell behind thick lead glass
a = cabinet(28, rgb('7b8087'))
rect(a, 2, 2, 13, 10, rgb('3e5a4c'))
rect(a, 3, 3, 12, 9, rgb('5c8a70'))
for i in range(4):
    a[4 + i, 5 + i] = np.array(rgb('8fc4a6'))
rect(a, 3, 12, 5, 13, rgb('1e1e1e')); rect(a, 10, 12, 12, 13, rgb('1e1e1e'))
save(a, 'reprocessing_plant_side')
a = cabinet(29, rgb('7b8087')); stripe(a, 7); save(a, 'reprocessing_plant_top')
# fuel channel: a zirconium pressure tube, the fuel pins seen from the top
a = noise(30, rgb('a7a59c'), 4)
for x in (0, 15):
    a[:, x] = np.array(rgb('6f6d66'))
for y in (3, 12):
    a[y, :] = np.array(rgb('86847c'))
save(a, 'fuel_channel_side')
a = cabinet(31, rgb('6f6d66'))
a[r < 7] = np.array(rgb('4a4842'))
for (px, py) in [(7.5, 7.5), (4.5, 7.5), (10.5, 7.5), (7.5, 4.5), (7.5, 10.5), (5.5, 5.5), (9.5, 9.5), (5.5, 9.5), (9.5, 5.5)]:
    a[np.hypot(xx - px, yy - py) < 1.2] = np.array(rgb('b6b2a6'))
save(a, 'fuel_channel_top')
# control rod: the drive housing with a boron-carbide black and yellow band
a = cabinet(32, rgb('9a9ea2'))
rect(a, 5, 1, 10, 14, rgb('2a2a2a'))
rect(a, 6, 1, 9, 14, rgb('3d3d3d'))
stripe(a, 7); stripe(a, 8)
save(a, 'control_rod_side')
a = cabinet(33, rgb('9a9ea2'))
rect(a, 7, 2, 8, 13, rgb('202020')); rect(a, 2, 7, 13, 8, rgb('202020'))
save(a, 'control_rod_top')
# controller: a desk of dials and lamps
a = cabinet(34, rgb('7f8a7a'))
for i, (x, y) in enumerate([(3, 3), (7, 3), (11, 3)]):
    d = np.hypot(xx - x - 0.5, yy - y - 0.5)
    a[d < 2] = np.array(rgb('e6e2d2')); a[y, x] = np.array(rgb('1a1a1a'))
for i, x in enumerate(range(3, 13, 2)):
    a[8, x] = np.array([rgb('3fbf4f'), rgb('3fbf4f'), rgb('e0b21e'), rgb('3fbf4f'), rgb('d03a2a')][i])
rect(a, 3, 11, 12, 13, rgb('2a2e2a'))
rect(a, 11, 11, 12, 13, rgb('c42a1e'))  # the AZ-5 button
save(a, 'reactor_controller_side')
a = cabinet(35, rgb('7f8a7a')); rect(a, 3, 3, 12, 12, rgb('5b6458')); save(a, 'reactor_controller_top')
# turbine: casing with the rotor's ribs showing
a = cabinet(36, rgb('5f7a8c'))
for x in range(2, 14, 3):
    rect(a, x, 2, x, 13, rgb('46596a'))
rect(a, 1, 7, 14, 8, rgb('b8bec3'))
save(a, 'turbine_side')
a = cabinet(37, rgb('5f7a8c'))
for k in range(8):
    ang = k * math.pi / 4
    for t in range(1, 7):
        a[int(round(7.5 + t * math.sin(ang))), int(round(7.5 + t * math.cos(ang)))] = np.array(rgb('c9ccd0'))
save(a, 'turbine_top')

PLANT = ['ore_mill', 'conversion_plant', 'gas_centrifuge', 'fuel_fabricator', 'reprocessing_plant', 'fuel_channel', 'control_rod',
         'reactor_controller', 'turbine']
SIMPLE = ['uranium_ore', 'deepslate_uranium_ore', 'spodumene_ore', 'graphite_block', 'reactor_casing', 'corium']
for b in SIMPLE:
    w(f'{A}/models/block/{b}.json', {'parent': 'minecraft:block/cube_all', 'textures': {'all': f'groundzero:block/{b}'}})
for b in PLANT:
    w(f'{A}/models/block/{b}.json', {'parent': 'minecraft:block/cube_bottom_top',
                                     'textures': {'side': f'groundzero:block/{b}_side', 'top': f'groundzero:block/{b}_top', 'bottom': f'groundzero:block/{b}_top'}})
for b in SIMPLE + PLANT:
    w(f'{A}/blockstates/{b}.json', {'variants': {'': {'model': f'groundzero:block/{b}'}}})
    w(f'{A}/models/item/{b}.json', {'parent': f'groundzero:block/{b}'})
    w(f'{A}/items/{b}.json', {'model': {'type': 'minecraft:model', 'model': f'groundzero:block/{b}'}})


# ---- item icons ----------------------------------------------------------------------------------
def icon_img(name, im):
    im.save(f'{IT}/{name}.png')
    w(f'{A}/models/item/{name}.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': f'groundzero:item/{name}'}})
    w(f'{A}/items/{name}.json', {'model': {'type': 'minecraft:model', 'model': f'groundzero:item/{name}'}})


def shade(c, f):
    return tuple(max(0, min(255, int(v * f))) for v in c) + (255,)


def chunk(name, base, speck, seed):
    im = Image.new('RGBA', (16, 16))
    rnd = random.Random(seed)
    pts = [(3, 6), (6, 3), (11, 4), (13, 8), (11, 12), (6, 13), (3, 10)]
    d = ImageDraw.Draw(im)
    d.polygon(pts, fill=shade(base, 1), outline=shade(base, 0.55))
    for _ in range(14):
        x, y = rnd.randrange(4, 12), rnd.randrange(4, 12)
        if im.getpixel((x, y))[3]:
            im.putpixel((x, y), shade(speck if rnd.random() < 0.5 else base, 0.8 + 0.5 * rnd.random()))
    d.line([(6, 4), (11, 5)], fill=shade(base, 1.4))
    icon_img(name, im)


def ingot(name, base):
    im = Image.new('RGBA', (16, 16))
    d = ImageDraw.Draw(im)
    d.polygon([(2, 10), (7, 5), (14, 5), (14, 7), (9, 12), (2, 12)], fill=shade(base, 0.75))
    d.polygon([(2, 10), (7, 5), (14, 5), (9, 10)], fill=shade(base, 1.1))
    d.line([(7, 6), (12, 6)], fill=shade(base, 1.45))
    d.line([(2, 12), (9, 12), (14, 7)], fill=shade(base, 0.45))
    icon_img(name, im)


def pile(name, base):
    im = Image.new('RGBA', (16, 16))
    d = ImageDraw.Draw(im)
    d.ellipse([2, 6, 13, 14], fill=shade(base, 0.8))
    d.ellipse([4, 4, 11, 11], fill=shade(base, 1.0))
    d.ellipse([6, 5, 8, 7], fill=shade(base, 1.3))
    rnd = random.Random(name)
    for _ in range(10):
        x, y = rnd.randrange(3, 13), rnd.randrange(6, 14)
        if im.getpixel((x, y))[3]:
            im.putpixel((x, y), shade(base, 0.6 + 0.6 * rnd.random()))
    icon_img(name, im)


def cylinder(name, band):
    # a 48Y UF6 cylinder: a steel tank on its side, painted band for the grade
    im = Image.new('RGBA', (16, 16))
    d = ImageDraw.Draw(im)
    body = rgb('a9afb5')
    d.rounded_rectangle([1, 5, 14, 11], radius=3, fill=shade(body, 1), outline=shade(body, 0.5))
    d.line([(3, 6), (12, 6)], fill=shade(body, 1.3))
    d.line([(3, 10), (12, 10)], fill=shade(body, 0.7))
    if band:
        d.rectangle([6, 5, 8, 11], fill=shade(band, 1))
        d.line([(6, 6), (8, 6)], fill=shade(band, 1.3))
    d.rectangle([13, 7, 14, 8], fill=shade(rgb('5a5f64'), 1))
    icon_img(name, im)


def assembly(name, rods, end, glow=None):
    im = Image.new('RGBA', (16, 16))
    d = ImageDraw.Draw(im)
    # a bundle of fuel pins seen at an angle
    for k in range(4):
        x0 = 3 + k * 2
        d.line([(x0, 13), (x0 + 6, 2)], fill=shade(rods, 0.8 + 0.12 * k), width=2)
    d.polygon([(2, 12), (10, 12), (11, 14), (3, 14)], fill=shade(end, 1))
    d.polygon([(8, 1), (15, 1), (14, 3), (8, 3)], fill=shade(end, 1))
    if glow:
        px = im.load()
        for y in range(16):
            for x in range(16):
                p = px[x, y]
                if p[3]:
                    px[x, y] = tuple(int(p[i] * 0.6 + glow[i] * 0.4) for i in range(3)) + (255,)
    icon_img(name, im)


def sphere(name, base, ring=None):
    im = Image.new('RGBA', (16, 16))
    a = np.zeros((16, 16, 4))
    for y in range(16):
        for x in range(16):
            dx, dy = (x - 7.5) / 6.5, (y - 7.5) / 6.5
            r2 = dx * dx + dy * dy
            if r2 <= 1:
                z = math.sqrt(1 - r2)
                l = max(0.25, 0.35 + 0.75 * (z * 0.7 - dx * 0.35 - dy * 0.45))
                c = shade(base, l)
                if ring and (abs(dx) < 0.12 or abs(dy) < 0.12 or abs(abs(dx) - abs(dy)) < 0.1):
                    c = shade(ring, l)
                a[y, x] = c
    icon_img(name, Image.fromarray(a.astype(np.uint8), 'RGBA'))


def drum(name, base, mark):
    im = Image.new('RGBA', (16, 16))
    d = ImageDraw.Draw(im)
    d.rectangle([3, 3, 12, 14], fill=shade(base, 1), outline=shade(base, 0.5))
    d.ellipse([3, 1, 12, 5], fill=shade(base, 1.2), outline=shade(base, 0.5))
    for y in (7, 11):
        d.line([(3, y), (12, y)], fill=shade(base, 0.7))
    # the trefoil, reduced to its three blades
    cx, cy = 7.5, 9
    for k in range(3):
        a0 = k * 2 * math.pi / 3 - math.pi / 2
        d.pieslice([cx - 3, cy - 3, cx + 3, cy + 3], math.degrees(a0) - 30, math.degrees(a0) + 30, fill=shade(mark, 1))
    d.point((7, 9), fill=shade(base, 1))
    icon_img(name, im)


def bottle(name, liquid):
    im = Image.new('RGBA', (16, 16))
    d = ImageDraw.Draw(im)
    glass = (220, 230, 235, 170)
    d.rectangle([6, 1, 9, 4], fill=glass)
    d.rectangle([6, 0, 9, 1], fill=(120, 90, 60, 255))
    d.ellipse([3, 4, 12, 14], fill=glass)
    d.ellipse([4, 7, 11, 13], fill=shade(liquid, 1))
    d.point((5, 7), fill=(255, 255, 255, 255))
    icon_img(name, im)


def lens(name):
    im = Image.new('RGBA', (16, 16))
    d = ImageDraw.Draw(im)
    hexa = [(7.5 + 6.5 * math.cos(k * math.pi / 3), 7.5 + 6.5 * math.sin(k * math.pi / 3)) for k in range(6)]
    d.polygon(hexa, fill=shade(rgb('c8a35a'), 1), outline=shade(rgb('c8a35a'), 0.5))
    inner = [(7.5 + 3.4 * math.cos(k * math.pi / 3), 7.5 + 3.4 * math.sin(k * math.pi / 3)) for k in range(6)]
    d.polygon(inner, fill=shade(rgb('8c8d88'), 1))  # the slow explosive (grey Baratol) set into the fast (tan Composition B)
    d.point((7, 7), fill=(30, 30, 30, 255))
    icon_img(name, im)


def capsule(name, base, band):
    im = Image.new('RGBA', (16, 16))
    d = ImageDraw.Draw(im)
    d.rounded_rectangle([4, 1, 11, 14], radius=3, fill=shade(base, 1), outline=shade(base, 0.45))
    d.line([(6, 3), (6, 12)], fill=shade(base, 1.35))
    d.rectangle([4, 6, 11, 9], fill=shade(band, 1))
    icon_img(name, im)


def cyl(name, length, rad, label):
    # UF6 cylinders lie on their side: plain steel with stiffening rings and a valve at one end.
    # The size tells the grade: big 48Y for natural and tails, 30B for enriched, small 5A for HEU
    im = Image.new('RGBA', (16, 16))
    d = ImageDraw.Draw(im)
    body = rgb('b8bcbf')
    x0, x1 = 8 - length // 2, 8 + length // 2 - 1
    y0, y1 = 8 - rad, 8 + rad - 1
    d.rounded_rectangle([x0, y0, x1, y1], radius=max(1, rad - 1), fill=shade(body, 1), outline=shade(body, 0.5))
    d.line([(x0 + 1, y0 + 1), (x1 - 1, y0 + 1)], fill=shade(body, 1.25))
    d.line([(x0 + 1, y1 - 1), (x1 - 1, y1 - 1)], fill=shade(body, 0.75))
    if length >= 10:
        for rx in (x0 + length // 3, x1 - length // 3):
            d.line([(rx, y0), (rx, y1)], fill=shade(body, 0.7))
    d.rectangle([x1, 7, x1 + 1, 8], fill=shade(rgb('7a5a2a'), 1))  # brass valve
    if label:
        d.rectangle([x0 + 2, y0 + 2, x0 + 3, y0 + 3], fill=shade(label, 1))  # the placard
    icon_img(name, im)


def button(name, base, tarnish=None):
    # metal from a reduction bomb comes out as a squat cast button
    im = Image.new('RGBA', (16, 16))
    d = ImageDraw.Draw(im)
    d.rectangle([2, 7, 13, 11], fill=shade(base, 0.7))
    d.ellipse([2, 9, 13, 13], fill=shade(base, 0.6))
    d.ellipse([2, 4, 13, 9], fill=shade(base, 1.05))
    d.ellipse([5, 5, 9, 7], fill=shade(base, 1.35))
    if tarnish:
        rnd = random.Random(name)
        for _ in range(16):
            x, y = rnd.randrange(2, 14), rnd.randrange(4, 13)
            if im.getpixel((x, y))[3]:
                im.putpixel((x, y), shade(tarnish, 0.8 + 0.4 * rnd.random()))
    icon_img(name, im)


def pwr(name, end, dull=False, mark=None):
    # a PWR assembly: a tall square bundle of zircaloy rods held by spacer grids, nozzles at each end
    im = Image.new('RGBA', (16, 16))
    d = ImageDraw.Draw(im)
    rod = rgb('a9a79e') if not dull else rgb('6e655a')
    for x in range(5, 11):
        d.line([(x, 2), (x, 13)], fill=shade(rod, 1.15 if x % 2 else 0.85))
    for y in (4, 7, 10):
        d.line([(5, y), (10, y)], fill=shade(rgb('8d8b84') if not dull else rgb('5a5249'), 1))
    d.rectangle([4, 0, 11, 1], fill=shade(end, 1))
    d.rectangle([4, 14, 11, 15], fill=shade(end, 1))
    if mark:
        d.point((11, 0), fill=shade(mark, 1))
        d.point((4, 0), fill=shade(mark, 1))
    icon_img(name, im)


def candu(name):
    # a CANDU-style natural uranium bundle: short, round, rods round a centre, end plates
    im = Image.new('RGBA', (16, 16))
    d = ImageDraw.Draw(im)
    rod = rgb('a9a79e')
    for k, y in enumerate(range(4, 12)):
        d.line([(3, y), (12, y)], fill=shade(rod, 1.2 if k % 2 else 0.85))
    d.rectangle([2, 3, 3, 12], fill=shade(rgb('7d7b74'), 1))
    d.rectangle([12, 3, 13, 12], fill=shade(rgb('7d7b74'), 1))
    icon_img(name, im)


def canister(name):
    # high-level waste is melted into glass and poured into stainless steel canisters
    im = Image.new('RGBA', (16, 16))
    d = ImageDraw.Draw(im)
    st = rgb('aeb2b4')
    d.rectangle([4, 2, 11, 14], fill=shade(st, 1), outline=shade(st, 0.55))
    d.rectangle([6, 0, 9, 2], fill=shade(st, 0.8))
    d.line([(5, 3), (5, 13)], fill=shade(st, 1.3))
    d.line([(4, 12), (11, 12)], fill=shade(st, 0.7))
    icon_img(name, im)


def rings(name):
    # Little Boy's uranium: a stack of rings (the projectile) and the target insert
    im = Image.new('RGBA', (16, 16))
    d = ImageDraw.Draw(im)
    u = rgb('6d706c')
    for k in range(5):
        y = 12 - k * 2
        d.ellipse([1, y - 2, 9, y + 1], fill=shade(u, 0.8 + 0.08 * k), outline=shade(u, 0.5))
    d.ellipse([3, 2, 7, 4], fill=shade(rgb('2a2a2a'), 1))
    d.rectangle([11, 6, 14, 13], fill=shade(u, 0.9), outline=shade(u, 0.5))
    d.ellipse([11, 5, 14, 7], fill=shade(u, 1.2))
    icon_img(name, im)


def secondary(name):
    # the secondary: a heavy uranium tamper case, plain dark metal
    im = Image.new('RGBA', (16, 16))
    d = ImageDraw.Draw(im)
    base = rgb('4e504f')
    d.rounded_rectangle([4, 1, 11, 14], radius=3, fill=shade(base, 1), outline=shade(base, 0.5))
    d.line([(6, 3), (6, 12)], fill=shade(base, 1.4))
    d.line([(4, 4), (11, 4)], fill=shade(base, 0.75))
    d.line([(4, 11), (11, 11)], fill=shade(base, 0.75))
    icon_img(name, im)


def pellets(name, base):
    # pressed and machined into pellets
    im = Image.new('RGBA', (16, 16))
    d = ImageDraw.Draw(im)
    for (x, y) in [(2, 7), (7, 9), (8, 3)]:
        d.rectangle([x, y + 1, x + 5, y + 4], fill=shade(base, 0.75))
        d.ellipse([x, y, x + 5, y + 2], fill=shade(base, 1.1))
        d.ellipse([x, y + 3, x + 5, y + 5], fill=shade(base, 0.7))
    icon_img(name, im)


chunk('raw_uranium', rgb('2a2a26'), rgb('e8c832'), 1)
chunk('raw_lithium', rgb('bdb6bf'), rgb('d9cde0'), 2)
pile('yellowcake', rgb('d9a92a'))
pellets('lithium_deuteride', rgb('d2d4cf'))
cyl('empty_cylinder', 14, 4, None)
cyl('uf6_natural', 14, 4, rgb('f2f2ee'))
cyl('uf6_leu', 10, 3, rgb('3fa34d'))
cyl('uf6_haleu', 10, 3, rgb('e0b21e'))
cyl('uf6_heu', 6, 2, rgb('c42a1e'))
ingot('depleted_uranium', rgb('3e403f'))
button('heu_ingot', rgb('9ea29c'), rgb('5a5c58'))
button('plutonium', rgb('a8a898'), rgb('8a8a3a'))
pile('reactor_plutonium', rgb('6f6b3c'))
ingot('lithium', rgb('c9cbcf'))
candu('natural_fuel')
pwr('leu_fuel', rgb('9a9890'))
pwr('mox_fuel', rgb('9a9890'), mark=rgb('c0772a'))
pwr('irradiated_fuel', rgb('6e6a62'), dull=True)
pwr('spent_fuel', rgb('4e4a44'), dull=True)
rings('uranium_core')
sphere('fission_primary', rgb('c8a35a'), ring=rgb('6a6a68'))
secondary('fusion_secondary')
canister('nuclear_waste')
bottle('heavy_water', rgb('b9d4e8'))
lens('explosive_lens')

# ---- loot ------------------------------------------------------------------------------------------
def ore_loot(block, drop):
    w(f'{D}/loot_table/blocks/{block}.json', {'type': 'minecraft:block', 'pools': [{'rolls': 1, 'entries': [{'type': 'minecraft:alternatives', 'children': [
        {'type': 'minecraft:item', 'condition': 'minecraft:tool/can_silk_touch', 'name': f'groundzero:{block}'},
        {'type': 'minecraft:item', 'name': f'groundzero:{drop}', 'modifier': [
            {'type': 'minecraft:apply_bonus', 'enchantment': 'minecraft:fortune', 'formula': 'minecraft:ore_drops'},
            {'type': 'minecraft:explosion_decay'}]}]}]}]})
    w(f'{D120}/loot_tables/blocks/{block}.json', {'type': 'minecraft:block', 'pools': [{'rolls': 1, 'bonus_rolls': 0, 'entries': [{'type': 'minecraft:alternatives', 'children': [
        {'type': 'minecraft:item', 'conditions': [{'condition': 'minecraft:match_tool', 'predicate': {'enchantments': [{'enchantment': 'minecraft:silk_touch', 'levels': {'min': 1}}]}}],
         'name': f'groundzero:{block}'},
        {'type': 'minecraft:item', 'name': f'groundzero:{drop}', 'functions': [
            {'function': 'minecraft:apply_bonus', 'enchantment': 'minecraft:fortune', 'formula': 'minecraft:ore_drops'},
            {'function': 'minecraft:explosion_decay'}]}]}]}]})


ore_loot('uranium_ore', 'raw_uranium')
ore_loot('deepslate_uranium_ore', 'raw_uranium')
ore_loot('spodumene_ore', 'raw_lithium')
for b in ['graphite_block', 'reactor_casing'] + PLANT:
    w(f'{D}/loot_table/blocks/{b}.json', {'type': 'minecraft:block', 'pools': [{'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': f'groundzero:{b}'}],
                                                                          'condition': {'type': 'minecraft:survives_explosion'}}]})
    w(f'{D120}/loot_tables/blocks/{b}.json', {'type': 'minecraft:block', 'pools': [{'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': f'groundzero:{b}'}],
                                                                              'conditions': [{'condition': 'minecraft:survives_explosion'}]}]})

# ---- tool tags (merged into the files make_assets writes) ------------------------------------------
for folder, root in (('block', R), ('blocks', R120)):
    T = f'{root}/data/minecraft/tags/{folder}'
    def add(path, vals):
        p = f'{T}/{path}.json'
        cur = json.load(open(p)) if os.path.exists(p) else {'replace': False, 'values': []}
        for v in vals:
            if v not in cur['values']:
                cur['values'].append(v)
        w(p, cur)
    add('mineable/pickaxe', [f'groundzero:{b}' for b in SIMPLE + PLANT])
    add('needs_iron_tool', ['groundzero:uranium_ore', 'groundzero:deepslate_uranium_ore'])
    add('needs_stone_tool', ['groundzero:spodumene_ore', 'groundzero:graphite_block'] + [f'groundzero:{b}' for b in PLANT])
    add('needs_diamond_tool', ['groundzero:reactor_casing', 'groundzero:corium'])

# ---- worldgen: uranium in the deep rock, spodumene in pegmatite veins higher up --------------------
def feature(name, block, deep, size, count, lo, hi):
    targets26 = [{'state': f'groundzero:{block}', 'target': {'predicate_type': 'minecraft:tag_match', 'tag': 'minecraft:stone_ore_replaceables'}}]
    targets120 = [{'state': {'Name': f'groundzero:{block}'}, 'target': {'predicate_type': 'minecraft:tag_match', 'tag': 'minecraft:stone_ore_replaceables'}}]
    if deep:
        targets26.append({'state': f'groundzero:{deep}', 'target': {'predicate_type': 'minecraft:tag_match', 'tag': 'minecraft:deepslate_ore_replaceables'}})
        targets120.append({'state': {'Name': f'groundzero:{deep}'}, 'target': {'predicate_type': 'minecraft:tag_match', 'tag': 'minecraft:deepslate_ore_replaceables'}})
    w(f'{D}/worldgen/feature/{name}.json', {'type': 'minecraft:ore', 'discard_chance_on_air_exposure': 0.0, 'size': size, 'targets': targets26})
    w(f'{D120}/worldgen/configured_feature/{name}.json', {'type': 'minecraft:ore', 'config': {'discard_chance_on_air_exposure': 0.0, 'size': size, 'targets': targets120}})
    placed = {'feature': f'groundzero:{name}', 'placement': [
        {'type': 'minecraft:count', 'count': count}, {'type': 'minecraft:in_square'},
        {'type': 'minecraft:height_range', 'height': {'type': 'minecraft:trapezoid', 'min_inclusive': {'absolute': lo}, 'max_inclusive': {'absolute': hi}}},
        {'type': 'minecraft:biome'}]}
    w(f'{D}/worldgen/placed_feature/{name}.json', placed)
    w(f'{D120}/worldgen/placed_feature/{name}.json', placed)
    w(f'{D}/neoforge/biome_modifier/{name}.json', {'type': 'neoforge:add_features', 'biomes': '#minecraft:is_overworld',
                                                   'features': f'groundzero:{name}', 'step': 'underground_ores'})
    w(f'{D120}/forge/biome_modifier/{name}.json', {'type': 'forge:add_features', 'biomes': '#minecraft:is_overworld',
                                                   'features': f'groundzero:{name}', 'step': 'underground_ores'})


feature('ore_uranium', 'uranium_ore', 'deepslate_uranium_ore', 6, 5, -56, 40)
feature('ore_spodumene', 'spodumene_ore', None, 8, 3, 0, 96)

# ---- recipes ---------------------------------------------------------------------------------------
def ing(x):
    return x if ':' in x else f'groundzero:{x}'


def shaped(name, pattern, key, result=None, count=1):
    result = ing(result or name)
    w(f'{D}/recipe/{name}.json', {'type': 'minecraft:crafting_shaped', 'category': 'misc', 'pattern': pattern,
                                  'key': {k: ing(v) for k, v in key.items()}, 'result': {'id': result, 'count': count}})
    w(f'{D120}/recipes/{name}.json', {'type': 'minecraft:crafting_shaped', 'category': 'misc', 'pattern': pattern,
                                      'key': {k: {'item': ing(v)} for k, v in key.items()}, 'result': {'item': result, 'count': count}})


def shapeless(name, items, result=None, count=1):
    result = ing(result or name)
    w(f'{D}/recipe/{name}.json', {'type': 'minecraft:crafting_shapeless', 'category': 'misc', 'ingredients': [ing(i) for i in items],
                                  'result': {'id': result, 'count': count}})
    w(f'{D120}/recipes/{name}.json', {'type': 'minecraft:crafting_shapeless', 'category': 'misc', 'ingredients': [{'item': ing(i)} for i in items],
                                      'result': {'item': result, 'count': count}})


def smelt(name, item, result, time=200, xp=0.2):
    w(f'{D}/recipe/{name}.json', {'type': 'minecraft:smelting', 'category': 'misc', 'cookingtime': time, 'experience': xp,
                                  'ingredient': ing(item), 'result': {'id': ing(result)}})
    w(f'{D120}/recipes/{name}.json', {'type': 'minecraft:smelting', 'category': 'misc', 'cookingtime': time, 'experience': xp,
                                      'ingredient': {'item': ing(item)}, 'result': ing(result)})


I_, IB, C_ = 'minecraft:iron_ingot', 'minecraft:iron_block', 'minecraft:copper_ingot'
# the plant
shaped('ore_mill', ['III', 'IGI', 'CCC'], {'I': I_, 'G': 'minecraft:grindstone', 'C': 'minecraft:cobblestone'})
shaped('conversion_plant', ['CBC', 'IFI', 'III'], {'C': C_, 'B': 'minecraft:bucket', 'I': I_, 'F': 'minecraft:blast_furnace'})
shaped('gas_centrifuge', ['ICI', 'IRI', 'ICI'], {'I': I_, 'C': C_, 'R': 'minecraft:redstone'})
shaped('fuel_fabricator', ['IPI', 'IFI', 'III'], {'I': I_, 'P': 'minecraft:piston', 'F': 'minecraft:furnace'})
shaped('reprocessing_plant', ['GGG', 'GCG', 'III'], {'G': 'minecraft:glass', 'C': 'minecraft:cauldron', 'I': I_})
shaped('fuel_channel', ['I I', 'IGI', 'I I'], {'I': I_, 'G': 'minecraft:glass_pane'}, count=2)
shaped('control_rod', ['I', 'R', 'I'], {'I': I_, 'R': 'minecraft:redstone_block'})
shaped('reactor_controller', ['IRI', 'RCR', 'IRI'], {'I': I_, 'R': 'minecraft:redstone', 'C': 'minecraft:comparator'})
shaped('turbine', ['III', 'CPC', 'III'], {'I': I_, 'C': C_, 'P': 'minecraft:piston'})
shaped('reactor_casing', ['CBC', 'BCB', 'CBC'], {'C': 'minecraft:gray_concrete', 'B': 'minecraft:iron_bars'}, count=4)
smelt('graphite_block', 'minecraft:coal_block', 'graphite_block', 400, 0.3)
shaped('empty_cylinder', ['III', 'I I', 'III'], {'I': I_}, count=2)
# the bomb parts
shapeless('explosive_lens', ['minecraft:tnt', 'minecraft:gunpowder', 'minecraft:clay_ball'], count=2)
shapeless('plutonium_core', ['plutonium'] * 6 + ['minecraft:iron_nugget'])
shapeless('uranium_core', ['heu_ingot'] * 4)
shapeless('beryllium_shell', ['minecraft:emerald', 'minecraft:emerald', 'minecraft:emerald', I_], count=2)
shaped('screwdriver', ['I', 'S'], {'I': 'minecraft:iron_nugget', 'S': 'minecraft:stick'})
shaped('fission_primary', [' L ', 'LPL', ' L '], {'L': 'explosive_lens', 'P': 'plutonium_core'})
shaped('fusion_secondary', ['DDD', 'LHL', 'DDD'], {'D': 'depleted_uranium', 'L': 'lithium_deuteride', 'H': 'heu_ingot'})
# implosion weapons
shaped('gadget', ['CLC', 'LPL', 'CLC'], {'C': C_, 'L': 'explosive_lens', 'P': 'plutonium_core'})
shaped('fat_man', ['BLB', 'LPL', 'BLB'], {'B': IB, 'L': 'explosive_lens', 'P': 'plutonium_core'})
shaped('w48', ['ILI', ' P ', 'ILI'], {'I': I_, 'L': 'explosive_lens', 'P': 'plutonium_core'})
shaped('m388', [' I ', 'LPL', ' I '], {'I': I_, 'L': 'explosive_lens', 'P': 'plutonium_core'})
shaped('sadm', ['LPL', 'EEE'], {'L': 'explosive_lens', 'P': 'plutonium_core', 'E': 'minecraft:leather'})
# gun-type weapons: one piece of uranium fired down a barrel into the other
shaped('little_boy', ['BBB', 'GIU', 'BBB'], {'B': IB, 'G': 'minecraft:gunpowder', 'I': I_, 'U': 'uranium_core'})
shaped('w9', [' I ', 'GIU', ' I '], {'I': I_, 'G': 'minecraft:gunpowder', 'U': 'uranium_core'})
# thermonuclear: a fission primary sets off the fusion secondary
shapeless('mk17', ['fission_primary', 'fusion_secondary', 'fusion_secondary', IB, IB, IB, IB])
shapeless('tsar_bomba', ['fission_primary', 'fusion_secondary', 'fusion_secondary', 'fusion_secondary', IB, IB, IB, IB])
shapeless('b83', ['fission_primary', 'fusion_secondary', IB, IB])
shapeless('b61', ['fission_primary', 'fusion_secondary', I_, I_, 'minecraft:feather'])
shapeless('w76', ['fission_primary', 'fusion_secondary', 'minecraft:coal'])
shapeless('w88', ['fission_primary', 'fusion_secondary', 'heu_ingot', 'minecraft:coal'])
shapeless('w87', ['fission_primary', 'fusion_secondary', 'minecraft:coal', I_])

# ---- language --------------------------------------------------------------------------------------
lang = json.load(open(f'{A}/lang/en_us.json'))
lang.update({
    'block.groundzero.uranium_ore': 'Uranium Ore', 'block.groundzero.deepslate_uranium_ore': 'Deepslate Uranium Ore',
    'block.groundzero.spodumene_ore': 'Spodumene Ore', 'block.groundzero.graphite_block': 'Nuclear Graphite',
    'block.groundzero.reactor_casing': 'Containment Concrete', 'block.groundzero.corium': 'Corium',
    'block.groundzero.ore_mill': 'Uranium Mill', 'block.groundzero.conversion_plant': 'Conversion Plant',
    'block.groundzero.gas_centrifuge': 'Gas Centrifuge', 'block.groundzero.fuel_fabricator': 'Fuel Fabrication Plant',
    'block.groundzero.reprocessing_plant': 'Reprocessing Hot Cell', 'block.groundzero.fuel_channel': 'Fuel Channel',
    'block.groundzero.control_rod': 'Control Rod', 'block.groundzero.reactor_controller': 'Reactor Control Desk',
    'block.groundzero.turbine': 'Steam Turbine Generator',
    'item.groundzero.raw_uranium': 'Pitchblende', 'item.groundzero.raw_uranium.desc': 'Uranium ore. Crush and leach it in a Uranium Mill',
    'item.groundzero.yellowcake': 'Yellowcake', 'item.groundzero.yellowcake.desc': 'Uranium ore concentrate. Conversion Plant (with an empty cylinder) or Fuel Fabrication (natural fuel)',
    'item.groundzero.empty_cylinder': 'Empty UF6 Cylinder', 'item.groundzero.empty_cylinder.desc': 'A steel cylinder for uranium hexafluoride',
    'item.groundzero.uf6_natural': 'UF6 Cylinder (Natural, 0.7%)', 'item.groundzero.uf6_natural.desc': 'Enrich in a cascade of 4+ Gas Centrifuges: 8 make 1 LEU',
    'item.groundzero.uf6_leu': 'UF6 Cylinder (LEU, 4%)', 'item.groundzero.uf6_leu.desc': 'Reactor grade. Make fuel, or enrich further (cascade of 8+): 5 make 1 HALEU',
    'item.groundzero.uf6_haleu': 'UF6 Cylinder (HALEU, 20%)', 'item.groundzero.uf6_haleu.desc': 'Enrich further in a cascade of 16+: 5 make 1 HEU',
    'item.groundzero.uf6_heu': 'UF6 Cylinder (HEU, 90%)', 'item.groundzero.uf6_heu.desc': 'Weapons grade. Reduce to metal in a Fuel Fabrication Plant',
    'item.groundzero.depleted_uranium': 'Depleted Uranium', 'item.groundzero.depleted_uranium.desc': 'The tails of enrichment: 0.3% U-235',
    'item.groundzero.natural_fuel': 'Natural Uranium Fuel', 'item.groundzero.natural_fuel.desc': 'Only goes critical with graphite or heavy water round it, in a big core',
    'item.groundzero.leu_fuel': 'LEU Fuel Assembly', 'item.groundzero.leu_fuel.desc': 'Goes critical in light water. Load into a Fuel Channel',
    'item.groundzero.mox_fuel': 'MOX Fuel Assembly', 'item.groundzero.mox_fuel.desc': 'Mixed plutonium and uranium oxide: burns like LEU',
    'item.groundzero.irradiated_fuel': 'Irradiated Fuel (Low Burnup)', 'item.groundzero.irradiated_fuel.desc': 'Taken out early: its plutonium is weapons grade. Highly radioactive',
    'item.groundzero.spent_fuel': 'Spent Fuel', 'item.groundzero.spent_fuel.desc': 'Burnt out and intensely radioactive; it cools over the days after it comes out. Reprocess, or keep well away from it',
    'item.groundzero.plutonium': 'Plutonium (Weapons Grade)', 'item.groundzero.plutonium.desc': 'Mostly Pu-239. Six make a bomb core',
    'item.groundzero.reactor_plutonium': 'Plutonium (Reactor Grade)', 'item.groundzero.reactor_plutonium.desc': 'Too much Pu-240 for a reliable bomb. Make MOX fuel with it',
    'item.groundzero.heu_ingot': 'Highly Enriched Uranium', 'item.groundzero.heu_ingot.desc': 'Metal, 90% U-235',
    'item.groundzero.uranium_core': 'HEU Projectile and Target', 'item.groundzero.uranium_core.desc': 'The two halves of a gun-type weapon',
    'item.groundzero.nuclear_waste': 'High-Level Waste', 'item.groundzero.nuclear_waste.desc': 'Fission products in glass, in a steel canister. Hottest when fresh, dangerous for centuries; bury it deep',
    'item.groundzero.raw_lithium': 'Spodumene', 'item.groundzero.raw_lithium.desc': 'Lithium ore. Uranium Mill',
    'item.groundzero.lithium': 'Lithium', 'item.groundzero.lithium.desc': 'Conversion Plant with heavy water: lithium deuteride',
    'item.groundzero.heavy_water': 'Heavy Water', 'item.groundzero.heavy_water.desc': 'D2O, from a great deal of ordinary water',
    'item.groundzero.lithium_deuteride': 'Lithium-6 Deuteride', 'item.groundzero.lithium_deuteride.desc': 'The dry fusion fuel of a thermonuclear secondary',
    'item.groundzero.explosive_lens': 'Explosive Lens', 'item.groundzero.explosive_lens.desc': 'Fast and slow explosives shaped to turn the blast inward',
    'item.groundzero.fission_primary': 'Fission Primary', 'item.groundzero.fission_primary.desc': 'An implosion stage to set off a secondary',
    'item.groundzero.fusion_secondary': 'Fusion Secondary', 'item.groundzero.fusion_secondary.desc': 'Lithium deuteride round an HEU spark plug, in a uranium tamper',
    'groundzero.plant.loaded': 'Loaded: %s',
    'groundzero.plant.channel_empty': 'Fuel channel: empty. Load fuel with right-click',
    'groundzero.plant.channel': 'Fuel channel: %s, burnup %s%% (%s)',
    'groundzero.plant.grade_weapons': 'plutonium still weapons grade',
    'groundzero.plant.grade_reactor': 'plutonium now reactor grade',
    'groundzero.plant.rod': 'Control rod: %s%% inserted (a redstone signal withdraws it)',
    'groundzero.plant.turbine': 'Turbine: redstone output %s',
    'groundzero.plant.protection_on': 'Reactor protection system ARMED',
    'groundzero.plant.protection_off': 'Reactor protection system DISABLED',
    'groundzero.plant.scram': 'SCRAM: all rods driven in',
    'groundzero.plant.scram_reset': 'Scram reset: rods follow their redstone again',
    'groundzero.plant.full': 'Full',
    'groundzero.plant.added': 'Added %s %s',
    'groundzero.plant.mill': 'Uranium Mill', 'groundzero.plant.conversion': 'Conversion Plant', 'groundzero.plant.centrifuge': 'Gas Centrifuge',
    'groundzero.plant.fabricator': 'Fuel Fabrication Plant', 'groundzero.plant.reprocessing': 'Reprocessing Hot Cell',
    'groundzero.plant.cascade': ' (cascade of %s)',
    'groundzero.plant.working': ': working, %s%%',
    'groundzero.plant.cascade_short': ': cascade too short for this step',
    'groundzero.plant.inputs': 'In: ', 'groundzero.plant.outputs': 'Done (empty hand to take): ',
    'groundzero.plant.idle_mill': 'Takes pitchblende (to yellowcake) and spodumene (to lithium)',
    'groundzero.plant.idle_conversion': 'Yellowcake + empty cylinder: UF6. 8 water buckets: heavy water. Lithium + heavy water: lithium deuteride',
    'groundzero.plant.idle_centrifuge': 'Takes UF6. Join centrifuges side by side into a cascade: 4 for LEU, 8 for HALEU, 16 for HEU',
    'groundzero.plant.idle_fabricator': 'LEU UF6: fuel. 4 yellowcake: natural fuel. HEU UF6: metal. Reactor plutonium + 4 DU: MOX',
    'groundzero.plant.idle_reprocessing': 'Takes 2 irradiated or spent fuel: separates the plutonium',
    'groundzero.plant.reactor_title': '== Reactor ==',
    'groundzero.plant.reactor_melted': 'The core has melted. Nothing here answers the controls any more',
    'groundzero.plant.reactor_core': 'Channels %s fuelled of %s, rods %s, cooled %s%%, containment %s%%',
    'groundzero.plant.reactor_power': 'Power %s%% (%s MW thermal, %s MW electric) ',
    'groundzero.plant.reactor_temp': 'core %s C',
    'groundzero.plant.reactor_rho': 'Reactivity %s$, xenon %s, rods in %s',
    'groundzero.plant.scrammed': 'SCRAMMED (sneak-click to reset)',
    'groundzero.plant.no_turbine': 'No turbine in the reactor: the heat goes to waste',
    'groundzero.plant.auto_scram': 'Reactor protection: automatic SCRAM',
    'groundzero.plant.meltdown': 'Meltdown: the reactor core has melted',
    'groundzero.plant.explosion': 'The reactor has exploded',
})
w(f'{A}/lang/en_us.json', lang)
print('power assets written')
