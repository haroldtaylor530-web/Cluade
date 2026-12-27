package com.harold.groundzero.client;

import java.util.ArrayList;
import java.util.List;

import com.harold.groundzero.ModContent;
import com.harold.groundzero.blast.Physics;
import com.harold.groundzero.net.Net;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The blasts as the player experiences them: the flash (instant), the fireball and the cloud
 * (drawn by CloudRenderer), and then, only when the shock actually gets here, the boom, the wind,
 * the shaking and the dust. Far away that can be a minute or more after the flash.
 */
public final class ClientBlasts {
    private ClientBlasts() {
    }

    public static final class B {
        public final Net.BlastMsg m;
        public final Physics.Radii r;
        public final double height;
        boolean heard, windHeard;
        double arrival = -1; // seconds after the burst the shock reaches the player
        double psiHere;
        boolean visibleAtStart;
        double fluenceHere;
        /** How far the wind has carried the cloud (m east, m south), and how much rain has washed out of it. */
        public double driftX, driftZ, washed;
        double windT = -1;

        B(Net.BlastMsg m) {
            this.m = m;
            this.height = Math.max(0, m.y() - m.groundY());
            this.r = Physics.Radii.of(m.kt(), height);
        }

        public Vec3 burst() {
            return new Vec3(m.x(), m.y(), m.z());
        }

        /** Seconds since the burst. */
        public double age(float partial) {
            ClientLevel level = Minecraft.getInstance().level;
            if (level == null) return 0;
            return (level.getGameTime() - m.t0() + partial) / 20.0;
        }
    }

    public static final List<B> ACTIVE = new ArrayList<>();

    public static void add(Net.BlastMsg m) {
        for (B b : ACTIVE) if (b.m.id() == m.id() && b.m.t0() == m.t0()) return;
        B b = new B(m);
        var p = Minecraft.getInstance().player;
        if (p != null) {
            Vec3 eye = p.getEyePosition();
            double slant = eye.distanceTo(b.burst());
            b.arrival = Physics.arrivalTime(m.kt(), slant);
            b.psiHere = Physics.overpressure(m.kt(), slant);
            b.fluenceHere = Physics.fluence(m.kt(), slant);
            b.visibleAtStart = sees(eye, b.burst());
            // joined after the shock already passed: no boom now
            if (b.age(0) > b.arrival + 2) {
                b.heard = true;
                b.windHeard = true;
            }
        }
        ACTIVE.add(b);
    }

    private static boolean sees(Vec3 eye, Vec3 burst) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return true;
        Vec3 to = burst;
        double d = eye.distanceTo(burst);
        if (d > 600) to = eye.add(burst.subtract(eye).normalize().scale(600));
        var hit = level.clip(new ClipContext(eye, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, Minecraft.getInstance().player));
        return hit.getType() == HitResult.Type.MISS;
    }

    public static void clear() {
        ACTIVE.clear();
    }

    // ---- every client tick ------------------------------------------------------------------------
    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            ACTIVE.clear();
            return;
        }
        RandomSource rand = mc.level.getRandom();
        ACTIVE.removeIf(b -> b.age(0) > CloudRenderer.lifetime(b) + 10);
        for (B b : ACTIVE) {
            double age = b.age(0);
            weather(mc, b, age);
            if (!b.heard && age >= b.arrival) {
                b.heard = true;
                boom(b);
            }
            // dust and ash falling over the burnt area for minutes afterwards
            if (age > b.arrival && age < b.arrival + 600) {
                double gr = Math.hypot(mc.player.getX() - b.m.x(), mc.player.getZ() - b.m.z());
                if (gr < b.r.ignite() * 1.3) {
                    double density = 1 - gr / (b.r.ignite() * 1.3);
                    int n = (int) (density * 18);
                    for (int i = 0; i < n; i++) {
                        double x = mc.player.getX() + (rand.nextDouble() - 0.5) * 40, z = mc.player.getZ() + (rand.nextDouble() - 0.5) * 40;
                        double y = mc.player.getY() + rand.nextDouble() * 20;
                        // ash blows with the wind; rain beats it down out of the air
                        double wet = com.harold.groundzero.blast.Wind.rain(mc.level, x, y, z);
                        if (wet > 0 && rand.nextFloat() < wet * 0.7F) continue;
                        double[] w = com.harold.groundzero.blast.Wind.at(mc.level, x, y, z);
                        mc.level.addParticle(rand.nextBoolean() ? ParticleTypes.ASH : ParticleTypes.WHITE_ASH, x, y, z,
                                w[0] / 20 * 0.6, -0.02 - wet * 0.1, w[1] / 20 * 0.6);
                    }
                }
            }
            // the dust wall when the shock goes by
            if (age >= b.arrival && age < b.arrival + 1.5 && b.psiHere >= 0.8) {
                Vec3 away = mc.player.position().subtract(b.m.x(), mc.player.getY(), b.m.z()).normalize();
                double v = Math.min(Physics.windSpeed(b.psiHere) / 20, 2.5);
                int ground = mc.level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, mc.player.getBlockX(), mc.player.getBlockZ());
                if (mc.player.getY() - ground < 12) {
                    for (int i = 0; i < 6; i++) {
                        double x = mc.player.getX() + (rand.nextDouble() - 0.5) * 24, z = mc.player.getZ() + (rand.nextDouble() - 0.5) * 24;
                        mc.level.addParticle(ParticleTypes.POOF, x, ground + rand.nextDouble() * 2, z, away.x * v, 0.01, away.z * v);
                    }
                }
            }
        }
    }

    /** Carries the cloud on the wind and lets rain wash the dust out of it. */
    private static void weather(Minecraft mc, B b, double age) {
        double cy = b.m.groundY() + b.r.cloudTop() * 0.7;
        double cx = b.m.x() + b.driftX, cz = b.m.z() + b.driftZ;
        double[] w = com.harold.groundzero.blast.Wind.at(mc.level, cx, cy, cz);
        if (b.windT < 0) {
            // joining late: assume the wind has been much like this all along
            b.driftX = w[0] * age;
            b.driftZ = w[1] * age;
            b.windT = age;
            return;
        }
        double dt = net.minecraft.util.Mth.clamp(age - b.windT, 0.0, 1.0);
        b.windT = age;
        // the fireball rises before the wind can take it; the cloud drifts once it is up
        double up = net.minecraft.util.Mth.clamp(age / Math.max(Physics.cloudRiseTime(b.m.kt()), 1), 0.0, 1.0);
        b.driftX += w[0] * dt * up;
        b.driftZ += w[1] * dt * up;
        // rain scavenges the dust: a cloud caught in a storm thins out over ten minutes or so
        double wet = com.harold.groundzero.blast.Wind.rain(mc.level, cx, cy, cz);
        if (wet > 0 && age > Physics.cloudRiseTime(b.m.kt())) b.washed = Math.min(0.9, b.washed + dt * wet / 600);
    }

    private static void boom(B b) {
        Minecraft mc = Minecraft.getInstance();
        double psi = b.psiHere;
        // louder and sharper close in; a long rolling rumble far off
        float vol = (float) net.minecraft.util.Mth.clamp(0.25 + Math.log10(psi * 50 + 1) * 0.45, 0.15, 1.0);
        play(mc, psi > 1.5 ? ModContent.BOOM_NEAR.get() : ModContent.BOOM_FAR.get(), vol, psi > 1.5 ? 0.9F : 0.8F);
        if (psi > 0.6) play(mc, ModContent.BLAST_WIND.get(), (float) net.minecraft.util.Mth.clamp(psi / 5, 0.3, 1.0), 1F);
        play(mc, ModContent.RUMBLE.get(), vol * 0.8F, 0.7F + (float) Math.min(0.3, 1 / (1 + b.m.kt() / 100)));
    }

    private static void play(Minecraft mc, SoundEvent e, float vol, float pitch) {
        mc.getSoundManager().play(new SimpleSoundInstance(e.getLocation(), SoundSource.MASTER, vol, pitch, RandomSource.create(), false, 0,
                SoundInstance.Attenuation.NONE, 0, 0, 0, true));
    }

    // ---- the flash on screen -----------------------------------------------------------------------
    public static void hud(GuiGraphics g, float partial) {
        Minecraft mc = Minecraft.getInstance();
        double total = 0;
        for (B b : ACTIVE) total += flash(b, partial);
        if (total <= 0.004) return;
        int a = (int) (net.minecraft.util.Mth.clamp(total, 0, 1) * 255);
        // white-hot at first, yellowing as it fades
        int col = total > 0.6 ? 0xFFFFFF : 0xFFF2C8;
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), (a << 24) | col);
    }

    /** How strongly the flash whites out the view now (0..1). */
    static double flash(B b, float partial) {
        double t = b.age(partial);
        double peak = Physics.thermalPeak(b.m.kt());
        double len = Math.max(0.6, peak * 12);
        if (t > len + 2) return 0;
        double shape = t < peak ? t / peak : Math.exp(-(t - peak) / (len / 3));
        double q = b.fluenceHere;
        double strength = net.minecraft.util.Mth.clamp(Math.log10(q * 2000 + 1) / 4.0, 0.12, 1.0);
        if (!b.visibleAtStart) strength *= 0.25; // lit sky only
        return strength * shape;
    }

    /** Camera shake (degrees) once the shock is here. */
    public static float shake(float partial) {
        double total = 0;
        for (B b : ACTIVE) {
            double t = b.age(partial) - b.arrival;
            if (t < 0 || t > 6) continue;
            double amp = Math.min(b.psiHere * 1.8, 7) + 0.25;
            total += amp * Math.exp(-t / 1.2);
        }
        return (float) total;
    }
}
