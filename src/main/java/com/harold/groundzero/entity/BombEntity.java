package com.harold.groundzero.entity;

import com.harold.groundzero.ModContent;
import com.harold.groundzero.blast.BlastManager;
import com.harold.groundzero.net.Net;
import com.harold.groundzero.weapon.Fuze;
import com.harold.groundzero.weapon.Weapon;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * A nuclear weapon out in the world: lying where it was set down, or falling after being dropped.
 * It falls under real gravity (9.8 m/s², not Minecraft's usual 32) with air drag, nose first, and
 * its parachute opens if it has one. The fuze decides when it goes off.
 */
public class BombEntity extends Entity {
    private static final EntityDataAccessor<String> WEAPON = SynchedEntityData.defineId(BombEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<CompoundTag> FUZE = SynchedEntityData.defineId(BombEntity.class, ModContent.COMPOUND_TAG.get());
    private static final EntityDataAccessor<Boolean> CHUTE = SynchedEntityData.defineId(BombEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> COUNTDOWN = SynchedEntityData.defineId(BombEntity.class, EntityDataSerializers.INT);

    /** real gravity: 9.8 m/s² is 0.0245 blocks per tick per tick */
    private static final double G = 9.8 / 400.0;
    /** ticks after release before the fuze can fire (the real ones waited longer; worlds are not tall enough) */
    private static final int ARMING_DELAY = 40;

    private boolean falling;
    private int fallTicks;
    private boolean wasPowered;

    public BombEntity(EntityType<? extends BombEntity> type, Level level) {
        super(type, level);
    }

    public static BombEntity create(Level level, Weapon w, Fuze f) {
        BombEntity b = new BombEntity(ModContent.BOMB.get(), level);
        b.entityData.set(WEAPON, w.id());
        b.entityData.set(FUZE, f.save());
        b.refreshDimensions();
        return b;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(WEAPON, Weapon.LITTLE_BOY.id());
        b.define(FUZE, new CompoundTag());
        b.define(CHUTE, false);
        b.define(COUNTDOWN, -1);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (WEAPON.equals(key)) refreshDimensions();
    }

    public Weapon weapon() {
        return Weapon.byId(entityData.get(WEAPON));
    }

    public Fuze fuze() {
        return Fuze.load(entityData.get(FUZE), weapon());
    }

    public void setFuze(Fuze f) {
        entityData.set(FUZE, f.sanitise(weapon()).save());
        if (f.mode() != Fuze.Mode.TIMER || !f.live()) entityData.set(COUNTDOWN, -1);
        else if (!falling) entityData.set(COUNTDOWN, f.timer());
    }

    public boolean chuteOpen() {
        return entityData.get(CHUTE);
    }

    /** Ticks left on a running timer, or -1. */
    public int countdown() {
        return entityData.get(COUNTDOWN);
    }

    public boolean isFalling() {
        return falling;
    }

    /** Lets it go from a plane (or an elytra), with the carrier's speed. */
    public void release(Vec3 velocity) {
        falling = true;
        fallTicks = 0;
        setDeltaMovement(velocity);
        Fuze f = fuze();
        if (f.live() && (f.mode() == Fuze.Mode.TIMER)) entityData.set(COUNTDOWN, f.timer());
    }

    // ---- size: as long and as thick as the real thing --------------------------------------------
    @Override
    protected AABB makeBoundingBox(Vec3 at) {
        Weapon w = weapon();
        double d = Math.max(0.3, w.diameter());
        double half = Math.max(d, Math.min(w.length(), 4)) / 2;
        if (w.kind() == Weapon.Kind.DEVICE) half = d / 2;
        return new AABB(at.x - half, at.y, at.z - half, at.x + half, at.y + d, at.z + half);
    }

    @Override
    public boolean isPickable() {
        return !isRemoved();
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean canBeCollidedWith(Entity other) {
        return !falling;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        // nuclear weapons do not go off when struck or burnt; a sneaking player can pick it back up
        if (source.getEntity() instanceof Player p && p.isShiftKeyDown() && source.getDirectEntity() == p && !falling) {
            pickUp(p);
            return true;
        }
        return false;
    }

    private void pickUp(Player p) {
        ItemStack stack = new ItemStack(ModContent.weaponItem(weapon()));
        com.harold.groundzero.item.BombItem.setFuze(stack, fuze());
        if (!p.getInventory().add(stack)) spawnAtLocation((ServerLevel) level(), stack);
        discard();
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand, Vec3 location) {
        if (falling) return InteractionResult.PASS;
        if (player instanceof ServerPlayer sp) Net.openPanel(sp, this);
        return InteractionResult.SUCCESS;
    }

    // ---- flight and fuzing ------------------------------------------------------------------------
    @Override
    public void tick() {
        super.tick();
        if (falling) fly();
        if (level().isClientSide()) return;
        Fuze f = fuze();
        int c = countdown();
        if (c > 0) {
            entityData.set(COUNTDOWN, c - 1);
            if (c - 1 == 0) {
                detonate();
                return;
            }
        }
        if (!falling && f.live() && (f.mode() == Fuze.Mode.REMOTE || f.mode() == Fuze.Mode.CONTACT)) {
            boolean powered = level().hasNeighborSignal(blockPosition()) || level().hasNeighborSignal(blockPosition().below());
            if (powered && !wasPowered) {
                detonate();
                return;
            }
            wasPowered = powered;
        }
    }

    private void fly() {
        fallTicks++;
        Weapon w = weapon();
        Fuze f = fuze();
        Vec3 v = getDeltaMovement();
        boolean chute = w.parachute() && fallTicks > 30 && f.mode() == Fuze.Mode.LAYDOWN;
        if (chute != chuteOpen() && !level().isClientSide()) entityData.set(CHUTE, chute);
        // drag: a bomb falls at up to ~300 m/s, under a parachute ~20 m/s
        double terminal = chuteOpen() ? 1.0 : 14.0;
        double k = G / (terminal * terminal);
        double speed = v.length();
        v = v.add(0, -G, 0).subtract(v.scale(k * speed));
        setDeltaMovement(v);
        Vec3 from = position(), to = from.add(v);
        BlockHitResult hit = level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, this));
        if (hit.getType() == HitResult.Type.BLOCK) {
            setPos(hit.getLocation());
            if (!level().isClientSide()) impact(v);
            return;
        }
        setPos(to);
        // nose along the flight path
        double h = Math.sqrt(v.x * v.x + v.z * v.z);
        if (speed > 0.05 && !chuteOpen()) {
            setXRot((float) (Mth.atan2(-v.y, h) * Mth.RAD_TO_DEG));
            if (h > 0.02) setYRot((float) (Mth.atan2(-v.x, v.z) * Mth.RAD_TO_DEG));
        } else if (chuteOpen()) {
            setXRot(Mth.approachDegrees(getXRot(), 90F, 3F));
        }
        if (level().isClientSide() || fallTicks < ARMING_DELAY || !f.live()) return;
        if (f.mode() == Fuze.Mode.AIRBURST && v.y < 0 && heightAboveGround() <= f.height()) detonate();
    }

    private double heightAboveGround() {
        BlockPos p = blockPosition();
        if (!level().hasChunkAt(p)) return Double.MAX_VALUE;
        int ground = level().getHeight(Heightmap.Types.MOTION_BLOCKING, p.getX(), p.getZ());
        return getY() - ground;
    }

    private void impact(Vec3 v) {
        Fuze f = fuze();
        falling = false;
        setDeltaMovement(Vec3.ZERO);
        entityData.set(CHUTE, false);
        setXRot(0);
        if (f.live() && fallTicks >= ARMING_DELAY) {
            switch (f.mode()) {
                case CONTACT, AIRBURST -> {
                    detonate();
                    return;
                }
                case LAYDOWN -> entityData.set(COUNTDOWN, Math.max(20, f.timer()));
                default -> {
                }
            }
        }
    }

    public void detonate() {
        if (!(level() instanceof ServerLevel sl) || isRemoved()) return;
        Fuze f = fuze();
        Weapon w = weapon();
        Vec3 at = position().add(0, w.diameter() / 2, 0);
        discard();
        BlastManager.detonate(sl, at, f.yield(), w);
    }

    // ---- saving -------------------------------------------------------------------------------------
    @Override
    protected void readAdditionalSaveData(net.minecraft.world.level.storage.ValueInput in) {
        CompoundTag t = in.read("Bomb", CompoundTag.CODEC).orElseGet(CompoundTag::new);
        entityData.set(WEAPON, t.getStringOr("Weapon", Weapon.LITTLE_BOY.id()));
        entityData.set(FUZE, t.getCompoundOrEmpty("Fuze"));
        entityData.set(COUNTDOWN, t.getIntOr("Countdown", -1));
        falling = t.getBooleanOr("Falling", false);
        fallTicks = t.getIntOr("FallTicks", 0);
        refreshDimensions();
    }

    @Override
    protected void addAdditionalSaveData(net.minecraft.world.level.storage.ValueOutput out) {
        CompoundTag t = new CompoundTag();
        t.putString("Weapon", entityData.get(WEAPON));
        t.put("Fuze", entityData.get(FUZE).copy());
        t.putInt("Countdown", countdown());
        t.putBoolean("Falling", falling);
        t.putInt("FallTicks", fallTicks);
        out.store("Bomb", CompoundTag.CODEC, t);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distSqr) {
        double d = 256.0 * getViewScale();
        return distSqr < d * d;
    }
}
