package com.harold.groundzero.power;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.ForgeCapabilities;

/** The few calls that differ between Minecraft versions (this is the 1.20.1 side). */
public final class Compat {
    private Compat() {
    }

    public static String id(ItemStack s) {
        return BuiltInRegistries.ITEM.getKey(s.getItem()).toString();
    }

    public static ItemStack stack(String id, int n) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        return rl == null ? ItemStack.EMPTY : new ItemStack(BuiltInRegistries.ITEM.get(rl), n);
    }

    public static List<ItemStack> inventory(Player p) {
        List<ItemStack> l = new ArrayList<>(p.getInventory().items);
        l.addAll(p.getInventory().offhand);
        return l;
    }

    /** the game day a batch of hot material came out of the reactor or plant, or -1 */
    public static long madeDay(ItemStack s) {
        return s.getTag() != null && s.getTag().contains("GZMadeDay") ? s.getTag().getLong("GZMadeDay") : -1;
    }

    public static void setMadeDay(ItemStack s, long day) {
        s.getOrCreateTag().putLong("GZMadeDay", day);
    }

    public static void say(Player p, Component c) {
        p.sendSystemMessage(c);
    }

    public static void particles(ServerLevel level, ParticleOptions type, double x, double y, double z, int n, double dx, double dy, double dz, double speed) {
        level.sendParticles(type, x, y, z, n, dx, dy, dz, speed);
    }

    /** Hands electricity (FE) to whatever energy-takers touch the turbine; returns how much went. */
    public static int pushEnergy(ServerLevel level, BlockPos pos, int fe) {
        int sent = 0;
        for (Direction d : Direction.values()) {
            if (sent >= fe) break;
            BlockEntity be = level.getBlockEntity(pos.relative(d));
            if (be == null) continue;
            final int left = fe - sent;
            sent += be.getCapability(ForgeCapabilities.ENERGY, d.getOpposite()).map(e -> e.canReceive() ? e.receiveEnergy(left, false) : 0).orElse(0);
        }
        return sent;
    }
}
