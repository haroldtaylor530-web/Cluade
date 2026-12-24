package com.harold.groundzero.client;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.harold.groundzero.GroundZero;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * Builds each weapon's casing from its outline in shapes.json: the body turned on a lathe, fins,
 * box tails, the Gadget's sphere and cables. Everything is in metres along +X from the nose, so
 * one block is one metre and the weapons come out at their real size.
 */
public final class WeaponModels {
    private WeaponModels() {
    }

    /** One quad: four corners (x, y, z, u, v each) and a normal. */
    public record Quad(float[] v, float nx, float ny, float nz) {
    }

    public record Model(List<Quad> quads, ResourceLocation texture, float length, boolean upright) {
        public void emit(VertexConsumer vc, PoseStack.Pose pose, int light) {
            Matrix4f m = pose.pose();
            for (Quad q : quads) {
                Vector3f n = pose.normal().transform(new Vector3f(q.nx, q.ny, q.nz));
                float[] v = q.v;
                for (int k = 0; k < 4; k++) {
                    int o = k * 5;
                    vc.vertex(m, v[o], v[o + 1], v[o + 2]).color(255, 255, 255, 255).uv(v[o + 3], v[o + 4])
                            .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n.x, n.y, n.z).endVertex();
                }
            }
        }
    }

    private static final Map<String, Model> MODELS = new HashMap<>();
    private static JsonObject shapes;

    private static JsonObject shapes() {
        if (shapes == null) {
            try (InputStream in = WeaponModels.class.getResourceAsStream("/assets/groundzero/shapes.json")) {
                shapes = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            } catch (Exception e) {
                shapes = new JsonObject();
            }
        }
        return shapes;
    }

    public static Model get(String weapon) {
        return MODELS.computeIfAbsent(weapon, WeaponModels::build);
    }

    public static void clear() {
        MODELS.clear();
    }

    // texture layout: the casing paint fills the top 3/4, fins and fittings the bottom quarter
    private static final float FIN_V0 = 0.8F, FIN_V1 = 0.98F;

    private static Model build(String id) {
        JsonObject s = shapes().has(id) ? shapes().getAsJsonObject(id) : shapes().getAsJsonObject("little_boy");
        List<Quad> q = new ArrayList<>();
        float length = 1;
        if (s.has("lathe")) {
            JsonArray pts = s.getAsJsonArray("lathe");
            float[][] prof = new float[pts.size()][2];
            for (int i = 0; i < pts.size(); i++) {
                prof[i][0] = pts.get(i).getAsJsonArray().get(0).getAsFloat();
                prof[i][1] = pts.get(i).getAsJsonArray().get(1).getAsFloat();
            }
            length = prof[prof.length - 1][0];
            float maxR = 0;
            for (float[] p : prof) maxR = Math.max(maxR, p[1]);
            lathe(q, prof, length, maxR > 0.5F ? 40 : 24);
        }
        if (s.has("sphere")) {
            float r = s.get("sphere").getAsFloat();
            length = r * 2;
            sphere(q, r, s.has("cables") ? s.get("cables").getAsInt() : 0);
        }
        if (s.has("box")) {
            for (JsonElement e : s.getAsJsonArray("box")) {
                JsonObject b = e.getAsJsonObject();
                boxTail(q, b.get("x0").getAsFloat(), b.get("x1").getAsFloat(), b.get("half").getAsFloat(), b.get("t").getAsFloat());
            }
        }
        if (s.has("fins")) {
            for (JsonElement e : s.getAsJsonArray("fins")) {
                JsonObject f = e.getAsJsonObject();
                int n = f.get("n").getAsInt();
                float rot = f.has("rot") ? f.get("rot").getAsFloat() : 0;
                float sweep = f.has("sweep") ? f.get("sweep").getAsFloat() : 0;
                for (int i = 0; i < n; i++) {
                    fin(q, f.get("x0").getAsFloat(), f.get("x1").getAsFloat(), f.get("r0").getAsFloat(), f.get("r1").getAsFloat(),
                            f.get("t").getAsFloat(), (float) Math.toRadians(rot + i * 360.0 / n), sweep);
                }
            }
        }
        if (s.has("handles")) {
            float r = 0.2F;
            box(q, 0.18F, r, -0.03F, 0.48F, r + 0.06F, 0.03F);
            box(q, 0.18F, -r - 0.06F, -0.03F, 0.48F, -r, 0.03F);
        }
        ResourceLocation tex = GroundZero.id("weapon/" + id);
        ImageTexture.register(tex, paint(s.getAsJsonObject("paint"), length));
        return new Model(q, tex, length, s.has("upright") && s.get("upright").getAsBoolean());
    }

    // ---- shapes ----------------------------------------------------------------------------------------
    private static void lathe(List<Quad> q, float[][] prof, float length, int seg) {
        for (int i = 0; i + 1 < prof.length; i++) {
            float x0 = prof[i][0], r0 = prof[i][1], x1 = prof[i + 1][0], r1 = prof[i + 1][1];
            if (r0 == 0 && r1 == 0) continue;
            float dx = x1 - x0, dr = r1 - r0;
            float len = (float) Math.sqrt(dx * dx + dr * dr);
            // outward normal of this slice, in the (x, radial) plane
            float nx = len == 0 ? -1 : -dr / len, nr = len == 0 ? 0 : dx / len;
            if (dx == 0) {
                nx = r1 > r0 ? -1 : 1;
                nr = 0;
            }
            float v0 = x0 / length * 0.75F, v1 = x1 / length * 0.75F;
            for (int k = 0; k < seg; k++) {
                double a0 = Math.PI * 2 * k / seg, a1 = Math.PI * 2 * (k + 1) / seg;
                float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
                float u0 = (float) k / seg, u1 = (float) (k + 1) / seg;
                float am = (float) ((a0 + a1) / 2);
                q.add(new Quad(new float[] {
                        x0, r0 * c0, r0 * s0, u0, v0,
                        x1, r1 * c0, r1 * s0, u0, v1,
                        x1, r1 * c1, r1 * s1, u1, v1,
                        x0, r0 * c1, r0 * s1, u1, v0}, nx, nr * (float) Math.cos(am), nr * (float) Math.sin(am)));
            }
        }
    }

    private static void sphere(List<Quad> q, float r, int cables) {
        int lat = 20, lon = 32;
        for (int i = 0; i < lat; i++) {
            double t0 = Math.PI * i / lat, t1 = Math.PI * (i + 1) / lat;
            for (int j = 0; j < lon; j++) {
                double p0 = Math.PI * 2 * j / lon, p1 = Math.PI * 2 * (j + 1) / lon;
                float[] a = sp(r, t0, p0), b = sp(r, t1, p0), c = sp(r, t1, p1), d = sp(r, t0, p1);
                float u0 = (float) j / lon, u1 = (float) (j + 1) / lon, v0 = (float) i / lat * 0.75F, v1 = (float) (i + 1) / lat * 0.75F;
                double tm = (t0 + t1) / 2, pm = (p0 + p1) / 2;
                q.add(new Quad(new float[] {a[0], a[1], a[2], u0, v0, b[0], b[1], b[2], u0, v1, c[0], c[1], c[2], u1, v1, d[0], d[1], d[2], u1, v0},
                        (float) (Math.sin(tm) * Math.cos(pm)), (float) Math.cos(tm), (float) (Math.sin(tm) * Math.sin(pm))));
            }
        }
        // the 32 detonators of the implosion lens, each with its cable box
        Random rand = new Random(1945);
        for (int i = 0; i < cables; i++) {
            double t = Math.acos(1 - 2 * (i + 0.5) / cables), p = Math.PI * (1 + Math.sqrt(5)) * i;
            float[] c = sp(r + 0.04F, t, p);
            float h = 0.05F + rand.nextFloat() * 0.03F;
            box(q, c[0] - h, c[1] - h, c[2] - h, c[0] + h, c[1] + h, c[2] + h);
        }
    }

    private static float[] sp(float r, double theta, double phi) {
        // x along the old long axis so the sphere is centred at r along +X like the other models
        return new float[] {(float) (r + r * Math.sin(theta) * Math.cos(phi)), (float) (r * Math.cos(theta)), (float) (r * Math.sin(theta) * Math.sin(phi))};
    }

    /** A flat plate from radius r0 to r1 between x0 and x1, at angle {@code a}; {@code sweep} slants its outer edge back. */
    private static void fin(List<Quad> q, float x0, float x1, float r0, float r1, float t, float a, float sweep) {
        float c = (float) Math.cos(a), s = (float) Math.sin(a);
        float ox0 = x0 + (x1 - x0) * sweep;
        // the plate's corners in (x, radial) and its thickness across
        float[][] corner = {{x0, r0}, {x1, r0}, {x1, r1}, {ox0, r1}};
        float px = -s * t / 2, pz = c * t / 2; // across the plate
        float[] top = new float[20], bot = new float[20];
        for (int k = 0; k < 4; k++) {
            float x = corner[k][0], r = corner[k][1];
            float u = (x - x0) / Math.max(x1 - x0, 0.01F) * 0.5F, v = FIN_V0 + (r - r0) / Math.max(r1 - r0, 0.01F) * (FIN_V1 - FIN_V0);
            top[k * 5] = x;
            top[k * 5 + 1] = r * c + px;
            top[k * 5 + 2] = r * s + pz;
            top[k * 5 + 3] = u;
            top[k * 5 + 4] = v;
            bot[(3 - k) * 5] = x;
            bot[(3 - k) * 5 + 1] = r * c - px;
            bot[(3 - k) * 5 + 2] = r * s - pz;
            bot[(3 - k) * 5 + 3] = u;
            bot[(3 - k) * 5 + 4] = v;
        }
        q.add(new Quad(top, 0, -s, c));
        q.add(new Quad(bot, 0, s, -c));
    }

    /** The square drag box round the tail of Little Boy and Fat Man. */
    private static void boxTail(List<Quad> q, float x0, float x1, float h, float t) {
        box(q, x0, h - t, -h, x1, h, h);
        box(q, x0, -h, -h, x1, -h + t, h);
        box(q, x0, -h, h - t, x1, h, h);
        box(q, x0, -h, -h, x1, h, -h + t);
    }

    private static void box(List<Quad> q, float x0, float y0, float z0, float x1, float y1, float z1) {
        float u0 = 0.55F, u1 = 0.95F, v0 = FIN_V0, v1 = FIN_V1;
        q.add(new Quad(new float[] {x0, y1, z0, u0, v0, x0, y1, z1, u0, v1, x1, y1, z1, u1, v1, x1, y1, z0, u1, v0}, 0, 1, 0));
        q.add(new Quad(new float[] {x0, y0, z1, u0, v0, x0, y0, z0, u0, v1, x1, y0, z0, u1, v1, x1, y0, z1, u1, v0}, 0, -1, 0));
        q.add(new Quad(new float[] {x0, y0, z1, u0, v0, x1, y0, z1, u0, v1, x1, y1, z1, u1, v1, x0, y1, z1, u1, v0}, 0, 0, 1));
        q.add(new Quad(new float[] {x1, y0, z0, u0, v0, x0, y0, z0, u0, v1, x0, y1, z0, u1, v1, x1, y1, z0, u1, v0}, 0, 0, -1));
        q.add(new Quad(new float[] {x1, y0, z1, u0, v0, x1, y0, z0, u0, v1, x1, y1, z0, u1, v1, x1, y1, z1, u1, v0}, 1, 0, 0));
        q.add(new Quad(new float[] {x0, y0, z0, u0, v0, x0, y0, z1, u0, v1, x0, y1, z1, u1, v1, x0, y1, z0, u1, v0}, -1, 0, 0));
    }

    // ---- paint ---------------------------------------------------------------------------------------
    private static int rgb(String hex) {
        return Integer.parseInt(hex.substring(1), 16);
    }

    private static NativeImage paint(JsonObject p, float length) {
        int w = 128, h = 128;
        NativeImage img = new NativeImage(w, h, false);
        int base = p != null && p.has("base") ? rgb(p.get("base").getAsString()) : 0x777777;
        double noise = p != null && p.has("noise") ? p.get("noise").getAsDouble() : 0.05;
        Random rand = new Random(base);
        int casing = (int) (h * 0.75);
        for (int y = 0; y < h; y++) {
            float along = y / (float) casing * length;
            int col = base;
            if (p != null && p.has("bands") && y < casing) {
                for (JsonElement e : p.getAsJsonArray("bands")) {
                    JsonArray b = e.getAsJsonArray();
                    if (along >= b.get(0).getAsFloat() && along <= b.get(1).getAsFloat()) col = rgb(b.get(2).getAsString());
                }
            }
            for (int x = 0; x < w; x++) {
                int c = col;
                if (y >= casing) c = shade(base, 0.85); // fins: a touch darker
                double n = 1 + (rand.nextDouble() - 0.5) * 0.8 * noise + (Math.sin(x * 0.21) * Math.cos(y * 0.13)) * noise * 0.6;
                // weathering streaks along the casing
                n *= 1 + 0.03 * Math.sin(x * 0.7 + Math.sin(y * 0.11) * 3);
                ImageTexture.argb(img, x, y, 0xFF000000 | shade(c, n));
            }
        }
        if (p != null && p.has("seams")) {
            int sc = rgb(p.has("seamColor") ? p.get("seamColor").getAsString() : "#222222");
            int sw = p.has("seamWidth") ? p.get("seamWidth").getAsInt() : 1;
            for (JsonElement e : p.getAsJsonArray("seams")) {
                int y = Math.round(e.getAsFloat() / length * casing);
                for (int d = 0; d < sw; d++) {
                    for (int x = 0; x < w; x++) if (y + d < casing) ImageTexture.argb(img, x, y + d, 0xFF000000 | sc);
                }
                // rivets either side of the seam
                for (int x = 2; x < w; x += 6) {
                    if (y - 2 >= 0) ImageTexture.argb(img, x, y - 2, 0xFF000000 | shade(base, 0.7));
                    if (y + sw + 1 < casing) ImageTexture.argb(img, x, y + sw + 1, 0xFF000000 | shade(base, 0.7));
                }
            }
            if (p.has("meridians")) {
                int m = p.get("meridians").getAsInt();
                for (int k = 0; k < m; k++) {
                    int x = k * w / m;
                    for (int y = 0; y < casing; y++) for (int d = 0; d < sw; d++) ImageTexture.argb(img, (x + d) % w, y, 0xFF000000 | sc);
                }
            }
        }
        if (p != null && p.has("detail")) {
            int dc = rgb(p.get("detail").getAsString());
            for (int y = casing; y < h; y++) for (int x = 0; x < w; x++) ImageTexture.argb(img, x, y, 0xFF000000 | shade(dc, 1 + (rand.nextDouble() - 0.5) * 0.3));
        }
        return img;
    }

    private static int shade(int rgb, double f) {
        int r = (int) Math.max(0, Math.min(255, ((rgb >> 16) & 255) * f));
        int g = (int) Math.max(0, Math.min(255, ((rgb >> 8) & 255) * f));
        int b = (int) Math.max(0, Math.min(255, (rgb & 255) * f));
        return (r << 16) | (g << 8) | b;
    }
}
