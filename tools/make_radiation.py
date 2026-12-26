"""Radiation: meter icons, the Geiger click, the damage type and its tags. Run from the repo root (make_assets runs it)."""
import json, os, subprocess
import numpy as np
from PIL import Image
A = 'common/resources/assets/groundzero'
R = 'neoforge-26.4/src/main/resources'; R120 = 'forge-1.20.1/src/main/resources'
def w(p, o):
    os.makedirs(os.path.dirname(p), exist_ok=True); json.dump(o, open(p, 'w'), indent=2)
def icon(name, rows, pal):
    img = Image.new('RGBA', (16, 16))
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch != '.': img.putpixel((x, y), pal[ch])
    img.save(f'{A}/textures/item/{name}.png')
    w(f'{A}/models/item/{name}.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': f'groundzero:item/{name}'}})
    w(f'{A}/items/{name}.json', {'model': {'type': 'minecraft:model', 'model': f'groundzero:item/{name}'}})
Y = {'k': (24, 24, 22, 255), 'y': (214, 178, 40, 255), 'Y': (240, 206, 80, 255), 'd': (150, 120, 24, 255), 'w': (232, 228, 214, 255),
     'g': (70, 70, 66, 255), 'r': (190, 40, 30, 255), 's': (150, 150, 146, 255), 'S': (200, 200, 196, 255), 'b': (40, 40, 38, 255)}
# CD V-700: yellow box with a dial, a probe on a cable
icon('geiger_counter', [
    '................',
    '....kkkkkkkk....',
    '...kYYYYYYYYk...',
    '...kYwwwwwwYk...',
    '...kYwkwwrwYk...',
    '...kYwwkwwwYk...',
    '...kYwwwkwwYk...',
    '...kYYYYYYYYk...',
    '...kyyyggyyyk...',
    '...kyyyyyyyyk.b.',
    '...kddddddddkb..',
    '....kkkkkkkk.b..',
    '.............b..',
    '..........sssb..',
    '.........sSSs...',
    '..........ss....'], Y)
# CD V-715: yellow box, bigger dial, range knob, carrying handle
icon('survey_meter', [
    '......kkkk......',
    '.....k....k.....',
    '..kkkkkkkkkkkk..',
    '..kYYYYYYYYYYk..',
    '..kYwwwwwwwwYk..',
    '..kYwwwwwrwwYk..',
    '..kYwkwwwkwwYk..',
    '..kYwwkwkwwwYk..',
    '..kYwwwkwwwwYk..',
    '..kYYYYYYYYYYk..',
    '..kyyggyyyyyyk..',
    '..kyygbyyyyyyk..',
    '..kyyyyyyyyyyk..',
    '..kddddddddddk..',
    '...kkkkkkkkkk...',
    '................'], Y)
# CD V-742: a pen-sized tube with a clip
icon('dosimeter', [
    '................',
    '.......kk.......',
    '......kSSk......',
    '......kSSk......',
    '......kwwk......',
    '......kwgkS.....',
    '......kwwkS.....',
    '......kgwkS.....',
    '......kwwkS.....',
    '......kwgk......',
    '......kwwk......',
    '......kssk......',
    '......kssk......',
    '......kSSk......',
    '.......kk.......',
    '................'], Y)
# a Geiger click: a sharp tick with a little ring
SR = 44100
n = int(SR * 0.025); t = np.arange(n) / SR
x = np.exp(-t / 0.0015) * np.sign(np.sin(2 * np.pi * 3200 * t)) * 0.6 + np.exp(-t / 0.004) * np.sin(2 * np.pi * 1800 * t) * 0.4
x[:3] = [1, -0.8, 0.5]
pcm = (x / np.abs(x).max() * 0.9 * 32767).astype(np.int16).tobytes()
subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-f', 's16le', '-ar', str(SR), '-ac', '1', '-i', '-', '-c:a', 'libvorbis', '-q:a', '6',
                f'{A}/sounds/geiger_click.ogg'], input=pcm, check=True)
snd = json.load(open(f'{A}/sounds.json'))
snd['geiger_click'] = {'sounds': ['groundzero:geiger_click'], 'subtitle': 'subtitles.groundzero.geiger'}
w(f'{A}/sounds.json', snd)
