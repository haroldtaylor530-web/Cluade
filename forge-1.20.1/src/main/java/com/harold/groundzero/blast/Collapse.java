package com.harold.groundzero.blast;

import com.harold.groundzero.ModContent;
import com.harold.groundzero.block.LayerBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Buildings coming down after the shock has gone through them. The blast knocks out walls and
 * columns; whatever is then left with no path for its weight down to the ground falls. A floor
 * can still reach out a few blocks from the wall or column under it, as real beams and slabs do,
 * but no further. What falls is broken up and lands as a heap of rubble on whatever is below.
 */
public final class Collapse {
    private Collapse() {
    }

    /** blocks a floor or beam can reach sideways from the nearest support */
    private static final int SPAN = 6;
    /** margin read round the chunk, so supports just over the border count */
    private static final int M = 8;
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private static final byte EMPTY = 0, GROUND = 1, BUILT = 2;

    /** Brings down what has lost its support in one chunk. Returns blocks changed. */
    public static int run(ServerLevel level, LevelChunk chunk, Blast b, RandomSource rand) {
        int x0 = chunk.getPos().getMinBlockX() - M, z0 = chunk.getPos().getMinBlockZ() - M;
        int w = 16 + 2 * M;
        int yLo = Math.max(level.getMinBuildHeight() + 1, (int) Math.floor(b.groundY) - 24);
        int yHi = yLo;
        LevelChunk[][] chunks = new LevelChunk[3][3];
        for (int i = 0; i < 3; i++) {
            for (int k = 0; k < 3; k++) {
                chunks[i][k] = level.getChunkSource().getChunkNow(chunk.getPos().x - 1 + i, chunk.getPos().z - 1 + k);
            }
        }
        for (int lx = 0; lx < w; lx++) {
            for (int lz = 0; lz < w; lz++) {
                LevelChunk c = chunks[(lx + 8) >> 4][(lz + 8) >> 4];
                if (c == null) continue;
                yHi = Math.max(yHi, c.getHeight(Heightmap.Types.WORLD_SURFACE, (x0 + lx) & 15, (z0 + lz) & 15));
            }
        }
        yHi = Math.min(yHi, (level.getMaxBuildHeight() - 1));
        int h = yHi - yLo + 1;
        if (h <= 1) return 0;
        byte[] cell = new byte[w * w * h];
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        boolean any = false;
        for (int lx = 0; lx < w; lx++) {
            for (int lz = 0; lz < w; lz++) {
                LevelChunk c = chunks[(lx + 8) >> 4][(lz + 8) >> 4];
                for (int y = 0; y < h; y++) {
                    int i = (y * w + lz) * w + lx;
                    if (c == null) {
                        cell[i] = GROUND; // cannot see it: assume it holds
                        continue;
                    }
                    BlockState s = c.getBlockState(p.set(x0 + lx, yLo + y, z0 + lz));
                    if (s.isAir() || s.canBeReplaced() || !s.getFluidState().isEmpty()) continue;
                    if (Materials.terrain(s) || s.is(BlockTags.LEAVES) || s.is(Blocks.BEDROCK)) {
                        cell[i] = GROUND;
                    } else {
                        cell[i] = BUILT;
                        any = true;
                    }
                }
            }
        }
        if (!any) return 0;
        // spread support up from the ground through what is built; sideways only as far as a span reaches
        byte[] span = new byte[cell.length];
        java.util.Arrays.fill(span, Byte.MAX_VALUE);
        int[][] queues = new int[SPAN + 1][];
        int[] qn = new int[SPAN + 1];
        for (int i = 0; i <= SPAN; i++) queues[i] = new int[64];
        for (int y = 0; y < h; y++) {
            for (int lz = 0; lz < w; lz++) {
                for (int lx = 0; lx < w; lx++) {
                    int i = (y * w + lz) * w + lx;
                    if (cell[i] != BUILT) continue;
                    boolean seated = y == 0 || cell[i - w * w] == GROUND;
                    // standing against ground at its side (a wall built into a hill) also holds
                    if (!seated) {
                        seated = (lx > 0 && cell[i - 1] == GROUND) || (lx < w - 1 && cell[i + 1] == GROUND)
                                || (lz > 0 && cell[i - w] == GROUND) || (lz < w - 1 && cell[i + w] == GROUND);
                    }
                    if (seated) {
                        span[i] = 0;
                        qn[0] = push(queues, qn, 0, i);
                    }
                }
            }
        }
        for (int s = 0; s <= SPAN; s++) {
            for (int qi = 0; qi < qn[s]; qi++) {
                int i = queues[s][qi];
                if (span[i] != s) continue;
                int lx = i % w, lz = (i / w) % w, y = i / (w * w);
                // straight up and down: the load path continues at the same span
                if (y + 1 < h) relax(cell, span, queues, qn, i + w * w, s);
                if (y > 0) relax(cell, span, queues, qn, i - w * w, s);
                if (s < SPAN) {
                    if (lx > 0) relax(cell, span, queues, qn, i - 1, s + 1);
                    if (lx < w - 1) relax(cell, span, queues, qn, i + 1, s + 1);
                    if (lz > 0) relax(cell, span, queues, qn, i - w, s + 1);
                    if (lz < w - 1) relax(cell, span, queues, qn, i + w, s + 1);
                    // one step up and over: stepped slab roofs and stair-like builds touch only at an
                    // edge, but the pieces still bear on each other
                    if (y + 1 < h) {
                        int u = i + w * w;
                        if (lx > 0) relax(cell, span, queues, qn, u - 1, s + 1);
                        if (lx < w - 1) relax(cell, span, queues, qn, u + 1, s + 1);
                        if (lz > 0) relax(cell, span, queues, qn, u - w, s + 1);
                        if (lz < w - 1) relax(cell, span, queues, qn, u + w, s + 1);
                    }
                }
            }
        }
        // whatever in this chunk was not reached comes down
        int changed = 0, fallers = 0, columns = 0;
        for (int lx = M; lx < M + 16; lx++) {
            for (int lz = M; lz < M + 16; lz++) {
                int removed = 0, lowest = -1;
                BlockState sample = null;
                for (int y = h - 1; y >= 0; y--) {
                    int i = (y * w + lz) * w + lx;
                    if (cell[i] != BUILT || span[i] != Byte.MAX_VALUE) continue;
                    p.set(x0 + lx, yLo + y, z0 + lz);
                    BlockState s = level.getBlockState(p);
                    if (Materials.strength(s) == Double.MAX_VALUE) {
                        // something the blast cannot break (Jumbo's steel) falls whole and lands intact
                        FallingBlockEntity.fall(level, p.immutable(), s);
                        cell[i] = EMPTY;
                        changed++;
                        continue;
                    }
                    if (removed == 0 && fallers < 12 && rand.nextInt(3) == 0) {
                        // a few pieces visibly drop; the rest is too broken up to see as blocks
                        FallingBlockEntity.fall(level, p.immutable(), s);
                        fallers++;
                    } else {
                        level.setBlock(p, Blocks.AIR.defaultBlockState(), FLAGS);
                    }
                    if (sample == null || rand.nextInt(4) == 0) sample = s;
                    removed++;
                    lowest = y;
                    cell[i] = EMPTY;
                }
                if (removed == 0) continue;
                columns++;
                changed += removed;
                // the heap lands on whatever still stands below
                int land = lowest - 1;
                while (land >= 0 && cell[(land * w + lz) * w + lx] == EMPTY) land--;
                int heap = Math.min(12, Math.max(1, (int) Math.round(removed * 0.3)));
                for (int k = 1; k <= heap; k++) {
                    p.set(x0 + lx, yLo + land + k, z0 + lz);
                    if (!level.getBlockState(p).isAir()) break;
                    BlockState debris;
                    if (k == heap) {
                        debris = ModContent.RUBBLE.get().defaultBlockState().setValue(LayerBlock.LAYERS, 2 + rand.nextInt(6));
                    } else {
                        int r = rand.nextInt(10);
                        debris = r < 4 ? Blocks.COBBLESTONE.defaultBlockState() : r < 7 ? Blocks.GRAVEL.defaultBlockState()
                                : (sample != null && sample.isCollisionShapeFullBlock(level, p) ? sample : ModContent.RUBBLE.get().defaultBlockState().setValue(LayerBlock.LAYERS, 8));
                    }
                    level.setBlock(p, debris, FLAGS);
                }
                if (rand.nextInt(6) == 0) {
                    level.sendParticles(ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, x0 + lx + 0.5, yLo + land + heap + 1, z0 + lz + 0.5, 2, 0.6, 0.4, 0.6, 0.01);
                }
            }
        }
        if (columns > 8) {
            int cx = chunk.getPos().getMinBlockX() + 8, cz = chunk.getPos().getMinBlockZ() + 8;
            level.playSound(null, cx, b.groundY + 4, cz, ModContent.RUMBLE.get(), SoundSource.BLOCKS, Math.min(4F, columns / 40F), 0.7F + rand.nextFloat() * 0.3F);
        }
        return changed;
    }

    private static void relax(byte[] cell, byte[] span, int[][] queues, int[] qn, int j, int s) {
        if (cell[j] != BUILT || span[j] <= s) return;
        span[j] = (byte) s;
        qn[s] = push(queues, qn, s, j);
    }

    private static int push(int[][] queues, int[] qn, int s, int v) {
        int n = qn[s];
        if (n == queues[s].length) queues[s] = java.util.Arrays.copyOf(queues[s], n * 2);
        queues[s][n] = v;
        return n + 1;
    }
}
