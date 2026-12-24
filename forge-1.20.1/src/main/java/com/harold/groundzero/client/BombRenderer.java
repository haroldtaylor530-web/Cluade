package com.harold.groundzero.client;

import java.util.ArrayList;
import java.util.List;

import com.harold.groundzero.GroundZero;
import com.harold.groundzero.entity.BombEntity;
import com.harold.groundzero.weapon.Weapon;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Draws a weapon at its real size, nose along its heading, with its parachute when open. */
public class BombRenderer extends EntityRenderer<BombEntity> {
    public BombRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.4F;
    }

    @Override
    public ResourceLocation getTextureLocation(BombEntity e) {
        return WeaponModels.get(e.weapon().id()).texture();
    }

    @Override
    public void render(BombEntity e, float entityYaw, float partial, PoseStack ps, MultiBufferSource buffers, int light) {
        Weapon w = e.weapon();
        WeaponModels.Model m = WeaponModels.get(w.id());
        float diameter = (float) w.diameter();
        ps.pushPose();
        if (m.upright()) {
            float r = m.length() / 2;
            ps.translate(-r, r + 0.02F, 0);
        } else {
            ps.translate(0, diameter / 2 + 0.01F, 0);
            ps.mulPose(Axis.YP.rotationDegrees(90F - e.getViewYRot(partial)));
            ps.mulPose(Axis.ZP.rotationDegrees(e.getViewXRot(partial)));
            ps.translate(-m.length() / 2, 0, 0);
        }
        m.emit(buffers.getBuffer(RenderType.entityCutoutNoCull(m.texture())), ps.last(), light);
        ps.popPose();
        if (e.chuteOpen()) chute(e, m, diameter, partial, ps, buffers, light);
        super.render(e, entityYaw, partial, ps, buffers, light);
    }

    // ---- the parachute -------------------------------------------------------------------------------
    private static final ResourceLocation CANOPY = GroundZero.id("weapon/canopy");
    private static WeaponModels.Model canopy;

    private static void chute(BombEntity e, WeaponModels.Model m, float diameter, float partial, PoseStack ps, MultiBufferSource buffers, int light) {
        if (canopy == null) canopy = buildCanopy();
        float r = Math.max(2.5F, m.length() * 1.1F);
        float tail = m.length() / 2 + diameter / 2;
        float lines = r * 2.2F;
        ps.pushPose();
        ps.translate(0, tail + lines, 0);
        ps.mulPose(Axis.ZP.rotationDegrees(Mth.sin((e.tickCount + partial) * 0.07F) * 4F));
        ps.scale(r, r, r);
        canopy.emit(buffers.getBuffer(RenderType.entityCutoutNoCull(CANOPY)), ps.last(), light);
        ps.popPose();
        VertexConsumer vc = buffers.getBuffer(RenderType.leash());
        PoseStack.Pose pose = ps.last();
        for (int i = 0; i < 12; i++) {
            double a = Math.PI * 2 * i / 12;
            float rx = (float) Math.cos(a) * r * 0.95F, rz = (float) Math.sin(a) * r * 0.95F;
            float y0 = diameter / 2 + m.length() / 2 + 0.2F, y1 = tail + lines - r * 0.1F;
            float w = 0.025F;
            vc.vertex(pose.pose(), -w, y0, 0).color(0.85F, 0.85F, 0.8F, 1F).uv2(light).endVertex();
            vc.vertex(pose.pose(), rx - w, y1, rz).color(0.85F, 0.85F, 0.8F, 1F).uv2(light).endVertex();
            vc.vertex(pose.pose(), w, y0, 0).color(0.85F, 0.85F, 0.8F, 1F).uv2(light).endVertex();
            vc.vertex(pose.pose(), rx + w, y1, rz).color(0.85F, 0.85F, 0.8F, 1F).uv2(light).endVertex();
        }
    }

    /** A dome, unit radius, open underneath, in orange and white panels. */
    private static WeaponModels.Model buildCanopy() {
        List<WeaponModels.Quad> q = new ArrayList<>();
        int lat = 8, lon = 24;
        for (int i = 0; i < lat; i++) {
            double t0 = Math.PI / 2 * i / lat, t1 = Math.PI / 2 * (i + 1) / lat;
            for (int j = 0; j < lon; j++) {
                double p0 = Math.PI * 2 * j / lon, p1 = Math.PI * 2 * (j + 1) / lon;
                float[] a = dome(t0, p0), b = dome(t1, p0), c = dome(t1, p1), d = dome(t0, p1);
                float u0 = (float) j / lon, u1 = (float) (j + 1) / lon, v0 = (float) i / lat, v1 = (float) (i + 1) / lat;
                double tm = (t0 + t1) / 2, pm = (p0 + p1) / 2;
                q.add(new WeaponModels.Quad(new float[] {a[0], a[1], a[2], u0, v0, b[0], b[1], b[2], u0, v1, c[0], c[1], c[2], u1, v1,
                        d[0], d[1], d[2], u1, v0}, (float) (Math.sin(tm) * Math.cos(pm)), (float) Math.cos(tm), (float) (Math.sin(tm) * Math.sin(pm))));
            }
        }
        NativeImage img = new NativeImage(32, 32, false);
        for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) ImageTexture.argb(img, x, y, (x / 4) % 2 == 0 ? 0xFFD8642A : 0xFFE9E6DC);
        ImageTexture.register(CANOPY, img);
        return new WeaponModels.Model(q, CANOPY, 2, false);
    }

    private static float[] dome(double theta, double phi) {
        return new float[] {(float) (Math.sin(theta) * Math.cos(phi)), (float) (Math.cos(theta) * 0.6), (float) (Math.sin(theta) * Math.sin(phi))};
    }

    @Override
    public boolean shouldRender(BombEntity e, net.minecraft.client.renderer.culling.Frustum f, double x, double y, double z) {
        return true;
    }
}
