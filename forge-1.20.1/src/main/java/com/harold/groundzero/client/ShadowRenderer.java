package com.harold.groundzero.client;

import java.util.HashMap;
import java.util.Map;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.harold.groundzero.entity.FlashShadowEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

/**
 * Draws a flash shadow: the mob's own model squashed flat onto the surface along the line the
 * light travelled, every vertex tinted near-black and translucent.
 */
public class ShadowRenderer extends EntityRenderer<FlashShadowEntity> {
    /** set while a shadow is being drawn, so the mixin swaps in a translucent render type */
    public static boolean drawing;

    private static final Map<String, LivingEntity> PUPPETS = new HashMap<>();
    private static Level puppetLevel;
    private static boolean warned;

    public ShadowRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0;
    }

    @Override
    public ResourceLocation getTextureLocation(FlashShadowEntity e) {
        return new ResourceLocation("minecraft", "textures/misc/white.png");
    }

    private static LivingEntity puppet(String id) {
        Level level = Minecraft.getInstance().level;
        if (level == null) return null;
        if (level != puppetLevel) {
            PUPPETS.clear();
            puppetLevel = level;
        }
        return PUPPETS.computeIfAbsent(id, k -> {
            // players leave a player-shaped shadow: a stand-in player with no name
            if (k.equals("player") && level instanceof net.minecraft.client.multiplayer.ClientLevel cl) {
                var p = new net.minecraft.client.player.RemotePlayer(cl, new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "shadow"));
                p.setId(-2_000_000 - PUPPETS.size());
                return p;
            }
            EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getOptional(new ResourceLocation(k)).orElse(EntityType.ZOMBIE);
            try {
                Entity e = type.create(level);
                if (e != null) e.setId(-2_000_000 - PUPPETS.size());
                return e instanceof LivingEntity le ? le : null;
            } catch (Throwable t) {
                return null;
            }
        });
    }

    @Override
    @SuppressWarnings({"rawtypes", "unchecked"})
    public void render(FlashShadowEntity e, float entityYaw, float partial, PoseStack ps, MultiBufferSource buffers, int light) {
        LivingEntity puppet = puppet(e.mob());
        if (puppet == null) return;
        var r = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(puppet);
        if (!(r instanceof LivingEntityRenderer lr)) return;
        float yaw = e.bodyYaw();
        puppet.setYRot(yaw);
        puppet.yRotO = yaw;
        puppet.yBodyRot = yaw;
        puppet.yBodyRotO = yaw;
        puppet.yHeadRot = yaw;
        puppet.yHeadRotO = yaw;
        Vector3f d = new Vector3f(e.ray()), n = new Vector3f(e.face().getStepX(), e.face().getStepY(), e.face().getStepZ());
        float dn = d.dot(n);
        if (Math.abs(dn) < 0.05F) return;
        // squash onto the surface: x' = x - d (x.n) / (d.n)
        Matrix4f flat = new Matrix4f();
        flat.m00(1 - d.x * n.x / dn).m01(-d.y * n.x / dn).m02(-d.z * n.x / dn);
        flat.m10(-d.x * n.y / dn).m11(1 - d.y * n.y / dn).m12(-d.z * n.y / dn);
        flat.m20(-d.x * n.z / dn).m21(-d.y * n.z / dn).m22(1 - d.z * n.z / dn);
        ps.pushPose();
        ps.translate(n.x * 0.012F, n.y * 0.012F, n.z * 0.012F);
        ps.last().pose().mul(flat);
        Vector3f f = e.feet();
        ps.translate(f.x, f.y, f.z);
        MultiBufferSource dark = type -> new Tint(buffers.getBuffer(type));
        drawing = true;
        try {
            lr.render(puppet, yaw, 0F, ps, dark, light);
        } catch (Throwable t) {
            if (!warned) {
                warned = true;
                com.mojang.logging.LogUtils.getLogger().warn("Ground Zero: could not draw the flash shadow of {}", e.mob(), t);
            }
        } finally {
            drawing = false;
        }
        ps.popPose();
    }

    /** Passes vertices through, but dark and see-through. */
    private record Tint(VertexConsumer d) implements VertexConsumer {
        @Override
        public VertexConsumer vertex(double x, double y, double z) {
            d.vertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer color(int r, int g, int b, int a) {
            d.color(22, 19, 17, 200);
            return this;
        }

        @Override
        public VertexConsumer uv(float u, float v) {
            d.uv(u, v);
            return this;
        }

        @Override
        public VertexConsumer overlayCoords(int u, int v) {
            d.overlayCoords(u, v);
            return this;
        }

        @Override
        public VertexConsumer uv2(int u, int v) {
            d.uv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            d.normal(x, y, z);
            return this;
        }

        @Override
        public void endVertex() {
            d.endVertex();
        }

        @Override
        public void defaultColor(int r, int g, int b, int a) {
            d.defaultColor(r, g, b, a);
        }

        @Override
        public void unsetDefaultColor() {
            d.unsetDefaultColor();
        }

        @Override
        public void vertex(float x, float y, float z, float r, float g, float b, float a, float u, float v, int overlay, int light, float nx, float ny, float nz) {
            d.vertex(x, y, z, 22 / 255F, 19 / 255F, 17 / 255F, 200 / 255F, u, v, overlay, light, nx, ny, nz);
        }
    }

    static Matrix3f unused;
}
