package com.harold.groundzero.client;

import java.util.HashMap;
import java.util.Map;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import com.harold.groundzero.entity.FlashShadowEntity;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

/**
 * Draws a flash shadow: the mob's own model, squashed flat onto the surface along the line the
 * light travelled, in a dark translucent tint (the mixin on LivingEntityRenderer does the tint).
 */
public class ShadowRenderer extends EntityRenderer<FlashShadowEntity, ShadowRenderer.State> {
    /** marks a render state as a flash shadow for the mixin */
    public static final ContextKey<Boolean> KEY = new ContextKey<>(com.harold.groundzero.GroundZero.id("flash_shadow"));

    public static class State extends EntityRenderState {
        String mob;
        Vector3fc ray, feet;
        Direction face;
        float yaw, scale;
    }

    private static final Map<String, LivingEntity> PUPPETS = new HashMap<>();
    private static Level puppetLevel;
    private static boolean warned;

    public ShadowRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(FlashShadowEntity e, State st, float partial) {
        super.extractRenderState(e, st, partial);
        st.mob = e.mob();
        st.ray = e.ray();
        st.feet = e.feet();
        st.face = e.face();
        st.yaw = e.bodyYaw();
        st.scale = e.scale();
    }

    private static LivingEntity puppet(String id) {
        Level level = Minecraft.getInstance().level;
        if (level == null) return null;
        if (level != puppetLevel) {
            PUPPETS.clear();
            puppetLevel = level;
        }
        return PUPPETS.computeIfAbsent(id, k -> {
            EntityType<?> type = k.equals("player") ? EntityTypes.MANNEQUIN
                    : BuiltInRegistries.ENTITY_TYPE.getOptional(Identifier.parse(k)).orElse(EntityTypes.ZOMBIE);
            try {
                Entity e = type.create(level, EntitySpawnReason.LOAD);
                // rendering asks for an entity id (for held items); puppets get private ones
                if (e != null) e.setId(-2_000_000 - PUPPETS.size());
                return e instanceof LivingEntity le ? le : null;
            } catch (Throwable t) {
                return null;
            }
        });
    }

    @Override
    @SuppressWarnings({"rawtypes", "unchecked"})
    public void submit(State st, PoseStack ps, SubmitNodeCollector out, CameraRenderState camera) {
        LivingEntity puppet = puppet(st.mob);
        if (puppet == null) {
            if (!warned) {
                warned = true;
                com.mojang.logging.LogUtils.getLogger().warn("Ground Zero: no puppet for flash shadow of {}", st.mob);
            }
            return;
        }
        var r = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(puppet);
        if (!(r instanceof LivingEntityRenderer lr)) return;
        puppet.setYRot(st.yaw);
        puppet.yBodyRot = st.yaw;
        puppet.yBodyRotO = st.yaw;
        puppet.yHeadRot = st.yaw;
        puppet.yHeadRotO = st.yaw;
        LivingEntityRenderState mob;
        try {
            mob = (LivingEntityRenderState) lr.createRenderState(puppet, 0F);
        } catch (Throwable t) {
            if (!warned) {
                warned = true;
                com.mojang.logging.LogUtils.getLogger().warn("Ground Zero: could not pose the flash shadow of {}", st.mob, t);
            }
            return;
        }
        mob.lightCoords = st.lightCoords;
        mob.nameTag = null;
        mob.setRenderData(KEY, Boolean.TRUE);
        // squash onto the surface: x' = x - d (x.n) / (d.n)
        Vector3f d = new Vector3f(st.ray), n = new Vector3f(st.face.getStepX(), st.face.getStepY(), st.face.getStepZ());
        float dn = d.dot(n);
        if (Math.abs(dn) < 0.05F) return;
        Matrix4f flat = new Matrix4f();
        flat.m00(1 - d.x * n.x / dn).m01(-d.y * n.x / dn).m02(-d.z * n.x / dn);
        flat.m10(-d.x * n.y / dn).m11(1 - d.y * n.y / dn).m12(-d.z * n.y / dn);
        flat.m20(-d.x * n.z / dn).m21(-d.y * n.z / dn).m22(1 - d.z * n.z / dn);
        ps.pushPose();
        ps.translate(n.x * 0.012F, n.y * 0.012F, n.z * 0.012F);
        ps.mulPose(flat);
        ps.translate(st.feet.x(), st.feet.y(), st.feet.z());
        try {
            lr.submit(mob, ps, out, camera);
        } catch (Throwable t) {
            // an odd mob that will not draw as a puppet: no shadow
            if (!warned) {
                warned = true;
                com.mojang.logging.LogUtils.getLogger().warn("Ground Zero: could not draw the flash shadow of {}", st.mob, t);
            }
        }
        ps.popPose();
    }
}
