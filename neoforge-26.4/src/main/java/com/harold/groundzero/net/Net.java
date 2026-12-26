package com.harold.groundzero.net;

import com.harold.groundzero.GroundZero;
import com.harold.groundzero.blast.Blast;
import com.harold.groundzero.blast.BlastManager;
import com.harold.groundzero.entity.BombEntity;
import com.harold.groundzero.item.BombItem;
import com.harold.groundzero.weapon.Fuze;
import com.harold.groundzero.weapon.Weapon;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** The mod's packets. */
public final class Net {
    private Net() {
    }

    /** A burst, for every player in the dimension: the flash, the fireball, the cloud, the boom. */
    public record BlastMsg(long id, double x, double y, double z, double groundY, double kt, long t0, String weapon) implements CustomPacketPayload {
        public static final Type<BlastMsg> TYPE = new Type<>(GroundZero.id("blast"));
        public static final StreamCodec<RegistryFriendlyByteBuf, BlastMsg> CODEC = StreamCodec.of((buf, m) -> {
            buf.writeLong(m.id);
            buf.writeDouble(m.x);
            buf.writeDouble(m.y);
            buf.writeDouble(m.z);
            buf.writeDouble(m.groundY);
            buf.writeDouble(m.kt);
            buf.writeLong(m.t0);
            buf.writeUtf(m.weapon);
        }, buf -> new BlastMsg(buf.readLong(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readDouble(),
                buf.readLong(), buf.readUtf()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Opens the arming panel, for a bomb in the world ({@code entity} >= 0) or one held in a hand. */
    public record PanelMsg(int entity, int hand, String weapon, Fuze fuze) implements CustomPacketPayload {
        public static final Type<PanelMsg> TYPE = new Type<>(GroundZero.id("panel"));
        public static final StreamCodec<RegistryFriendlyByteBuf, PanelMsg> CODEC = StreamCodec.of((buf, m) -> {
            buf.writeVarInt(m.entity + 1);
            buf.writeVarInt(m.hand);
            buf.writeUtf(m.weapon);
            m.fuze.write(buf);
        }, buf -> new PanelMsg(buf.readVarInt() - 1, buf.readVarInt(), buf.readUtf(), Fuze.read(buf)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** The panel's settings, sent back. */
    public record SetFuzeMsg(int entity, int hand, Fuze fuze) implements CustomPacketPayload {
        public static final Type<SetFuzeMsg> TYPE = new Type<>(GroundZero.id("set_fuze"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SetFuzeMsg> CODEC = StreamCodec.of((buf, m) -> {
            buf.writeVarInt(m.entity + 1);
            buf.writeVarInt(m.hand);
            m.fuze.write(buf);
        }, buf -> new SetFuzeMsg(buf.readVarInt() - 1, buf.readVarInt(), Fuze.read(buf)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Dose rate where the player stands (Sv/h) and the dose they have taken (Sv), for the meters. */
    public record MeterMsg(double rate, double dose) implements CustomPacketPayload {
        public static final Type<MeterMsg> TYPE = new Type<>(GroundZero.id("meter"));
        public static final StreamCodec<RegistryFriendlyByteBuf, MeterMsg> CODEC = StreamCodec.of((buf, m) -> {
            buf.writeDouble(m.rate);
            buf.writeDouble(m.dose);
        }, buf -> new MeterMsg(buf.readDouble(), buf.readDouble()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public static void sendMeter(ServerPlayer p, double rate, double dose) {
        PacketDistributor.sendToPlayer(p, new MeterMsg(rate, dose));
    }

    public static void register(RegisterPayloadHandlersEvent e) {
        var r = e.registrar("1");
        r.playToClient(BlastMsg.TYPE, BlastMsg.CODEC, (m, ctx) -> com.harold.groundzero.client.ClientNet.blast(m));
        r.playToClient(PanelMsg.TYPE, PanelMsg.CODEC, (m, ctx) -> com.harold.groundzero.client.ClientNet.panel(m));
        r.playToClient(MeterMsg.TYPE, MeterMsg.CODEC, (m, ctx) -> com.harold.groundzero.client.ClientRadiation.meter(m.rate(), m.dose()));
        r.playToServer(SetFuzeMsg.TYPE, SetFuzeMsg.CODEC, Net::setFuze);
    }

    public static BlastMsg msg(Blast b) {
        return new BlastMsg(b.id, b.x, b.y, b.z, b.groundY, b.kt, b.t0, b.weapon);
    }

    public static void sendBlast(ServerLevel level, Blast b) {
        PacketDistributor.sendToPlayersInDimension(level, msg(b));
    }

    /** A player arriving sees the clouds of blasts that are still hanging in the sky. */
    public static void catchUp(Player p) {
        if (!(p instanceof ServerPlayer sp) || !(sp.level() instanceof ServerLevel sl)) return;
        long now = sl.getGameTime();
        for (Blast b : BlastManager.blasts(sl)) {
            if (now - b.t0 < 20L * 60 * 40) PacketDistributor.sendToPlayer(sp, msg(b));
        }
    }

    public static void openPanel(ServerPlayer p, BombEntity bomb) {
        PacketDistributor.sendToPlayer(p, new PanelMsg(bomb.getId(), 0, bomb.weapon().id(), bomb.fuze()));
    }

    public static void openPanel(ServerPlayer p, InteractionHand hand) {
        ItemStack stack = p.getItemInHand(hand);
        if (!(stack.getItem() instanceof BombItem bi)) return;
        PacketDistributor.sendToPlayer(p, new PanelMsg(-1, hand.ordinal(), bi.weapon().id(), BombItem.fuze(stack)));
    }

    private static void setFuze(SetFuzeMsg m, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer p)) return;
        if (m.entity >= 0) {
            Entity e = p.level().getEntity(m.entity);
            if (e instanceof BombEntity bomb && bomb.distanceToSqr(p) < 12 * 12 && !bomb.isFalling()) bomb.setFuze(m.fuze);
        } else {
            InteractionHand hand = InteractionHand.values()[Math.floorMod(m.hand, 2)];
            ItemStack stack = p.getItemInHand(hand);
            if (stack.getItem() instanceof BombItem bi) BombItem.setFuze(stack, m.fuze.sanitise(bi.weapon()));
        }
    }

    public static Weapon weapon(String id) {
        return Weapon.byId(id);
    }
}
