"""Writes the Trinity terrain as Anvil region files (Minecraft 1.20.1 chunk format, DataVersion 3465).
Newer versions upgrade the chunks when they load them. Light and heightmaps are left for the game to work out."""
import io, struct, time, zlib, sys
import numpy as np
import nbtlib
from nbtlib import Compound, List, Int, Long, Byte, String, LongArray

h = np.load('/tmp/trin/heights.npy')            # [z, x] top block y
X0, Z0 = -1808, -752
CX0, CZ0 = X0 // 16, Z0 // 16
NCX, NCZ = h.shape[1] // 16, h.shape[0] // 16
MINY, SECTIONS = -64, 24
PAL = ['minecraft:air', 'minecraft:bedrock', 'minecraft:stone', 'minecraft:sandstone', 'minecraft:sand', 'minecraft:coarse_dirt', 'minecraft:dead_bush']
AIR, BEDROCK, STONE, SANDSTONE, SAND, COARSE, BUSH = range(7)

def rnd(x, z, salt):
    v = (x.astype(np.uint64) * np.uint64(0x9E3779B97F4A7C15)) ^ (z.astype(np.uint64) * np.uint64(0xC2B2AE3D27D4EB4F)) ^ np.uint64(salt * 0x165667B19E3779F9)
    v ^= v >> np.uint64(29); v *= np.uint64(0xBF58476D1CE4E5B9); v ^= v >> np.uint64(32)
    return (v >> np.uint64(11)).astype(np.float64) * 2.0 ** -53

zz, xx = np.mgrid[Z0:Z0 + h.shape[0], X0:X0 + h.shape[1]]
with np.errstate(over='ignore'):
    n = rnd(np.floor_divide(xx, 3), np.floor_divide(zz, 3), 1) * 0.6 + rnd(np.floor_divide(xx + 1, 5), np.floor_divide(zz + 2, 5), 11) * 0.4
    crust = (n > 0.72) | (rnd(xx, zz, 2) < 0.05)
    bush = rnd(xx, zz, 4) < 0.012
top_block = np.where(crust, COARSE, SAND).astype(np.uint8)

def pack(idx, bits):
    per = 64 // bits
    flat = idx.reshape(-1).astype(np.uint64)
    nlong = (4096 + per - 1) // per
    pad = np.zeros(nlong * per, np.uint64); pad[:4096] = flat
    pad = pad.reshape(nlong, per)
    shifts = (np.arange(per, dtype=np.uint64) * np.uint64(bits))
    longs = np.bitwise_or.reduce(pad << shifts, axis=1)
    return longs.view(np.int64)

def pack9(v):
    bits, per = 9, 7
    n = (256 + per - 1) // per
    pad = np.zeros(n * per, np.uint64); pad[:256] = v
    pad = pad.reshape(n, per)
    longs = np.bitwise_or.reduce(pad << (np.arange(per, dtype=np.uint64) * np.uint64(bits)), axis=1)
    return longs.view(np.int64)

def chunk_nbt(cx, cz):
    lx0 = (cx - CX0) * 16; lz0 = (cz - CZ0) * 16
    th = h[lz0:lz0 + 16, lx0:lx0 + 16].astype(np.int32)          # [z, x]
    tb = top_block[lz0:lz0 + 16, lx0:lx0 + 16]; bs = bush[lz0:lz0 + 16, lx0:lx0 + 16]
    ys = np.arange(MINY, MINY + SECTIONS * 16)[:, None, None]   # [y, 1, 1]
    T = th[None]
    vol = np.full((len(ys), 16, 16), AIR, np.uint8)
    vol[(ys <= T - 4)[:, :, :] .repeat(1, 0) & np.ones_like(vol, bool)] = STONE
    vol[(ys > T - 4) & (ys < T)] = SANDSTONE
    top = (ys == T)
    vol[top] = np.broadcast_to(tb[None], vol.shape)[top]
    above = (ys == T + 1) & bs[None]
    vol[above] = BUSH
    vol[0] = BEDROCK
    sections = List[Compound]()
    for s in range(SECTIONS):
        sec = vol[s * 16:(s + 1) * 16]                            # [y, z, x]
        used = np.unique(sec)
        pal = List[Compound]([Compound({'Name': String(PAL[u])}) for u in used])
        bst = Compound({'palette': pal})
        if len(used) > 1:
            lut = np.zeros(7, np.uint8); lut[used] = np.arange(len(used))
            bits = max(4, int(np.ceil(np.log2(len(used)))))
            bst['data'] = LongArray(pack(lut[sec], bits))
        sections.append(Compound({'Y': Byte(s + MINY // 16), 'block_states': bst,
                                  'biomes': Compound({'palette': List[String]([String('minecraft:desert')])})}))
    # heightmaps (newer versions do not work them out for a chunk that arrives without them)
    def hm(vals):
        v = (vals.reshape(-1).astype(np.int64) - MINY).astype(np.uint64)   # index z*16+x
        return LongArray(pack9(v))
    solid_top = th + 1
    surf_top = th + 1 + bs.astype(np.int32)
    heightmaps = Compound({'WORLD_SURFACE': hm(surf_top), 'MOTION_BLOCKING': hm(solid_top),
                           'MOTION_BLOCKING_NO_LEAVES': hm(solid_top), 'OCEAN_FLOOR': hm(solid_top)})
    return Compound({'Heightmaps': heightmaps, 'DataVersion': Int(3465), 'xPos': Int(cx), 'zPos': Int(cz), 'yPos': Int(MINY // 16),
                     'Status': String('minecraft:full'), 'LastUpdate': Long(0), 'InhabitedTime': Long(0),
                     'isLightOn': Byte(0), 'sections': sections, 'block_entities': List[Compound](),
                     'structures': Compound({'References': Compound(), 'starts': Compound()})})

regions = {}
for cz in range(CZ0, CZ0 + NCZ):
    for cx in range(CX0, CX0 + NCX):
        regions.setdefault((cx >> 5, cz >> 5), []).append((cx, cz))
now = int(time.time())
for (rx, rz), chunks in sorted(regions.items()):
    offsets = bytearray(4096); stamps = bytearray(4096); body = bytearray()
    for cx, cz in chunks:
        buf = io.BytesIO(); nbtlib.File(chunk_nbt(cx, cz)).write(buf)
        data = zlib.compress(buf.getvalue(), 6)
        blob = struct.pack('>IB', len(data) + 1, 2) + data
        blob += b'\0' * (-len(blob) % 4096)
        sector = 2 + len(body) // 4096
        i = 4 * ((cx & 31) + (cz & 31) * 32)
        offsets[i:i + 4] = struct.pack('>I', (sector << 8) | (len(blob) // 4096))
        stamps[i:i + 4] = struct.pack('>I', now)
        body += blob
    open(f'/tmp/trin/region/r.{rx}.{rz}.mca', 'wb').write(bytes(offsets) + bytes(stamps) + bytes(body))
    print('r.%d.%d' % (rx, rz), len(chunks), len(body) // 1024, 'KB', flush=True)
