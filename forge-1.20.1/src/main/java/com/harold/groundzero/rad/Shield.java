package com.harold.groundzero.rad;

import com.harold.groundzero.blast.Radiation;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** How much radiation gets through the blocks between a source and a body. */
public final class Shield {
    private Shield() {
    }

    /** What a block counts as for shielding, by what it is made of. */
    static String material(BlockState s) {
        if (s.isAir()) return "air";
        if (s.getFluidState().is(FluidTags.WATER)) return "water";
        if (s.is(BlockTags.LEAVES)) return "leaves";
        // iron doors and hatches are steel plate a hand's breadth thick: blast-door stuff
        if ((s.getBlock() instanceof net.minecraft.world.level.block.DoorBlock || s.getBlock() instanceof net.minecraft.world.level.block.TrapDoorBlock)
                && net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath().contains("iron")) return "plate";
        if (!s.canOcclude()) return "glass"; // glass, panes, slabs, fences: thin stuff
        if (metal(s)) return "metal";
        if (s.is(BlockTags.MINEABLE_WITH_AXE)) return "wood";
        if (s.is(BlockTags.MINEABLE_WITH_SHOVEL)) return "earth";
        if (s.is(BlockTags.MINEABLE_WITH_PICKAXE)) return "stone";
        return "earth";
    }

    private static final java.util.Map<net.minecraft.world.level.block.Block, Boolean> METAL = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * Solid metal: iron, gold, copper and netherite blocks, anvils, and other mods' lead, steel and
     * tungsten. Several times denser than stone, so a block of it stops far more gamma.
     */
    static boolean metal(BlockState s) {
        return METAL.computeIfAbsent(s.getBlock(), b -> {
            String p = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(b).getPath();
            if (p.contains("ore") || p.contains("glass") || p.contains("door") || p.contains("trapdoor") || p.contains("bars")
                    || p.contains("chain") || p.contains("lantern") || p.contains("rail")) return false;
            return p.equals("iron_block") || p.equals("gold_block") || p.equals("netherite_block") || p.equals("raw_iron_block")
                    || p.equals("raw_gold_block") || p.equals("raw_copper_block") || p.endsWith("copper") || p.contains("copper_block")
                    || p.contains("cut_copper") || p.contains("anvil") || p.equals("lodestone") || p.contains("lead")
                    || p.contains("steel") || p.contains("tungsten");
        });
    }

    private static BlockState at(ServerLevel level, int x, int y, int z, BlockPos.MutableBlockPos p) {
        LevelChunk c = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
        return c == null ? null : c.getBlockState(p.set(x, y, z));
    }

    /**
     * Fraction of the radiation from {@code source} that reaches {@code to}, walking the blocks
     * between them exactly for {@code exact} metres from the body, then (for far sources) asking
     * only whether a hill is in the way, round which some radiation still scatters through the air.
     */
    public static double line(ServerLevel level, Vec3 to, Vec3 source, boolean prompt, double exact, BlockPos skip) {
        Vec3 d = source.subtract(to);
        double dist = d.length();
        if (dist < 0.5) return 1;
        Vec3 dir = d.scale(1 / dist);
        double run = Math.min(dist, exact);
        int x = Mth.floor(to.x), y = Mth.floor(to.y), z = Mth.floor(to.z);
        int sx = dir.x > 0 ? 1 : -1, sy = dir.y > 0 ? 1 : -1, sz = dir.z > 0 ? 1 : -1;
        double tdx = Math.abs(1 / dir.x), tdy = Math.abs(1 / dir.y), tdz = Math.abs(1 / dir.z);
        double tx = (dir.x > 0 ? (x + 1 - to.x) : (to.x - x)) * tdx;
        double ty = (dir.y > 0 ? (y + 1 - to.y) : (to.y - y)) * tdy;
        double tz = (dir.z > 0 ? (z + 1 - to.z) : (to.z - z)) * tdz;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        double f = 1, t = 0, last = 0;
        while (t < run && f > 1e-6) {
            int bx = x, by = y, bz = z;
            if (tx < ty && tx < tz) {
                x += sx; t = tx; tx += tdx;
            } else if (ty < tz) {
                y += sy; t = ty; ty += tdy;
            } else {
                z += sz; t = tz; tz += tdz;
            }
            double len = Math.min(t, run) - last;
            last = Math.min(t, run);
            if (by > level.getMaxBuildHeight() || by < level.getMinBuildHeight()) continue;
            if (skip != null && bx == skip.getX() && by == skip.getY() && bz == skip.getZ()) continue;
            BlockState s = at(level, bx, by, bz, p);
            if (s == null) continue;
            String m = material(s);
            if (!m.equals("air")) f *= Math.pow(Radiation.transmission(m, prompt), len);
        }
        if (dist <= exact || f <= 1e-6) return f;
        // further out: does a hill stand in the way?
        double step = 8;
        for (double s = exact; s < dist; s += step) {
            double px = to.x + dir.x * s, py = to.y + dir.y * s, pz = to.z + dir.z * s;
            if (py > level.getMaxBuildHeight()) break;
            int bx = Mth.floor(px), bz = Mth.floor(pz);
            LevelChunk c = level.getChunkSource().getChunkNow(bx >> 4, bz >> 4);
            if (c == null) continue;
            if (c.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx & 15, bz & 15) > py + 2) return f * 0.03; // air scatter round the hill
            if (s > 1500) step = 24;
        }
        return f;
    }

    /**
     * Protection from fallout lying on the ground and the roofs around: the open sky counts for
     * about a third, each side for the rest. Thick walls, a roof and especially being below ground
     * cut it down (a basement can give a protection factor of 10 to 100, as civil defence taught).
     */
    public static double fallout(ServerLevel level, Vec3 eye) {
        double up = column(level, eye, 0, 1, 0, 16);
        double sides = 0;
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int[] d : dirs) {
            // the ground around: radiation comes in low, from fallout on the surface
            sides += column(level, eye.add(0, -0.8, 0), d[0], 0, d[1], 12);
        }
        return 0.35 * up + 0.65 * sides / 4;
    }

    private static double column(ServerLevel level, Vec3 from, int dx, int dy, int dz, int reach) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        double f = 1;
        int x = Mth.floor(from.x), y = Mth.floor(from.y), z = Mth.floor(from.z);
        for (int i = 1; i <= reach && f > 1e-5; i++) {
            int bx = x + dx * i, by = y + dy * i, bz = z + dz * i;
            if (by > level.getMaxBuildHeight() || by < level.getMinBuildHeight()) break;
            BlockState s = at(level, bx, by, bz, p);
            if (s == null) break;
            String m = material(s);
            if (!m.equals("air")) f *= Radiation.transmission(m, false);
        }
        return f;
    }
}
