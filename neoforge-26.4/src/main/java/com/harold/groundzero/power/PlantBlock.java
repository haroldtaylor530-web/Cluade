package com.harold.groundzero.power;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** A machine or reactor part; what it holds lives in {@link PowerState}, the work in {@link PlantManager}. */
public class PlantBlock extends Block {
    public final Role role;

    public PlantBlock(Properties p, Role role) {
        super(p);
        this.role = role;
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        super.onPlace(state, level, pos, old, moving);
        if (level instanceof ServerLevel sl && !old.is(this)) PlantManager.placed(sl, pos, role);
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (!(level instanceof ServerLevel sl)) return InteractionResult.SUCCESS;
        return PlantManager.click(sl, pos, role, player, stack, player.isShiftKeyDown()) ? InteractionResult.CONSUME : InteractionResult.PASS;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!(level instanceof ServerLevel sl)) return InteractionResult.SUCCESS;
        return PlantManager.click(sl, pos, role, player, ItemStack.EMPTY, player.isShiftKeyDown()) ? InteractionResult.CONSUME : InteractionResult.PASS;
    }

    @Override
    protected boolean isSignalSource(BlockState state) {
        return role == Role.TURBINE;
    }

    @Override
    protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction dir) {
        return role == Role.TURBINE ? PlantManager.output(pos) : 0;
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return role == Role.CONTROLLER;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos, Direction dir) {
        return role == Role.CONTROLLER ? PlantManager.output(pos) : 0;
    }
}
