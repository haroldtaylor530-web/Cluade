package com.harold.groundzero.power;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.transaction.Transaction;

/** The few calls that differ between Minecraft versions (this is the 26.4 side). */
public final class Compat {
    private Compat() {
    }

    public static String id(ItemStack s) {
        return BuiltInRegistries.ITEM.getKey(s.getItem()).toString();
    }

    public static ItemStack stack(String id, int n) {
        Identifier rl = Identifier.tryParse(id);
        return rl == null ? ItemStack.EMPTY : new ItemStack(BuiltInRegistries.ITEM.getValue(rl), n);
    }

    public static List<ItemStack> inventory(Player p) {
        List<ItemStack> l = new ArrayList<>();
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) l.add(p.getInventory().getItem(i));
        return l;
    }

    /** the game day a batch of hot material came out of the reactor or plant, or -1 */
    public static long madeDay(ItemStack s) {
        net.minecraft.world.item.component.CustomData d = s.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        return d == null ? -1 : d.copyTag().getLongOr("GZMadeDay", -1L);
    }

    public static void setMadeDay(ItemStack s, long day) {
        net.minecraft.world.item.component.CustomData.update(net.minecraft.core.component.DataComponents.CUSTOM_DATA, s, t -> t.putLong("GZMadeDay", day));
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
            EnergyHandler e = level.getCapability(Capabilities.Energy.BLOCK, pos.relative(d), d.getOpposite());
            if (e == null) continue;
            try (Transaction t = Transaction.openRoot()) {
                sent += e.insert(fe - sent, t);
                t.commit();
            }
        }
        return sent;
    }
}
