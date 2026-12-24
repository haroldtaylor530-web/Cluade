package com.harold.groundzero.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.BrushItem;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Ash or rubble lying in layers like snow. Rubble stays until dug out. Ash can be cleaned away:
 * a brush sweeps it off a layer at a time (uncovering any flash shadow beneath), a shovel digs it,
 * and rain slowly washes exposed ash away.
 */
public class LayerBlock extends SnowLayerBlock {
    private final boolean washes;

    public LayerBlock(Properties p, boolean washes) {
        super(p);
        this.washes = washes;
    }

    @Override
    protected boolean isRandomlyTicking(BlockState state) {
        return washes;
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        // rain washes ash away, a layer at a time
        if (washes && level.isRainingAt(pos.above()) && random.nextInt(3) == 0) remove(level, pos, state, 1);
    }

    @Override
    protected net.minecraft.world.InteractionResult useItemOn(net.minecraft.world.item.ItemStack stack, BlockState state, net.minecraft.world.level.Level level, BlockPos pos,
            net.minecraft.world.entity.player.Player player, net.minecraft.world.InteractionHand hand, net.minecraft.world.phys.BlockHitResult hit) {
        if (!washes || !(stack.getItem() instanceof BrushItem)) return net.minecraft.world.InteractionResult.TRY_WITH_EMPTY_HAND;
        if (!level.isClientSide()) {
            remove(level, pos, state, 1);
            stack.hurtAndBreak(1, player, hand == net.minecraft.world.InteractionHand.MAIN_HAND ? net.minecraft.world.entity.EquipmentSlot.MAINHAND : net.minecraft.world.entity.EquipmentSlot.OFFHAND);
        }
        level.playSound(player, pos, SoundEvents.BRUSH_SAND, SoundSource.BLOCKS, 1F, 1F);
        if (level.isClientSide()) {
            for (int i = 0; i < 8; i++) {
                level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, state), pos.getX() + level.getRandom().nextDouble(),
                        pos.getY() + state.getValue(LAYERS) / 8.0, pos.getZ() + level.getRandom().nextDouble(), 0, 0.05, 0);
            }
        }
        return net.minecraft.world.InteractionResult.SUCCESS;
    }

    /** Takes {@code n} layers off; the last one leaves the surface bare. */
    public static void remove(net.minecraft.world.level.Level level, BlockPos pos, BlockState state, int n) {
        int left = state.getValue(LAYERS) - n;
        level.setBlock(pos, left > 0 ? state.setValue(LAYERS, left) : Blocks.AIR.defaultBlockState(), 3);
    }

    /** Adds {@code n} layers to {@code state} (which may be air or a partial layer), up to a full block. */
    public BlockState add(BlockState state, int n) {
        int have = state.is(this) ? state.getValue(LAYERS) : 0;
        return defaultBlockState().setValue(LAYERS, Math.max(1, Math.min(8, have + n)));
    }
}
