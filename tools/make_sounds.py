import numpy as np, subprocess, os, json
SR = 44100
out = 'src/main/resources/assets/groundzero/sounds'
os.makedirs(out, exist_ok=True)
rng = np.random.default_rng(1945)

def lowpass(x, cutoff):
    # one-pole, run twice
    a = np.exp(-2 * np.pi * cutoff / SR)
    for _ in range(2):
        y = np.empty_like(x); acc = 0.0
        for i in range(len(x)):
            acc = (1 - a) * x[i] + a * acc; y[i] = acc
        x = y
    return x

def brown(n):
    w = rng.standard_normal(n)
    b = np.cumsum(w); b -= np.convolve(b, np.ones(2000) / 2000, mode='same')
    return b / (np.abs(b).max() + 1e-9)

def save(name, x):
    x = x / (np.abs(x).max() + 1e-9) * 0.95
    pcm = (x * 32767).astype(np.int16).tobytes()
    subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-f', 's16le', '-ar', str(SR), '-ac', '1', '-i', '-', '-c:a', 'libvorbis', '-q:a', '5',
                    f'{out}/{name}.ogg'], input=pcm, check=True)

def env(n, attack, decay):
    t = np.arange(n) / SR
    return np.minimum(t / attack, 1) * np.exp(-t / decay)

# near: an N-wave crack, then a long thunderous roll
n = SR * 9
t = np.arange(n) / SR
crack = np.where(t < 0.012, 1 - t / 0.006, 0) * 1.0
roll = lowpass(rng.standard_normal(n), 180) * env(n, 0.02, 2.2) * 9
sub = np.sin(2 * np.pi * 28 * t) * env(n, 0.01, 1.2) * 0.8
save('boom_near', crack + roll + sub)
# far: no crack, a deep rolling rumble with echoes
n = SR * 12
t = np.arange(n) / SR
x = lowpass(rng.standard_normal(n), 90) * env(n, 0.25, 3.5) * 12
for d, g in ((1.3, 0.5), (2.9, 0.35), (4.6, 0.22)):
    k = int(d * SR); x[k:] += x[:-k] * g
save('boom_far', x + np.sin(2 * np.pi * 22 * t) * env(n, 0.3, 2) * 0.4)
# the wind behind the shock
n = SR * 7
t = np.arange(n) / SR
gust = lowpass(rng.standard_normal(n), 900) * (env(n, 0.05, 1.6) + 0.3 * env(n, 0.5, 3)) * 6
save('blast_wind', gust)
# the long rumble of the rising cloud
n = SR * 20
t = np.arange(n) / SR
x = lowpass(rng.standard_normal(n), 60) * np.minimum(t / 2, 1) * np.exp(-t / 9) * 14
save('rumble', x)
# a heavy toggle switch
n = int(SR * 0.12)
t = np.arange(n) / SR
x = rng.standard_normal(n) * np.exp(-t / 0.004) + np.sin(2 * np.pi * 1800 * t) * np.exp(-t / 0.01) * 0.5
save('switch', x)
sounds = {k: {'sounds': [f'groundzero:{k}'], 'subtitle': f'subtitles.groundzero.{s}'} for k, s in
          (('boom_near', 'boom'), ('boom_far', 'boom'), ('blast_wind', 'wind'), ('rumble', 'rumble'), ('switch', 'switch'))}
json.dump(sounds, open('src/main/resources/assets/groundzero/sounds.json', 'w'), indent=2)
print('sounds done')
