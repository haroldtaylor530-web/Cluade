package com.harold.groundzero.blast;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * Whether a point can see the fireball. Anything solid in the way (a wall, a tree trunk, a hill)
 * keeps the flash off it, which is what leaves the shadows. Only loaded chunks are looked at:
 * the ray never loads terrain.
 */
public final class Sight {
    private Sight() {
    }

    /** blocks traced exactly before switching to the coarser height-map march */
    private static final int EXACT = 72;

    public static boolean clear(ServerLevel level, Vec3 from, Vec3 burst) {
        Vec3 d = burst.subtract(from);
        double dist = d.length();
        if (dist < 1) return true;
        Vec3 dir = d.scale(1 / dist);
        double exact = Math.min(dist, EXACT);
        // 1: walk the blocks near the target exactly (Amanatides & Woo)
        int x = Mth.floor(from.x), y = Mth.floor(from.y), z = Mth.floor(from.z);
        int sx = dir.x > 0 ? 1 : -1, sy = dir.y > 0 ? 1 : -1, sz = dir.z > 0 ? 1 : -1;
        double tdx = Math.abs(1 / dir.x), tdy = Math.abs(1 / dir.y), tdz = Math.abs(1 / dir.z);
        double tx = (dir.x > 0 ? (x + 1 - from.x) : (from.x - x)) * tdx;
        double ty = (dir.y > 0 ? (y + 1 - from.y) : (from.y - y)) * tdy;
        double tz = (dir.z > 0 ? (z + 1 - from.z) : (from.z - z)) * tdz;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int maxY = (level.getMaxBuildHeight() - 1);
        LevelChunk chunk = null;
        double t = 0;
        while (t < exact) {
            if (tx < ty && tx < tz) {
                x += sx;
                t = tx;
                tx += tdx;
            } else if (ty < tz) {
                y += sy;
                t = ty;
                ty += tdy;
            } else {
                z += sz;
                t = tz;
                tz += tdz;
            }
            if (t >= exact) break;
            if (y > maxY) return true;
            if (y < level.getMinBuildHeight()) return false;
            int cx = x >> 4, cz = z >> 4;
            if (chunk == null || chunk.getPos().x != cx || chunk.getPos().z != cz) {
                chunk = level.getChunkSource().getChunkNow(cx, cz);
            }
            if (chunk == null) continue;
            BlockState s = chunk.getBlockState(p.set(x, y, z));
            if (blocks(s, x, y, z)) return false;
        }
        if (dist <= EXACT) return true;
        // 2: further out only hills and big buildings matter: march the height map
        double step = 6;
        for (double s = exact; s < dist; s += step) {
            double px = from.x + dir.x * s, py = from.y + dir.y * s, pz = from.z + dir.z * s;
            if (py > maxY) return true;
            int bx = Mth.floor(px), bz = Mth.floor(pz);
            LevelChunk c = level.getChunkSource().getChunkNow(bx >> 4, bz >> 4);
            if (c == null) continue;
            if (c.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx & 15, bz & 15) >= py) return false;
            if (s > 2000) step = 16;
        }
        return true;
    }

    /** Whether a block stops the heat. Leaves let some through, in a dappled pattern. */
    static boolean blocks(BlockState s, int x, int y, int z) {
        if (s.isAir()) return false;
        if (s.is(BlockTags.LEAVES)) return (Mth.getSeed(x, y, z) & 7) < 5;
        if (!s.getFluidState().isEmpty()) return true; // water soaks up the heat
        return s.canOcclude();
    }
}
