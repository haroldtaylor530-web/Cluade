package com.harold.corpsedecay.world;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;

/**
 * Base for the mod's world features. Since 26.3 a feature is its own configuration and is
 * registered by its codec; these take no settings, so each codec just hands back the one instance.
 * The {@link Ctx} keeps the old place-context style the features were written against.
 */
public abstract class ModFeature implements Feature {
    private final MapCodec<ModFeature> codec = MapCodec.unit(this);

    @Override
    public MapCodec<? extends Feature> codec() {
        return codec;
    }

    @Override
    public final boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        return place(new Ctx(level, generator, random, origin));
    }

    public abstract boolean place(Ctx ctx);

    public record Ctx(WorldGenLevel level, ChunkGenerator chunkGenerator, RandomSource random, BlockPos origin) {
    }
}
