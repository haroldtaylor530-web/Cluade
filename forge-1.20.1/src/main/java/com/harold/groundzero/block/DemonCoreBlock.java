package com.harold.groundzero.block;

import com.harold.groundzero.ModContent;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The demon core on Slotin's bench: plutonium in a beryllium reflector, the top half propped open. */
public class DemonCoreBlock extends Block {
    private static final VoxelShape SHAPE = Block.box(5.9, 0, 1, 10.1, 4.3, 11.6);
    private final boolean active;

    public DemonCoreBlock(Properties p, boolean active) {
        super(p);
        this.active = active;
    }

    @Override
    @SuppressWarnings("deprecation")
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPE;
    }

    @Override
    @SuppressWarnings("deprecation")
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (active) return InteractionResult.PASS;
        // the screwdriver slips
        if (!level.isClientSide) {
            level.setBlock(pos, ModContent.ACTIVE_DEMON_CORE.get().defaultBlockState(), 3);
            level.playSound(null, pos, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.3F, 2F);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
