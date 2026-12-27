package com.harold.groundzero.entity;

import org.joml.Vector3f;
import org.joml.Vector3fc;

import com.harold.groundzero.ModContent;

import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The shape something left on a wall or the ground by standing between it and the flash: the
 * surface around it was scorched, the patch it shielded was not. It sits on that surface and is
 * drawn as the mob's own silhouette, projected along the line of the flash.
 */
public class FlashShadowEntity extends Entity {
    private static final EntityDataAccessor<String> MOB = SynchedEntityData.defineId(FlashShadowEntity.class, EntityDataSerializers.STRING);
    /** the direction the light travelled (from the fireball, past the mob, onto the surface) */
    private static final EntityDataAccessor<Vector3fc> RAY = SynchedEntityData.defineId(FlashShadowEntity.class, EntityDataSerializers.VECTOR3);
    /** where the mob's feet were, relative to this */
    private static final EntityDataAccessor<Vector3fc> FEET = SynchedEntityData.defineId(FlashShadowEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Direction> FACE = SynchedEntityData.defineId(FlashShadowEntity.class, EntityDataSerializers.DIRECTION);
    private static final EntityDataAccessor<Float> BODY_YAW = SynchedEntityData.defineId(FlashShadowEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> SCALE = SynchedEntityData.defineId(FlashShadowEntity.class, EntityDataSerializers.FLOAT);

    public FlashShadowEntity(EntityType<? extends FlashShadowEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
    }


    /**
     * The first solid face behind the mob along the light. Fences, panes, bars, flowers and the like
     * stand in the light but have no face to hold a shadow, so the light is followed on through them.
     */
    private static BlockHitResult surface(ServerLevel level, Vec3 from, Vec3 ray, LivingEntity mob) {
        Vec3 start = from, end = from.add(ray.scale(12));
        for (int i = 0; i < 6; i++) {
            BlockHitResult hit = level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mob));
            if (hit.getType() != HitResult.Type.BLOCK) return null;
            net.minecraft.core.BlockPos pos = hit.getBlockPos();
            if (level.getBlockState(pos).isFaceSturdy(level, pos, hit.getDirection())) return hit;
            start = hit.getLocation().add(ray.scale(0.75));
            if (start.distanceTo(from) >= 12) return null;
        }
        return null;
    }
    /** Leaves {@code mob}'s shadow on whatever is behind it, seen from {@code burst}; null if nothing is close behind. */
    public static FlashShadowEntity cast(ServerLevel level, LivingEntity mob, Vec3 burst) {
        Vec3 center = mob.position().add(0, mob.getBbHeight() * 0.5, 0);
        Vec3 ray = center.subtract(burst).normalize();
        BlockHitResult hit = surface(level, center, ray, mob);
        if (hit == null) return null;
        Direction face = hit.getDirection();
        // the light must actually fall on that face
        if (ray.dot(Vec3.atLowerCornerOf(face.getUnitVec3i())) > -0.05) return null;
        FlashShadowEntity s = new FlashShadowEntity(ModContent.FLASH_SHADOW.get(), level);
        Vec3 at = hit.getLocation();
        s.snapTo(at.x, at.y, at.z, 0, 0);
        String id = mob instanceof Player ? "player" : BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString();
        s.entityData.set(MOB, id);
        s.entityData.set(RAY, new Vector3f((float) ray.x, (float) ray.y, (float) ray.z));
        Vec3 feet = mob.position().subtract(at);
        s.entityData.set(FEET, new Vector3f((float) feet.x, (float) feet.y, (float) feet.z));
        s.entityData.set(FACE, face);
        s.entityData.set(BODY_YAW, mob.yBodyRot);
        s.entityData.set(SCALE, mob.getScale());
        return s;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(MOB, "minecraft:zombie");
        b.define(RAY, new Vector3f(0, -1, 0));
        b.define(FEET, new Vector3f());
        b.define(FACE, Direction.UP);
        b.define(BODY_YAW, 0F);
        b.define(SCALE, 1F);
    }

    public String mob() {
        return entityData.get(MOB);
    }

    public Vector3fc ray() {
        return entityData.get(RAY);
    }

    public Vector3fc feet() {
        return entityData.get(FEET);
    }

    public Direction face() {
        return entityData.get(FACE);
    }

    public float bodyYaw() {
        return entityData.get(BODY_YAW);
    }

    public float scale() {
        return entityData.get(SCALE);
    }

    @Override
    public void tick() {
        // it is a mark on a surface: if the surface goes, so does the mark
        if (!level().isClientSide() && tickCount % 100 == 7) {
            Direction f = face();
            if (level().getBlockState(blockPosition().relative(f.getOpposite())).isAir()
                    && level().getBlockState(net.minecraft.core.BlockPos.containing(position().subtract(Vec3.atLowerCornerOf(f.getUnitVec3i()).scale(0.01)))).isAir()) {
                discard();
            }
        }
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distSqr) {
        return distSqr < 128 * 128;
    }

    @Override
    protected void readAdditionalSaveData(net.minecraft.world.level.storage.ValueInput in) {
        CompoundTag t = in.read("Shadow", CompoundTag.CODEC).orElseGet(CompoundTag::new);
        entityData.set(MOB, t.getStringOr("Mob", "minecraft:zombie"));
        entityData.set(RAY, new Vector3f(t.getFloatOr("RX", 0), t.getFloatOr("RY", -1), t.getFloatOr("RZ", 0)));
        entityData.set(FEET, new Vector3f(t.getFloatOr("FX", 0), t.getFloatOr("FY", 0), t.getFloatOr("FZ", 0)));
        entityData.set(FACE, Direction.from3DDataValue(t.getIntOr("Face", 1)));
        entityData.set(BODY_YAW, t.getFloatOr("Yaw", 0));
        entityData.set(SCALE, t.getFloatOr("Scale", 1));
    }

    @Override
    protected void addAdditionalSaveData(net.minecraft.world.level.storage.ValueOutput out) {
        CompoundTag t = new CompoundTag();
        t.putString("Mob", mob());
        Vector3fc r = ray(), f = feet();
        t.putFloat("RX", r.x());
        t.putFloat("RY", r.y());
        t.putFloat("RZ", r.z());
        t.putFloat("FX", f.x());
        t.putFloat("FY", f.y());
        t.putFloat("FZ", f.z());
        t.putInt("Face", face().get3DDataValue());
        t.putFloat("Yaw", bodyYaw());
        t.putFloat("Scale", scale());
        out.store("Shadow", CompoundTag.CODEC, t);
    }
}
