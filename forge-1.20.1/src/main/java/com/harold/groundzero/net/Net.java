package com.harold.groundzero.net;

import java.util.function.Supplier;

import com.harold.groundzero.GroundZero;
import com.harold.groundzero.blast.Blast;
import com.harold.groundzero.blast.BlastManager;
import com.harold.groundzero.entity.BombEntity;
import com.harold.groundzero.item.BombItem;
import com.harold.groundzero.weapon.Fuze;
import com.harold.groundzero.weapon.Weapon;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/** The mod's packets. */
public final class Net {
    private Net() {
    }

    private static final String VERSION = "1";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(GroundZero.id("main"), () -> VERSION, VERSION::equals, VERSION::equals);

    /** A burst, for every player in the dimension: the flash, the fireball, the cloud, the boom. */
    public record BlastMsg(long id, double x, double y, double z, double groundY, double kt, long t0, String weapon) {
        void write(FriendlyByteBuf buf) {
            buf.writeLong(id);
            buf.writeDouble(x);
            buf.writeDouble(y);
            buf.writeDouble(z);
            buf.writeDouble(groundY);
            buf.writeDouble(kt);
            buf.writeLong(t0);
            buf.writeUtf(weapon);
        }

        static BlastMsg read(FriendlyByteBuf buf) {
            return new BlastMsg(buf.readLong(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readDouble(),
                    buf.readLong(), buf.readUtf());
        }
    }

    /** Opens the arming panel, for a bomb in the world ({@code entity} >= 0) or one held in a hand. */
    public record PanelMsg(int entity, int hand, String weapon, Fuze fuze) {
        void write(FriendlyByteBuf buf) {
            buf.writeVarInt(entity + 1);
            buf.writeVarInt(hand);
            buf.writeUtf(weapon);
            fuze.write(buf);
        }

        static PanelMsg read(FriendlyByteBuf buf) {
            return new PanelMsg(buf.readVarInt() - 1, buf.readVarInt(), buf.readUtf(), Fuze.read(buf));
        }
    }

    /** The panel's settings, sent back. */
    public record SetFuzeMsg(int entity, int hand, Fuze fuze) {
        void write(FriendlyByteBuf buf) {
            buf.writeVarInt(entity + 1);
            buf.writeVarInt(hand);
            fuze.write(buf);
        }

        static SetFuzeMsg read(FriendlyByteBuf buf) {
            return new SetFuzeMsg(buf.readVarInt() - 1, buf.readVarInt(), Fuze.read(buf));
        }
    }

    /** Dose rate where the player stands (Sv/h) and the dose they have taken (Sv), for the meters. */
    public record MeterMsg(double rate, double dose) {
        void write(FriendlyByteBuf buf) {
            buf.writeDouble(rate);
            buf.writeDouble(dose);
        }

        static MeterMsg read(FriendlyByteBuf buf) {
            return new MeterMsg(buf.readDouble(), buf.readDouble());
        }
    }

    public static void sendMeter(ServerPlayer p, double rate, double dose) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new MeterMsg(rate, dose));
    }

    public static void register() {
        int i = 0;
        CHANNEL.registerMessage(i++, BlastMsg.class, BlastMsg::write, BlastMsg::read, (m, ctx) -> {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.harold.groundzero.client.ClientNet.blast(m)));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(i++, PanelMsg.class, PanelMsg::write, PanelMsg::read, (m, ctx) -> {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.harold.groundzero.client.ClientNet.panel(m)));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(i++, MeterMsg.class, MeterMsg::write, MeterMsg::read, (m, ctx) -> {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.harold.groundzero.client.ClientRadiation.meter(m.rate(), m.dose())));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(i++, SetFuzeMsg.class, SetFuzeMsg::write, SetFuzeMsg::read, Net::setFuze);
    }

    public static BlastMsg msg(Blast b) {
        return new BlastMsg(b.id, b.x, b.y, b.z, b.groundY, b.kt, b.t0, b.weapon);
    }

    public static void sendBlast(ServerLevel level, Blast b) {
        CHANNEL.send(PacketDistributor.DIMENSION.with(level::dimension), msg(b));
    }

    /** A player arriving sees the clouds of blasts that are still hanging in the sky. */
    public static void catchUp(Player p) {
        if (!(p instanceof ServerPlayer sp) || !(sp.level() instanceof ServerLevel sl)) return;
        long now = sl.getGameTime();
        for (Blast b : BlastManager.blasts(sl)) {
            if (now - b.t0 < 20L * 60 * 40) CHANNEL.send(PacketDistributor.PLAYER.with(() -> sp), msg(b));
        }
    }

    public static void openPanel(ServerPlayer p, BombEntity bomb) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new PanelMsg(bomb.getId(), 0, bomb.weapon().id(), bomb.fuze()));
    }

    public static void openPanel(ServerPlayer p, InteractionHand hand) {
        ItemStack stack = p.getItemInHand(hand);
        if (!(stack.getItem() instanceof BombItem bi)) return;
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new PanelMsg(-1, hand.ordinal(), bi.weapon().id(), BombItem.fuze(stack)));
    }

    public static void sendToServer(SetFuzeMsg m) {
        CHANNEL.sendToServer(m);
    }

    private static void setFuze(SetFuzeMsg m, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer p = ctx.get().getSender();
        ctx.get().enqueueWork(() -> {
            if (p == null) return;
            if (m.entity >= 0) {
                Entity e = p.level().getEntity(m.entity);
                if (e instanceof BombEntity bomb && bomb.distanceToSqr(p) < 12 * 12 && !bomb.isFalling()) bomb.setFuze(m.fuze);
            } else {
                InteractionHand hand = InteractionHand.values()[Math.floorMod(m.hand, 2)];
                ItemStack stack = p.getItemInHand(hand);
                if (stack.getItem() instanceof BombItem bi) BombItem.setFuze(stack, m.fuze.sanitise(bi.weapon()));
            }
        });
        ctx.get().setPacketHandled(true);
    }

    public static Weapon weapon(String id) {
        return Weapon.byId(id);
    }
}
