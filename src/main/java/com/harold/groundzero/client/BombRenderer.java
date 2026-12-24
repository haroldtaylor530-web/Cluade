package com.harold.groundzero.client;

import java.util.ArrayList;
import java.util.List;

import com.harold.groundzero.GroundZero;
import com.harold.groundzero.entity.BombEntity;
import com.harold.groundzero.weapon.Weapon;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/** Draws a weapon at its real size, nose along its heading, with its parachute when open. */
public class BombRenderer extends EntityRenderer<BombEntity, BombRenderer.State> {
    public static class State extends EntityRenderState {
        String weapon;
        float yaw, pitch;
        boolean chute;
        float diameter;
        int countdown;
        float time;
    }

    public BombRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.4F;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(BombEntity e, State st, float partial) {
        super.extractRenderState(e, st, partial);
        Weapon w = e.weapon();
        st.weapon = w.id();
        st.yaw = e.getYRot(partial);
        st.pitch = e.getXRot(partial);
        st.chute = e.chuteOpen();
        st.diameter = (float) w.diameter();
        st.countdown = e.countdown();
        st.time = e.tickCount + partial;
    }

    @Override
    public void submit(State st, PoseStack ps, SubmitNodeCollector out, CameraRenderState camera) {
        WeaponModels.Model m = WeaponModels.get(st.weapon);
        int light = st.lightCoords;
        ps.pushPose();
        if (m.upright()) {
            float r = m.length() / 2;
            ps.translate(-r, 0, 0);
            ps.translate(0, r + 0.02F, 0);
        } else {
            ps.translate(0, st.diameter / 2 + 0.01F, 0);
            ps.rotate(Axis.YP, (90F - st.yaw) * Mth.DEG_TO_RAD);
            ps.rotate(Axis.ZP, st.pitch * Mth.DEG_TO_RAD);
            ps.translate(-m.length() / 2, 0, 0);
        }
        out.submitCustomGeometry(ps, RenderTypes.entityCutout(m.texture()), (pose, vc) -> m.emit(vc, pose, light));
        ps.popPose();
        if (st.chute) chute(st, m, ps, out, light);
        super.submit(st, ps, out, camera);
    }

    // ---- the parachute -------------------------------------------------------------------------------
    private static final Identifier CANOPY = GroundZero.id("weapon/canopy");
    private static WeaponModels.Model canopy;

    private static void chute(State st, WeaponModels.Model m, PoseStack ps, SubmitNodeCollector out, int light) {
        if (canopy == null) canopy = buildCanopy();
        float r = Math.max(2.5F, m.length() * 1.1F);
        float tail = m.length() / 2 + st.diameter / 2;
        float lines = r * 2.2F;
        ps.pushPose();
        ps.translate(0, tail + lines, 0);
        float sway = Mth.sin(st.time * 0.07F) * 4F;
        ps.rotate(Axis.ZP, sway * Mth.DEG_TO_RAD);
        ps.scale(r, r, r);
        out.submitCustomGeometry(ps, RenderTypes.entityCutout(CANOPY), (pose, vc) -> canopy.emit(vc, pose, light));
        ps.popPose();
        // the rigging lines from the rim of the canopy down to the tail
        ps.pushPose();
        out.submitCustomGeometry(ps, RenderTypes.leash(), (pose, vc) -> {
            for (int i = 0; i < 12; i++) {
                double a = Math.PI * 2 * i / 12;
                float rx = (float) Math.cos(a) * r * 0.95F, rz = (float) Math.sin(a) * r * 0.95F;
                float y0 = st.diameter / 2 + m.length() / 2 + 0.2F, y1 = tail + lines - r * 0.1F;
                line(vc, pose, 0, y0, 0, rx, y1, rz, light);
            }
        });
        ps.popPose();
    }

    private static void line(com.mojang.blaze3d.vertex.VertexConsumer vc, PoseStack.Pose pose, float x0, float y0, float z0, float x1, float y1, float z1, int light) {
        float w = 0.025F;
        vc.addVertex(pose, x0 - w, y0, z0).setColor(0.85F, 0.85F, 0.8F, 1F).setLight(light);
        vc.addVertex(pose, x1 - w, y1, z1).setColor(0.85F, 0.85F, 0.8F, 1F).setLight(light);
        vc.addVertex(pose, x0 + w, y0, z0).setColor(0.85F, 0.85F, 0.8F, 1F).setLight(light);
        vc.addVertex(pose, x1 + w, y1, z1).setColor(0.85F, 0.85F, 0.8F, 1F).setLight(light);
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
        for (int y = 0; y < 32; y++) {
            for (int x = 0; x < 32; x++) {
                boolean orange = (x / 4) % 2 == 0;
                img.setPixel(x, y, orange ? 0xFFD8642A : 0xFFE9E6DC);
            }
        }
        ImageTexture.register(CANOPY, img);
        return new WeaponModels.Model(q, CANOPY, 2, false);
    }

    private static float[] dome(double theta, double phi) {
        // theta from the crown (0) to the rim (pi/2); the canopy is a little flattened
        return new float[] {(float) (Math.sin(theta) * Math.cos(phi)), (float) (Math.cos(theta) * 0.6), (float) (Math.sin(theta) * Math.sin(phi))};
    }

    static int overlay() {
        return OverlayTexture.NO_OVERLAY;
    }
}
