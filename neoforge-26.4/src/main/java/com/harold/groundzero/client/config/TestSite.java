package com.harold.groundzero.client.config;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.RandomSource;

/**
 * The settings screen's animated background: a desert test site at dusk. Mesas slide slowly past, the
 * shot tower stands on the flat, Joshua trees sway, the stars come out, and every half minute or so a
 * shot goes off: the flash, the fireball climbing into a mushroom cloud that drifts off on the wind and
 * fades, the dust wave running out across the desert, and ash drifting down afterwards.
 */
final class TestSite {
    private static final int MOTES = 60;
    private static final float PERIOD = 26F;
    private final RandomSource rand = RandomSource.create(0x7121);
    private final float[][] motes = new float[MOTES][4]; // x, y, speed, phase (screen fractions)
    private float time;
    /** Wind the cloud drifts on, in screen widths per second; the screen sets it from the wind slider. */
    float wind = 0.004F;

    TestSite() {
        for (float[] m : motes) {
            m[0] = rand.nextFloat();
            m[1] = rand.nextFloat();
            m[2] = 0.008F + rand.nextFloat() * 0.02F;
            m[3] = rand.nextFloat() * 6.28F;
        }
    }

    float time() {
        return time;
    }

    /** Seconds since the last shot, or -1 before the first one. */
    float sinceShot() {
        float t = time - 3F;
        return t < 0 ? -1 : t % PERIOD;
    }

    // ---- colour helpers --------------------------------------------------------------------------------

    static int lerp(int a, int b, float t) {
        t = Math.max(0, Math.min(1, t));
        int aa = a >>> 24, ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
        int ba = b >>> 24, br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
        return ((int) (aa + (ba - aa) * t) << 24) | ((int) (ar + (br - ar) * t) << 16)
                | ((int) (ag + (bg - ag) * t) << 8) | (int) (ab + (bb - ab) * t);
    }

    static int alpha(int argb, float m) {
        int a = (int) (((argb >>> 24) & 255) * Math.max(0, Math.min(1, m)));
        return (a << 24) | (argb & 0xFFFFFF);
    }

    static float hash(int i) {
        int h = i * 0x27D4EB2D;
        h ^= h >>> 15;
        h *= 0x2C1B3C6D;
        h ^= h >>> 12;
        return (h & 0xFFFFFF) / (float) 0x1000000;
    }

    static void disc(GuiGraphicsExtractor g, int cx, int cy, float r, int col) {
        int ri = (int) Math.ceil(r);
        for (int dy = -ri; dy <= ri; dy++) {
            float s = r * r - dy * dy;
            if (s < 0) continue;
            int hw = (int) Math.sqrt(s);
            g.fill(cx - hw, cy + dy, cx + hw + 1, cy + dy + 1, col);
        }
    }

    // ---- the scene -------------------------------------------------------------------------------------

    void render(GuiGraphicsExtractor g, int w, int h, float dt) {
        time += dt;
        float te = sinceShot();
        // how much the fireball is lighting everything: blinding at first, a long orange glow after
        float light = te < 0 ? 0 : te < 0.25F ? 1 : (float) Math.exp(-(te - 0.25F) / 2.2F);
        int horizon = (int) (h * 0.62F);
        int gzX = (int) (w * 0.34F);

        g.fillGradient(0, 0, w, horizon, lerp(0xFF0A0E1C, 0xFF5A4A40, light * 0.8F), lerp(0xFF6A3828, 0xFFE8B070, light * 0.7F));
        g.fillGradient(0, horizon - h / 5, w, horizon, 0x00E07A40, alpha(0xFFE07A40, 0.25F + 0.3F * light));
        stars(g, w, horizon, light);
        mesas(g, w, h, horizon, light);
        // the desert floor
        g.fillGradient(0, horizon, w, h, lerp(0xFF3A2620, 0xFF8A5A38, light * 0.7F), lerp(0xFF1A120E, 0xFF3A2418, light * 0.5F));
        for (int i = 0; i < 40; i++) {
            int y = horizon + 2 + (int) (Math.pow(hash(i * 5 + 1), 1.6) * (h - horizon));
            int x = (int) (hash(i * 5 + 2) * w);
            int len = 6 + (int) (hash(i * 5 + 3) * 30 * (1 + (y - horizon) / (float) (h - horizon)));
            g.fill(x, y, x + len, y + 1, alpha(0xFF000000, 0.18F));
        }
        if (te >= 0) shot(g, w, h, horizon, gzX, te);
        tower(g, gzX, horizon, te);
        joshuaTrees(g, w, h, horizon, light);
        motes(g, w, h, dt, te);

        if (te >= 0 && te < 1.2F) {
            float f = te < 0.08F ? 0.95F : 0.95F * (float) Math.exp(-(te - 0.08F) / 0.25F);
            g.fill(0, 0, w, h, alpha(0xFFFFFFF4, f));
        }
        g.fillGradient(0, 0, w, h / 5, 0x90000000, 0x00000000);
        g.fillGradient(0, h - h / 6, w, h, 0x00000000, 0x90000000);
    }

    private void stars(GuiGraphicsExtractor g, int w, int horizon, float light) {
        float vis = 1 - light;
        if (vis <= 0.02F) return;
        for (int i = 0; i < 90; i++) {
            int x = (int) (hash(i * 3 + 1) * w);
            int y = (int) (hash(i * 3 + 2) * horizon * 0.75F);
            float tw = 0.45F + 0.55F * (float) Math.sin(time * (0.8F + hash(i * 3 + 3) * 2.5F) + i);
            float fade = 1F - (float) y / (horizon * 0.75F);
            g.fill(x, y, x + 1, y + 1, alpha(0xFFF0E8FF, tw * fade * vis * 0.8F));
        }
    }

    /** Flat-topped mesas and buttes on the horizon, sliding slowly past. */
    private void mesas(GuiGraphicsExtractor g, int w, int h, int horizon, float light) {
        float off = time * 2.5F;
        int far = lerp(0xFF2A1A20, 0xFF7A4A38, light * 0.8F), near = lerp(0xFF201418, 0xFF5A3428, light * 0.8F);
        for (int layer = 0; layer < 2; layer++) {
            int col = layer == 0 ? far : near;
            float o = off * (layer == 0 ? 0.5F : 1F), amp = h * (layer == 0 ? 0.09F : 0.06F);
            for (int x = 0; x < w; x += 2) {
                float u = (x + o) / (layer == 0 ? 90F : 60F);
                float v = (float) (Math.sin(u) + 0.6 * Math.sin(u * 2.3 + 1.7) + 0.3 * Math.sin(u * 5.1 + layer));
                // clip the tops flat: that's what makes them mesas
                float hgt = Math.max(0, Math.min(v, 0.7F)) / 0.7F;
                int top = horizon - (int) (hgt * amp) - (layer == 0 ? 2 : 0);
                if (top < horizon) g.fill(x, top, x + 2, horizon, col);
            }
        }
    }

    /** The shot tower, and the gadget's shed on top until the shot. */
    private void tower(GuiGraphicsExtractor g, int gx, int horizon, float te) {
        if (te >= 0 && te < PERIOD - 3) return; // gone with the shot; it is built again before the next one
        int th = Math.max(16, horizon / 6);
        int col = 0xFF0E0A0C;
        g.fill(gx - 4, horizon - th, gx - 3, horizon, col);
        g.fill(gx + 3, horizon - th, gx + 4, horizon, col);
        for (int y = horizon - th; y < horizon; y += 4) g.fill(gx - 4, y, gx + 4, y + 1, col);
        g.fill(gx - 5, horizon - th - 4, gx + 5, horizon - th, col);
        float blink = (float) Math.sin(time * 3) > 0.6F ? 1 : 0.2F;
        g.fill(gx, horizon - th - 6, gx + 1, horizon - th - 5, alpha(0xFFFF4030, blink));
    }

    private void joshuaTrees(GuiGraphicsExtractor g, int w, int h, int horizon, float light) {
        float off = time * 6F;
        int col = lerp(0xFF0C0808, 0xFF2A1810, light * 0.6F);
        for (int i = 0; i < 7; i++) {
            float span = w + 120;
            float x = ((hash(i * 9 + 1) * span - off) % span + span) % span - 60;
            int base = horizon + (int) ((0.25F + 0.6F * hash(i * 9 + 2)) * (h - horizon));
            float s = 0.6F + 0.9F * (base - horizon) / (float) (h - horizon);
            int trunk = (int) (14 * s), ix = (int) x;
            float sway = (float) Math.sin(time * 0.8F + i) * s;
            g.fill(ix, base - trunk, ix + Math.max(1, (int) (2 * s)), base, col);
            for (int a = 0; a < 3; a++) {
                int dir = a == 1 ? 0 : a == 0 ? -1 : 1;
                int ax = ix + dir * (int) (5 * s), ay = base - trunk + (int) (a * 2 * s);
                g.fill(Math.min(ix, ax), ay, Math.max(ix, ax) + 1, ay + Math.max(1, (int) s), col);
                int tip = ax + (int) sway;
                g.fill(tip - (int) s, ay - (int) (6 * s), tip + (int) s + 1, ay, col);
                g.fill(tip - (int) (2 * s), ay - (int) (8 * s), tip + (int) (2 * s) + 1, ay - (int) (5 * s), col);
            }
        }
    }

    /** The fireball, the mushroom cloud it becomes, and the dust wave along the ground. */
    private void shot(GuiGraphicsExtractor g, int w, int h, int horizon, int gx, float te) {
        float scale = h / 300F;
        float fade = te < 13 ? 1 : Math.max(0, 1 - (te - 13) / 9F);
        float drift = te * wind * w;
        // the dust wave running out across the flat
        if (te < 9) {
            float reach = te * w * 0.11F;
            float a = Math.max(0, 1 - te / 9F);
            int hh = (int) (6 * scale + te * 2 * scale);
            for (int side = -1; side <= 1; side += 2) {
                int x0 = gx + side * (int) (reach * 0.7F), x1 = gx + side * (int) reach;
                g.fillGradient(Math.min(x0, x1), horizon - hh, Math.max(x0, x1), horizon + 2, alpha(0xFFB89070, 0), alpha(0xFFB89070, 0.55F * a));
            }
            g.fillGradient(gx - (int) (reach * 0.7F), horizon - hh / 2, gx + (int) (reach * 0.7F), horizon + 3, alpha(0xFF9A7458, 0), alpha(0xFF9A7458, 0.4F * a));
        }
        // the fireball rises and cools into the cap; the stem follows it up
        float rise = (float) (1 - Math.exp(-te / 4.5F));
        float capY = horizon - 8 * scale - rise * horizon * 0.62F;
        float capX = gx + drift;
        float r = 6 * scale + 14 * scale * (float) Math.min(1, Math.pow(te / 1.5F, 0.4));
        float spread = 1 + Math.max(0, te - 3) * 0.06F;
        float glow = (float) Math.exp(-te / 3.5F);
        // stem
        if (te > 1.2F) {
            float stemTop = capY + r * 0.6F;
            float grown = Math.min(1, (te - 1.2F) / 3F);
            for (int y = horizon; y > stemTop; y -= 2) {
                float f = (horizon - y) / Math.max(1F, horizon - stemTop);
                if (f > grown) break;
                float sw = (3 + 5 * (float) Math.pow(1 - f, 3)) * scale;
                int sx = (int) (gx + drift * f);
                int c = lerp(0xFF7A5848, 0xFFB09080, f);
                g.fill(sx - (int) sw, y - 2, sx + (int) sw + 1, y, alpha(c, 0.85F * fade));
            }
        }
        // the cap: a rolling ring of puffs, glowing orange inside while it is hot
        int puffs = 16;
        for (int i = 0; i < puffs; i++) {
            float ang = i / (float) puffs * 6.283F + te * 0.25F;
            float rx = (float) Math.cos(ang) * r * 1.1F * spread, ry = (float) Math.sin(ang) * r * 0.45F;
            float pr = r * (0.45F + 0.12F * hash(i * 7 + 3)) * (0.8F + 0.2F * spread);
            float lit = 0.5F + 0.5F * (float) -Math.sin(ang);
            int smoke = lerp(0xFF6A5048, 0xFFD8C8BC, lit);
            int col = lerp(smoke, lerp(0xFFFF8A30, 0xFFFFF0C0, glow), glow * 0.85F);
            disc(g, (int) (capX + rx), (int) (capY + ry), pr, alpha(col, 0.9F * fade));
        }
        disc(g, (int) capX, (int) (capY - r * 0.2F), r * 0.8F * spread, alpha(lerp(0xFFC8B4A4, 0xFFFFD080, glow), 0.92F * fade));
        if (glow > 0.05F) {
            disc(g, (int) capX, (int) capY, r * 1.8F, alpha(0xFFFFA040, glow * 0.18F));
            disc(g, (int) capX, (int) capY, r * 0.55F, alpha(0xFFFFF8E0, glow * glow));
        }
        // the condensation ring that flashes round the stem in the first seconds
        if (te > 2 && te < 6) {
            float a = 1 - Math.abs(te - 4) / 2;
            int ry = (int) (capY + r * 1.6F);
            g.fill((int) (capX - r * 1.8F * spread), ry, (int) (capX + r * 1.8F * spread), ry + 1, alpha(0xFFFFFFFF, a * 0.4F * fade));
        }
    }

    private void motes(GuiGraphicsExtractor g, int w, int h, float dt, float te) {
        // ash comes down thicker for a while after a shot
        float thick = te < 0 ? 0.3F : te < 4 ? 0.3F : 0.3F + 0.7F * (float) Math.exp(-(te - 4) / 8);
        for (int i = 0; i < MOTES; i++) {
            float[] m = motes[i];
            m[1] += m[2] * dt;
            m[0] += (wind * 2 + 0.003F * (float) Math.sin(time * 0.7F + m[3])) * dt;
            if (m[1] > 1) {
                m[1] = 0;
                m[0] = rand.nextFloat();
            }
            if (m[0] > 1) m[0] -= 1;
            if (m[0] < 0) m[0] += 1;
            if (i > MOTES * thick) continue;
            int x = (int) (m[0] * w), y = (int) (m[1] * h);
            int c = i % 3 == 0 ? 0xFF2A2420 : 0xFFB8ACA0;
            g.fill(x, y, x + 1, y + 1, alpha(c, 0.5F + 0.3F * (float) Math.sin(time * 2 + m[3])));
        }
    }
}
