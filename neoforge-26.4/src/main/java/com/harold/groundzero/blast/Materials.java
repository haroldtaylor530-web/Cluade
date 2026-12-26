package com.harold.groundzero.blast;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

import com.harold.groundzero.ModContent;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;

/** What heat and blast do to each kind of block. */
public final class Materials {
    private Materials() {
    }

    private static final Set<String> SOIL = Set.of("grass_block", "podzol", "mycelium", "farmland", "dirt_path", "moss_block", "rooted_dirt");
    private static final Set<String> NATURAL_STONE = Set.of("stone", "andesite", "diorite", "granite", "tuff", "smooth_stone",
            "polished_andesite", "polished_diorite", "polished_granite", "calcite");
    private static final Set<String> TERRAIN = Set.of("dirt", "coarse_dirt", "grass_block", "podzol", "mycelium", "farmland", "dirt_path",
            "rooted_dirt", "mud", "moss_block", "clay", "sand", "red_sand", "gravel", "sandstone", "red_sandstone", "stone", "deepslate",
            "andesite", "diorite", "granite", "tuff", "calcite", "dripstone_block", "terracotta", "bedrock", "snow_block", "ice",
            "packed_ice", "blue_ice", "netherrack", "soul_sand", "soul_soil", "basalt", "blackstone", "end_stone", "magma_block",
            "suspicious_sand", "suspicious_gravel", "mangrove_roots", "muddy_mangrove_roots", "powder_snow", "pale_moss_block");

    private static final Map<Block, Boolean> TERRAIN_CACHE = new IdentityHashMap<>();

    private static String path(BlockState s) {
        return BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
    }

    /** Natural ground, which the overpressure does not knock down (only the crater digs it out). */
    public static boolean terrain(BlockState s) {
        Block b = s.getBlock();
        Boolean c = TERRAIN_CACHE.get(b);
        if (c != null) return c;
        String p = path(s);
        boolean t = TERRAIN.contains(p) || p.endsWith("_ore") || p.endsWith("_terracotta") || s.is(BlockTags.BASE_STONE_OVERWORLD)
                || s.is(BlockTags.BASE_STONE_NETHER) || s.is(ModContent.SCORCHED_EARTH.get()) || s.is(ModContent.SCORCHED_STONE.get())
                || s.is(ModContent.TRINITITE.get()) || s.is(ModContent.RUBBLE.get()) || s.is(ModContent.ASH.get());
        synchronized (TERRAIN_CACHE) {
            TERRAIN_CACHE.put(b, t);
        }
        return t;
    }

    /**
     * The block after a flash of {@code q} cal/cm² (already allowing for the angle it was struck
     * at), or {@code null} to leave it be. {@code fused} marks ground inside the fireball's footprint.
     */
    public static BlockState heat(BlockState s, double q, boolean fused, int seed) {
        if (s.isAir() || q < 4) return null;
        if (fused && q > 200) {
            // trinitite is fused quartz sand: a thin glassy crust forms on top of sand (placed above it)
            if (isSand(s)) return ModContent.TRINITITE_LAYER.get().defaultBlockState().setValue(net.minecraft.world.level.block.SnowLayerBlock.LAYERS, 1);
        }
        // plants, flowers, snow: gone in an instant
        if (s.is(Blocks.SNOW)) return q >= 4 ? Blocks.AIR.defaultBlockState() : null;
        if (s.is(BlockTags.LEAVES)) {
            if (q < 10) return null;
            return (seed & 31) == 0 && q < 30 ? Blocks.FIRE.defaultBlockState() : Blocks.AIR.defaultBlockState();
        }
        if (s.is(BlockTags.CROPS) || s.is(BlockTags.SAPLINGS) || s.is(BlockTags.FLOWERS) || s.is(Blocks.SHORT_GRASS) || s.is(Blocks.TALL_GRASS)
                || s.is(Blocks.FERN) || s.is(Blocks.LARGE_FERN) || s.is(Blocks.DEAD_BUSH) || s.is(Blocks.VINE) || s.is(Blocks.SHORT_DRY_GRASS)
                || s.is(Blocks.TALL_DRY_GRASS) || s.is(Blocks.BUSH) || s.is(Blocks.LEAF_LITTER) || s.is(Blocks.SWEET_BERRY_BUSH)) {
            return q >= 6 ? Blocks.AIR.defaultBlockState() : null;
        }
        if (s.is(BlockTags.WOOL) || s.is(BlockTags.WOOL_CARPETS) || s.is(Blocks.HAY_BLOCK) || s.is(BlockTags.BEDS)) {
            return q >= 10 ? ((seed & 3) == 0 ? Blocks.FIRE.defaultBlockState() : Blocks.AIR.defaultBlockState()) : null;
        }
        String p = path(s);
        if (SOIL.contains(p)) return q >= 12 ? ModContent.SCORCHED_EARTH.get().defaultBlockState() : null;
        if (s.is(BlockTags.LOGS)) {
            if (q < 15) return null;
            BlockState c = ModContent.CHARRED_LOG.get().defaultBlockState();
            if (s.hasProperty(RotatedPillarBlock.AXIS)) c = c.setValue(RotatedPillarBlock.AXIS, s.getValue(RotatedPillarBlock.AXIS));
            return c;
        }
        if (s.is(BlockTags.PLANKS)) return q >= 20 ? ModContent.CHARRED_PLANKS.get().defaultBlockState() : null;
        if (s.is(BlockTags.WOODEN_STAIRS) || s.is(BlockTags.WOODEN_SLABS) || s.is(BlockTags.WOODEN_FENCES) || s.is(BlockTags.WOODEN_DOORS)
                || s.is(BlockTags.WOODEN_TRAPDOORS) || s.is(BlockTags.WOODEN_PRESSURE_PLATES) || s.is(BlockTags.FENCE_GATES)) {
            return q >= 35 ? Blocks.AIR.defaultBlockState() : null;
        }
        // stone does not burn, but the surface of granite blisters and darkens, as at Hiroshima
        if (q < 45) return null;
        if (NATURAL_STONE.contains(p)) return ModContent.SCORCHED_STONE.get().defaultBlockState();
        if (p.equals("cobblestone") || p.equals("mossy_cobblestone")) return ModContent.SCORCHED_COBBLESTONE.get().defaultBlockState();
        if (p.endsWith("stone_bricks")) return ModContent.SCORCHED_STONE_BRICKS.get().defaultBlockState();
        if (p.equals("bricks") || p.equals("mud_bricks")) return q >= 60 ? ModContent.SCORCHED_BRICKS.get().defaultBlockState() : null;
        if (p.endsWith("_concrete")) return q >= 50 ? ModContent.SCORCHED_CONCRETE.get().defaultBlockState() : null;
        return null;
    }

    public static boolean isSand(BlockState s) {
        return s.is(BlockTags.SAND) || s.is(Blocks.SANDSTONE) || s.is(Blocks.RED_SANDSTONE) || s.is(Blocks.SUSPICIOUS_SAND);
    }

    /** Overpressure (psi) it takes to knock a block down. */
    public static double strength(BlockState s) {
        String p = path(s);
        if (p.contains("glass")) return 0.5; // windows go first, and far out
        if (s.is(BlockTags.LEAVES)) return 3;
        if (s.canBeReplaced()) return 4;
        float res = s.getBlock().getExplosionResistance();
        if (res >= 600) return Double.MAX_VALUE; // obsidian, bedrock-like
        return 1.0 + 2.0 * res;
    }
}
