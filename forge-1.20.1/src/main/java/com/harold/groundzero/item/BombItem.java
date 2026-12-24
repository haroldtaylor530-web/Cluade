package com.harold.groundzero.item;

import com.harold.groundzero.entity.BombEntity;
import com.harold.groundzero.net.Net;
import com.harold.groundzero.weapon.Fuze;
import com.harold.groundzero.weapon.Weapon;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * A weapon in the inventory. Use it on the ground to set it down; use it while gliding or high
 * in the air to drop it; sneak-use it to open its arming panel.
 */
public class BombItem extends Item {
    private final Weapon weapon;

    public BombItem(Properties p, Weapon weapon) {
        super(p);
        this.weapon = weapon;
    }

    public Weapon weapon() {
        return weapon;
    }

    public static Fuze fuze(ItemStack stack) {
        Weapon w = ((BombItem) stack.getItem()).weapon;
        return Fuze.load(stack.getTag() != null ? stack.getTag().getCompound("Fuze") : new net.minecraft.nbt.CompoundTag(), w);
    }

    public static void setFuze(ItemStack stack, Fuze f) {
        stack.getOrCreateTag().put("Fuze", f.save());
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Player player = ctx.getPlayer();
        if (player != null && player.isShiftKeyDown()) {
            if (player instanceof ServerPlayer sp) Net.openPanel(sp, ctx.getHand());
            return InteractionResult.SUCCESS;
        }
        Level level = ctx.getLevel();
        if (level.isClientSide) return InteractionResult.SUCCESS;
        Vec3 at = ctx.getClickLocation();
        BombEntity bomb = BombEntity.create(level, weapon, fuze(ctx.getItemInHand()));
        bomb.moveTo(at.x, Math.floor(at.y + 0.001), at.z, player != null ? player.getYRot() : 0, 0);
        level.addFreshEntity(bomb);
        if (player == null || !player.getAbilities().instabuild) ctx.getItemInHand().shrink(1);
        return InteractionResult.SUCCESS;
    }

    @Override
    public net.minecraft.world.InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, player.getBlockX(), player.getBlockZ());
        boolean aloft = player.isFallFlying() || (!player.onGround() && player.getY() - ground > 8) || player.getAbilities().flying;
        if (aloft) {
            if (level.isClientSide) return net.minecraft.world.InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
            BombEntity bomb = BombEntity.create(level, weapon, fuze(stack));
            bomb.moveTo(player.getX(), player.getY() - weapon.diameter() - 1.5, player.getZ(), player.getYRot(), 0);
            bomb.release(player.getDeltaMovement());
            level.addFreshEntity(bomb);
            if (!player.getAbilities().instabuild) stack.shrink(1);
            return net.minecraft.world.InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
        }
        if (player instanceof ServerPlayer sp) Net.openPanel(sp, hand);
        return net.minecraft.world.InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return fuze(stack).live();
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, java.util.List<Component> list, TooltipFlag flag) {
        java.util.function.Consumer<Component> tip = list::add;
        Fuze f = fuze(stack);
        tip.accept(Component.literal(yieldText(f.yield()) + (weapon.dialAYield() ? " (selectable)" : "")).withStyle(ChatFormatting.GOLD));
        tip.accept(Component.literal(String.format("%.2f m long, %.2f m across, %,.0f kg", weapon.length(), weapon.diameter(), weapon.mass()))
                .withStyle(ChatFormatting.GRAY));
        tip.accept(Component.literal(weapon.blurb()).withStyle(ChatFormatting.DARK_GRAY));
        tip.accept(Component.literal(f.live() ? "ARMED - " + f.mode().name().toLowerCase() : "Safe").withStyle(f.live() ? ChatFormatting.RED : ChatFormatting.GREEN));
    }

    public static String yieldText(double kt) {
        if (kt >= 1000) return String.format("%,.1f megatons", kt / 1000);
        if (kt >= 1) return String.format("%,.0f kilotons", kt);
        return String.format("%,.0f tons", kt * 1000);
    }
}
