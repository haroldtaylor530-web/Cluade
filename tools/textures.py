"""Block textures in the post-1.14 vanilla style: clustered shapes quantised to short colour ramps,
bevelled edges lit from the top left, no per-pixel salt-and-pepper noise."""
import math, random, os
from PIL import Image

T = 'src/main/resources/assets/groundzero/textures/block'
os.makedirs(T, exist_ok=True)


def ramp(*hexes):
    return [tuple(int(h[i:i + 2], 16) for i in (1, 3, 5)) for h in hexes]


def vnoise(seed, cells, size=16):
    """Tileable smooth value noise, 0..1."""
    r = random.Random(seed)
    g = [[r.random() for _ in range(cells)] for _ in range(cells)]
    out = [[0.0] * size for _ in range(size)]
    for y in range(size):
        for x in range(size):
            fx, fy = x * cells / size, y * cells / size
            ix, iy = int(fx), int(fy)
            tx, ty = fx - ix, fy - iy
            tx, ty = tx * tx * (3 - 2 * tx), ty * ty * (3 - 2 * ty)
            a, b = g[iy % cells][ix % cells], g[iy % cells][(ix + 1) % cells]
            c, d = g[(iy + 1) % cells][ix % cells], g[(iy + 1) % cells][(ix + 1) % cells]
            out[y][x] = (a + (b - a) * tx) * (1 - ty) + (c + (d - c) * tx) * ty
    return out


def fbm(seed, size=16):
    a, b, c = vnoise(seed, 4, size), vnoise(seed + 1, 8, size), vnoise(seed + 2, 16, size)
    return [[a[y][x] * 0.55 + b[y][x] * 0.3 + c[y][x] * 0.15 for x in range(size)] for y in range(size)]


def paint(field, pal, bias=0.0):
    img = Image.new('RGBA', (16, 16))
    n = len(pal)
    for y in range(16):
        for x in range(16):
            v = min(0.999, max(0.0, field[y][x] + bias))
            img.putpixel((x, y), pal[int(v * n)] + (255,))
    return img


def stretch(field):
    lo = min(min(r) for r in field)
    hi = max(max(r) for r in field)
    return [[(v - lo) / (hi - lo + 1e-9) for v in r] for r in field]


def save(img, name):
    img.save(f'{T}/{name}.png')


# scorched earth: baked dark soil in clumps, with soot and a few pale cinders
earth = ramp('#2e241c', '#3d3025', '#4b3b2d', '#5a4736', '#6b5641')
f = stretch(fbm(101))
img = paint(f, earth)
r = random.Random(102)
for _ in range(7):  # cinders: 2-pixel lighter flecks
    x, y = r.randrange(16), r.randrange(16)
    img.putpixel((x, y), (122, 104, 84, 255))
    img.putpixel(((x + 1) % 16, y), (96, 80, 63, 255))
for _ in range(5):  # soot pits
    x, y = r.randrange(16), r.randrange(16)
    img.putpixel((x, y), (24, 19, 15, 255))
save(img, 'scorched_earth')

# charred log: bark plates split by deep vertical cracks, crazed into squares like burnt wood
char = ramp('#141110', '#1f1a18', '#2b2421', '#3a312c', '#4a3f38')
img = Image.new('RGBA', (16, 16))
r = random.Random(103)
cols = [0, 3, 7, 10, 13, 16]
for i in range(len(cols) - 1):
    x0, x1 = cols[i], cols[i + 1]
    y = r.randrange(4)
    while y < 16 + 4:
        h = r.randrange(3, 6)
        for yy in range(y, y + h):
            for xx in range(x0, x1):
                if xx == x0:
                    c = char[0]  # crack
                elif yy == y:
                    c = char[1]  # cross-check of the charring
                elif xx == x0 + 1 or yy == y + 1:
                    c = char[4]  # lit edge
                else:
                    c = char[2 + (xx + yy * 3 + i) % 2]
                img.putpixel((xx % 16, yy % 16), c + (255,))
        y += h
save(img, 'charred_log')

# log end: charred rim, then rings, then a darker heart
img = Image.new('RGBA', (16, 16))
rings = ramp('#2a2420', '#3a302a', '#4a3d34', '#352c26')
for y in range(16):
    for x in range(16):
        d = max(abs(x - 7.5), abs(y - 7.5))
        if d > 6.5:
            c = char[1] if (x + y) % 3 else char[0]
        else:
            ring = int(math.hypot(x - 7.5, y - 7.5) * 0.9)
            c = rings[ring % 4]
        img.putpixel((x, y), c + (255,))
save(img, 'charred_log_top')

# charred planks: four boards with a burnt grain, seams and nail heads
img = Image.new('RGBA', (16, 16))
boards = ramp('#1b1715', '#272120', '#332b28', '#3f3530', '#4b403a')
grain = stretch(vnoise(104, 16))
for y in range(16):
    for x in range(16):
        b = y // 4
        if y % 4 == 3:
            c = boards[0]
        elif y % 4 == 0:
            c = boards[4]
        else:
            g = grain[y][(x + b * 5) % 16]
            c = boards[1 + int(g * 2.99)]
        img.putpixel((x, y), c + (255,))
for x, y in ((3, 1), (12, 5), (6, 9), (14, 13)):  # end joints
    img.putpixel((x, y), boards[0] + (255,))
    img.putpixel((x, y + 1), boards[0] + (255,))
save(img, 'charred_planks')

# scorched stone: vanilla-stone clusters, darkened, with pale blister pits
stone = ramp('#4c4a48', '#5c5957', '#6b6865', '#7a7672', '#8a8580')
img = paint(stretch(fbm(105)), stone)
r = random.Random(106)
for _ in range(9):
    x, y = r.randrange(16), r.randrange(16)
    img.putpixel((x, y), (150, 143, 134, 255))
    img.putpixel((x, (y + 1) % 16), (58, 55, 53, 255))
save(img, 'scorched_stone')


def blocks(seed, pal, layout, mortar):
    """Bevelled stones/bricks: each cell lit on its top and left, shaded on its bottom and right."""
    img = Image.new('RGBA', (16, 16), mortar + (255,))
    tex = stretch(fbm(seed))
    for (x0, y0, x1, y1) in layout:
        for y in range(y0, y1):
            for x in range(x0, x1):
                v = tex[y % 16][x % 16]
                c = pal[1 + int(v * (len(pal) - 2.01))]
                if y == y0 or x == x0:
                    c = pal[-1]
                if y == y1 - 1 or x == x1 - 1:
                    c = pal[0]
                img.putpixel((x % 16, y % 16), c + (255,))
    return img


# scorched cobblestone: rounded stones of different sizes
cob = ramp('#3e3c3a', '#55524f', '#64605c', '#736e69', '#8a847d')
cells = [(0, 0, 6, 5), (6, 0, 11, 4), (11, 0, 16, 6), (0, 5, 4, 10), (4, 4, 10, 9), (10, 6, 16, 10), (0, 10, 7, 16), (7, 9, 12, 14),
         (12, 10, 16, 16), (7, 14, 12, 16)]
save(blocks(107, cob, cells, (34, 32, 31)), 'scorched_cobblestone')
# scorched stone bricks: two courses of long bricks
sb = ramp('#45423f', '#575350', '#65615d', '#726d68', '#837d77')
save(blocks(108, sb, [(0, 0, 16, 8), (0, 8, 8, 16), (8, 8, 16, 16)], (36, 34, 32)), 'scorched_stone_bricks')
# scorched bricks: fired clay bricks blackened by soot
br = ramp('#3a2620', '#4e3128', '#5e3a2f', '#6d4537', '#7d5242')
lay = []
for row in range(4):
    off = (row % 2) * 4
    for x in range(-off, 16, 8):
        lay.append((max(x, 0), row * 4, min(x + 8, 16), row * 4 + 3))
img = blocks(109, br, lay, (52, 48, 44))
save(img, 'scorched_bricks')
# scorched concrete: smooth, with soot streaking down
conc = ramp('#555352', '#605e5c', '#6a6866', '#74726f')
f = vnoise(110, 4)
streak = vnoise(111, 16)
img = Image.new('RGBA', (16, 16))
for y in range(16):
    for x in range(16):
        v = f[y][x] * 0.6 + streak[0][x] * 0.4
        img.putpixel((x, y), conc[min(3, int(v * 4))] + (255,))
save(img, 'scorched_concrete')
# trinitite: bottle-green glass with a darker swirl, bubbles and specular glints
tri = ramp('#1f3a22', '#2c4f2d', '#3c663a', '#4f7c49', '#6a9860')
img = paint(stretch(fbm(112)), tri)
r = random.Random(113)
for _ in range(6):
    x, y = r.randrange(1, 15), r.randrange(1, 15)
    img.putpixel((x, y), (20, 36, 22, 255))
    img.putpixel((x - 1, y - 1), (150, 196, 140, 255))
save(img, 'trinitite')
# ash: soft grey-white powder, gently mottled
ash = ramp('#5d5a57', '#6c6966', '#7b7874', '#8b8783', '#9d9994')
img = paint(stretch(fbm(114)), ash)
r = random.Random(115)
for _ in range(6):
    x, y = r.randrange(16), r.randrange(16)
    img.putpixel((x, y), (184, 180, 172, 255))
save(img, 'ash')
# rubble: broken stone, brick and plank fragments
img = Image.new('RGBA', (16, 16), (52, 49, 46, 255))
r = random.Random(116)
frag = [ramp('#5a5652', '#6e6a65', '#86817a'), ramp('#6a3c30', '#7e4a3a', '#955a46'), ramp('#4a3a2a', '#5e4a35', '#735b42'),
        ramp('#6a6866', '#7f7c79', '#98948f')]
for _ in range(16):
    pal = frag[r.randrange(len(frag))]
    w, h = r.randrange(2, 5), r.randrange(2, 4)
    x0, y0 = r.randrange(16), r.randrange(16)
    for y in range(h):
        for x in range(w):
            c = pal[2] if y == 0 else pal[0] if y == h - 1 else pal[1]
            img.putpixel(((x0 + x) % 16, (y0 + y) % 16), c + (255,))
save(img, 'rubble')
print('textures written')

# soot over the masonry: darkened in blotches, heavier towards the top where the flash struck
for name, seed in (('scorched_bricks', 120), ('scorched_cobblestone', 121), ('scorched_stone_bricks', 122)):
    img = Image.open(f'{T}/{name}.png').convert('RGBA')
    s = stretch(fbm(seed))
    for y in range(16):
        for x in range(16):
            r_, g_, b_, a_ = img.getpixel((x, y))
            k = 0.62 + 0.3 * s[y][x] + 0.08 * (y / 15)
            img.putpixel((x, y), (int(r_ * k), int(g_ * k * 0.97), int(b_ * k * 0.95), a_))
    img.save(f'{T}/{name}.png')
print('soot added')
