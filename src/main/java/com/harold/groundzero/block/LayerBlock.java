package com.harold.groundzero.block;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Ash or rubble lying in layers like snow, which never melts. */
public class LayerBlock extends SnowLayerBlock {
    public LayerBlock(Properties p) {
        super(p);
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        // stays put
    }

    /** Adds {@code n} layers to {@code state} (which may be air or a partial layer), up to a full block. */
    public BlockState add(BlockState state, int n) {
        int have = state.is(this) ? state.getValue(LAYERS) : 0;
        return defaultBlockState().setValue(LAYERS, Math.max(1, Math.min(8, have + n)));
    }
}
