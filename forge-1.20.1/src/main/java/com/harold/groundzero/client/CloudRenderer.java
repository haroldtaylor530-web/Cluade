package com.harold.groundzero.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.joml.Vector3f;
import org.joml.Vector3fc;

import com.harold.groundzero.GroundZero;
import com.harold.groundzero.blast.Physics;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;

/**
 * The fireball and the mushroom cloud, at their real size: a 15 kt cloud tops out around 7 km,
 * 50 Mt around 50 km. They are built from a thousand-odd soft puffs that rise, roll and spread
 * over the minutes after the burst. Puffs beyond render distance are pulled in towards the
 * camera and shrunk in the same proportion, so the cloud looks the same size and in the same
 * place in the sky while staying inside what the game can draw.
 */
public final class CloudRenderer {
    private CloudRenderer() {
    }

    private static final ResourceLocation PUFF = GroundZero.id("effect/puff");
    private static final ResourceLocation GLOW = GroundZero.id("effect/glow");
    private static boolean textures;
    private static final int FULL_BRIGHT = 0xF000F0;

    /** Seconds until the cloud has blown away. */
    public static double lifetime(ClientBlasts.B b) {
        return Physics.cloudRiseTime(b.m.kt()) * 6;
    }

    private static final java.util.Map<Long, com.harold.groundzero.blast.CloudPhysics> PHYSICS = new java.util.HashMap<>();

    private static com.harold.groundzero.blast.CloudPhysics physics(ClientBlasts.B b) {
        return PHYSICS.computeIfAbsent(b.m.id() * 31 + b.m.t0(), k -> new com.harold.groundzero.blast.CloudPhysics(b.m.kt(), b.height, lifetime(b) + 20));
    }

    private record Puff(float x, float y, float z, float size, float r, float g, float b, float a, float spin, boolean glow) {
    }

    // seeds for each puff of a blast: what part of the cloud it belongs to, where on it, how big
    private enum Part {
        CAP, DOME, STEM, SKIRT, CORE
    }

    private record Seed(Part part, float u, float v, float w, float s, float spin) {
    }

    private static final java.util.Map<Long, List<Seed>> SEEDS = new java.util.HashMap<>();

    private static List<Seed> seeds(ClientBlasts.B b) {
        return SEEDS.computeIfAbsent(b.m.id() * 31 + b.m.t0(), k -> {
            Random r = new Random(k);
            List<Seed> l = new ArrayList<>();
            add(l, r, Part.CAP, 520);
            add(l, r, Part.DOME, 170);
            add(l, r, Part.STEM, 240);
            add(l, r, Part.SKIRT, 160);
            add(l, r, Part.CORE, 140);
            return l;
        });
    }

    private static void add(List<Seed> l, Random r, Part p, int n) {
        for (int i = 0; i < n; i++) l.add(new Seed(p, r.nextFloat(), r.nextFloat(), r.nextFloat(), 0.7F + r.nextFloat() * 0.6F, r.nextFloat() * 6.283F));
    }

    public static void submit(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        if (ClientBlasts.ACTIVE.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (!textures) makeTextures();
        Camera cam = e.getCamera();
        Vec3 cp = cam.getPosition();
        float partial = e.getPartialTick();
        List<Puff> puffs = new ArrayList<>();
        for (ClientBlasts.B b : ClientBlasts.ACTIVE) build(b, b.age(partial), puffs);
        if (puffs.isEmpty()) return;
        double maxD = Math.max(48, mc.options.getEffectiveRenderDistance() * 16 * 0.55);
        // pull distant puffs in, keeping their direction and apparent size
        List<float[]> smoke = new ArrayList<>(), glow = new ArrayList<>();
        for (Puff p : puffs) {
            double rx = p.x - cp.x, ry = p.y - cp.y, rz = p.z - cp.z;
            double d = Math.sqrt(rx * rx + ry * ry + rz * rz);
            double k = 1;
            if (d > maxD) k = maxD * (1 + 0.08 * Math.log(d / maxD)) / d;
            // a puff fades out as the camera gets close to it or inside it, so a big billboard never
            // shows the hard edge where it cuts through the ground (soft particles)
            float near = (float) Math.max(0, Math.min(1, (d - p.size * 0.35) / (p.size * 1.4)));
            if (near <= 0.01F) continue;
            float[] f = {(float) (rx * k), (float) (ry * k), (float) (rz * k), (float) (p.size * k), p.r, p.g, p.b, p.a * near, p.spin, (float) d};
            (p.glow ? glow : smoke).add(f);
        }
        // far to near, so the soft edges blend properly
        smoke.sort((a, c) -> Float.compare(c[9], a[9]));
        Vector3fc left = cam.getLeftVector(), up = cam.getUpVector(), fwd = cam.getLookVector();
        PoseStack ps = e.getPoseStack();
        MultiBufferSource.BufferSource out = mc.renderBuffers().bufferSource();
        PoseStack.Pose pose = ps.last();
        RenderType smokeType = RenderType.entityTranslucent(PUFF);
        VertexConsumer vc = out.getBuffer(smokeType);
        for (float[] f : smoke) quad(vc, pose, f, left, up, fwd);
        out.endBatch(smokeType);
        if (!glow.isEmpty()) {
            RenderType glowType = RenderType.eyes(GLOW);
            VertexConsumer gc = out.getBuffer(glowType);
            for (float[] f : glow) quad(gc, pose, f, left, up, fwd);
            out.endBatch(glowType);
        }
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose pose, float[] f, Vector3fc left, Vector3fc up, Vector3fc fwd) {
        float s = f[3], c = Mth.cos(f[8]) * s, sn = Mth.sin(f[8]) * s;
        // the quad's two in-plane axes, spun so the puffs do not all line up
        float ax = left.x() * c + up.x() * sn, ay = left.y() * c + up.y() * sn, az = left.z() * c + up.z() * sn;
        float bx = up.x() * c - left.x() * sn, by = up.y() * c - left.y() * sn, bz = up.z() * c - left.z() * sn;
        int r = (int) (f[4] * 255), g = (int) (f[5] * 255), b = (int) (f[6] * 255), a = (int) (net.minecraft.util.Mth.clamp(f[7], 0, 1) * 255);
        float nx = -fwd.x(), ny = -fwd.y(), nz = -fwd.z();
        vc.vertex(pose.pose(), f[0] - ax - bx, f[1] - ay - by, f[2] - az - bz).color(r, g, b, a).uv(0, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(pose.normal(), nx, ny, nz).endVertex();
        vc.vertex(pose.pose(), f[0] - ax + bx, f[1] - ay + by, f[2] - az + bz).color(r, g, b, a).uv(0, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(pose.normal(), nx, ny, nz).endVertex();
        vc.vertex(pose.pose(), f[0] + ax + bx, f[1] + ay + by, f[2] + az + bz).color(r, g, b, a).uv(1, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(pose.normal(), nx, ny, nz).endVertex();
        vc.vertex(pose.pose(), f[0] + ax - bx, f[1] + ay - by, f[2] + az - bz).color(r, g, b, a).uv(1, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(pose.normal(), nx, ny, nz).endVertex();
    }

    // ---- the cloud at time t -------------------------------------------------------------------------
    private static void build(ClientBlasts.B b, double t, List<Puff> out) {
        if (t < 0 || t > lifetime(b)) return;
        double kt = b.m.kt();
        double rf = b.r.fireball(), tg = Physics.fireballGrowth(kt), top = b.r.cloudTop(), capR = b.r.cap(), rise = Physics.cloudRiseTime(kt);
        double gx = b.m.x(), gy = b.m.groundY(), gz = b.m.z();
        // the cloud's motion comes from the buoyant-thermal simulation (blast/CloudPhysics)
        com.harold.groundzero.blast.CloudPhysics phys = physics(b);
        double h0 = phys.startHeight;
        double glow = t < tg ? 1 : Math.exp(-(t - tg) / (6 * tg + 4));
        double hc = t < tg ? b.height : phys.height(t);
        double bubble = Math.max(rf * 0.6, phys.radius(t));
        double spread = phys.spread(t);
        // a rising thermal is a vortex ring: its cross-section is the bubble, its ring wider
        double tube = bubble * 0.62;
        double rm = bubble * 0.8 * spread;
        if (spread > 1) tube *= 1 + (spread - 1) * 0.25;
        // the ring rolls about once for every turn of its circumference it rises
        double rollPhase = (hc - h0) / Math.max(tube, 1);
        double fade = t < rise * 2.5 ? 1 : Math.max(0, 1 - (t - rise * 2.5) / (lifetime(b) - rise * 2.5));
        // carried on the weather's wind (ClientBlasts.weather); rain washes the dust out of it
        double driftX = b.driftX, driftZ = b.driftZ;
        double grow = t < tg ? Math.pow(t / tg, 0.4) : 1;
        double cx = gx + driftX, cy = gy + hc, cz = gz + driftZ;
        float alpha = (float) (fade * (1 - b.washed));
        for (Seed s : seeds(b)) {
            switch (s.part) {
                case CORE -> {
                    if (glow < 0.03) continue;
                    // the fireball itself: early on a glowing sphere, then the hot heart of the cap
                    double fr = rf * grow;
                    double ccy = t < tg ? b.m.y() : gy + Math.max(h0, hc - tube * 0.2 * (1 - glow));
                    double cr = t < tg ? fr : tube * 0.8 + rf * 0.3;
                    double th = Math.acos(1 - 2 * s.u), ph = s.v * Math.PI * 2, rr = Math.cbrt(s.w) * cr * 0.85;
                    double x = (t < tg ? b.m.x() : cx) + rr * Math.sin(th) * Math.cos(ph), y = ccy + rr * Math.cos(th) * (t < tg ? 1 : 0.6), z = cz + rr * Math.sin(th) * Math.sin(ph);
                    float hot = (float) glow;
                    float r = 1, g = (float) net.minecraft.util.Mth.clamp(0.25 + 0.75 * hot * hot, 0, 1), bl = (float) net.minecraft.util.Mth.clamp(hot * hot * hot, 0, 1);
                    out.add(new Puff((float) x, (float) y, (float) z, (float) (cr * 0.55 * s.s), r * hot, g * hot, bl * hot, alpha, s.spin + (float) t * 0.2F, true));
                }
                case CAP -> {
                    if (t < tg * 0.8) continue;
                    double phi = s.u * Math.PI * 2, roll = s.v * Math.PI * 2 + rollPhase;
                    double ring = rm + tube * Math.cos(roll);
                    double x = cx + ring * Math.cos(phi), z = cz + ring * Math.sin(phi), y = cy + tube * 0.75 * Math.sin(roll);
                    double lit = net.minecraft.util.Mth.clamp(0.5 + 0.5 * Math.sin(roll), 0, 1);
                    out.add(smoke(x, y, z, tube * 0.75 * s.s, lit, glow, alpha, s.spin + (float) (t * 0.05)));
                }
                case DOME -> {
                    if (t < tg * 0.8) continue;
                    double phi = s.u * Math.PI * 2, rad = Math.sqrt(s.v) * rm;
                    double x = cx + rad * Math.cos(phi), z = cz + rad * Math.sin(phi), y = cy + tube * (0.55 + 0.25 * (1 - rad / Math.max(rm, 1)));
                    out.add(smoke(x, y, z, tube * 0.8 * s.s, 0.9, glow * 0.6, alpha, s.spin));
                }
                case STEM -> {
                    if (t < tg * 2) continue;
                    double grown = net.minecraft.util.Mth.clamp((t - tg * 2) / (rise * 0.4), 0, 1);
                    double stemTop = Math.max(0, hc - tube * 0.6) * grown;
                    double f = s.u;
                    double sr = (rm * 0.22 + rf * 0.15) * (1 + 1.6 * Math.pow(1 - f, 4)) * (0.6 + 0.4 * grown);
                    double phi = s.v * Math.PI * 2, rr = Math.sqrt(s.w) * sr * 0.7;
                    double x = gx + driftX * f + rr * Math.cos(phi), z = gz + driftZ * f + rr * Math.sin(phi), y = gy + f * stemTop;
                    double lit = 0.35 + 0.35 * f + 0.2 * Math.cos(phi);
                    out.add(dust(x, y, z, sr * 0.9 * s.s, lit, alpha * (float) Math.min(1, grown * 3)));
                }
                case SKIRT -> {
                    double arrive = Math.max(t - tg, 0);
                    if (arrive <= 0) continue;
                    double reach = Math.min(b.r.psi5() * 0.5, Math.max(rf * 1.5, rm * 1.2));
                    double rad = reach * Math.min(1, arrive / (reach / 300 + 1)) * (0.4 + 0.6 * Math.sqrt(s.u));
                    double phi = s.v * Math.PI * 2;
                    double sz = reach * 0.16 * s.s;
                    double x = gx + rad * Math.cos(phi), z = gz + rad * Math.sin(phi), y = gy + sz * 0.6 + s.w * rf * 0.45;
                    float a = alpha * (float) Math.max(0, 1 - arrive / (rise * 0.4));
                    if (a <= 0.01) continue;
                    out.add(dust(x, y, z, sz, 0.5, a));
                }
            }
        }
    }

    private static Puff smoke(double x, double y, double z, double size, double lit, double glow, float alpha, float spin) {
        // sunlit grey-white on top, brownish beneath, lit orange from inside while still hot
        float shade = (float) (0.45 + 0.5 * lit);
        float r = shade * 0.93F, g = shade * 0.9F, b = shade * 0.88F;
        float hot = (float) net.minecraft.util.Mth.clamp(glow * 1.4, 0, 1) * (float) (1 - lit * 0.6);
        r = Mth.lerp(hot, r, 0.95F);
        g = Mth.lerp(hot, g, 0.42F);
        b = Mth.lerp(hot, b, 0.16F);
        return new Puff((float) x, (float) y, (float) z, (float) size, r, g, b, alpha * 0.9F, spin, false);
    }

    private static Puff dust(double x, double y, double z, double size, double lit, float alpha) {
        float shade = (float) net.minecraft.util.Mth.clamp(0.35 + 0.45 * lit, 0, 1);
        return new Puff((float) x, (float) y, (float) z, (float) size, shade * 0.95F, shade * 0.85F, shade * 0.72F, alpha * 0.85F, 0, false);
    }

    // ---- puff textures -------------------------------------------------------------------------------
    private static void makeTextures() {
        textures = true;
        ImageTexture.registerSmooth(PUFF, blob(256, 1, false));
        ImageTexture.registerSmooth(GLOW, blob(256, 2, true));
    }

    /** A soft lumpy ball of smoke (or of light), fading out to the edge. */
    private static NativeImage blob(int n, int seed, boolean light) {
        NativeImage img = new NativeImage(n, n, false);
        Random r = new Random(seed);
        // a few octaves of value noise for the billows
        float[][] noise = new float[n][n];
        for (int oct = 0, cells = 4; oct < 4; oct++, cells *= 2) {
            float[][] g = new float[cells + 1][cells + 1];
            for (float[] row : g) for (int i = 0; i < row.length; i++) row[i] = r.nextFloat();
            float amp = 1F / (1 << oct);
            for (int y = 0; y < n; y++) {
                for (int x = 0; x < n; x++) {
                    float fx = x * cells / (float) n, fy = y * cells / (float) n;
                    int ix = (int) fx, iy = (int) fy;
                    float tx = fx - ix, ty = fy - iy;
                    tx = tx * tx * (3 - 2 * tx);
                    ty = ty * ty * (3 - 2 * ty);
                    float v = Mth.lerp(ty, Mth.lerp(tx, g[iy][ix], g[iy][ix + 1]), Mth.lerp(tx, g[iy + 1][ix], g[iy + 1][ix + 1]));
                    noise[y][x] += v * amp;
                }
            }
        }
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                float dx = (x + 0.5F) / n * 2 - 1, dy = (y + 0.5F) / n * 2 - 1;
                float d = (float) Math.sqrt(dx * dx + dy * dy);
                float edge = net.minecraft.util.Mth.clamp(1 - d, 0, 1);
                float a = net.minecraft.util.Mth.clamp(edge * 1.6F * (0.55F + noise[y][x] * 0.6F) - 0.1F, 0, 1);
                a = a * a * (3 - 2 * a);
                int shade = (int) (205 + 50 * net.minecraft.util.Mth.clamp(noise[y][x] - 0.5F + (1 - d) * 0.4F, 0, 1));
                if (light) {
                    int v = (int) (255 * a);
                    ImageTexture.argb(img, x, y, 0xFF000000 | (v << 16) | (v << 8) | v);
                } else {
                    shade = Math.min(255, shade);
                    ImageTexture.argb(img, x, y, ((int) (a * 255) << 24) | (shade << 16) | (shade << 8) | shade);
                }
            }
        }
        return img;
    }

    static Vector3f tmp = new Vector3f();
}
