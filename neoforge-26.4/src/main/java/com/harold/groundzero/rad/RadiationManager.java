package com.harold.groundzero.rad;

import java.util.Iterator;
import java.util.Map;
import java.util.WeakHashMap;

import com.harold.groundzero.blast.Blast;
import com.harold.groundzero.blast.Wind;
import com.harold.groundzero.blast.BlastManager;
import com.harold.groundzero.blast.Damage;
import com.harold.groundzero.blast.Radiation;
import com.harold.groundzero.item.MeterItem;
import com.harold.groundzero.net.Net;
import com.harold.groundzero.weapon.Weapon;

import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * Doses: what each body has taken, the fallout lying around, and the radiation sickness that
 * follows on the game's clock (a Minecraft day is a day). Dose is kept with the entity, so it
 * survives saving; a player who dies and respawns starts again at none.
 */
public final class RadiationManager {
    private RadiationManager() {
    }

    private static final String DOSE = "groundzero.dose", T0 = "groundzero.dose_t0", LUCK = "groundzero.dose_u";

    /** what point sources (a critical assembly) are pouring into each body this second, Sv/h */
    private static final Map<LivingEntity, double[]> POINT = new WeakHashMap<>();
    /** bodies with a fatal dose, watched until it kills them */
    private static final Map<LivingEntity, Boolean> DOOMED = new WeakHashMap<>();

    public static double dose(LivingEntity e) {
        return e.getPersistentData().getDoubleOr(DOSE, 0);
    }

    private static boolean immune(LivingEntity e) {
        return e instanceof ArmorStand || (e instanceof Player p && (p.isCreative() || p.isSpectator()));
    }

    /** Adds a dose (Sv) to a body. */
    public static void addDose(ServerLevel level, LivingEntity e, double sv) {
        if (!com.harold.groundzero.Config.get(com.harold.groundzero.Config.RADIATION)) return;
        if (sv <= 0 || immune(e) || !e.isAlive()) return;
        CompoundTag t = e.getPersistentData();
        double before = t.getDoubleOr(DOSE, 0), after = before + sv;
        t.putDouble(DOSE, after);
        if (before < 0.5 && after >= 0.5) t.putLong(T0, level.getGameTime());
        if (!t.contains(LUCK)) t.putDouble(LUCK, e.getRandom().nextDouble());
        if (after >= 2) DOOMED.put(e, Boolean.TRUE);
    }

    /** A source in the room this second: {@code svh} reaching the body after shielding. */
    public static void addRate(LivingEntity e, double svh) {
        POINT.computeIfAbsent(e, k -> new double[1])[0] += svh;
    }

    /** A body coming back into the world with a dose still working on it. */
    public static void joined(LivingEntity e) {
        if (dose(e) >= 2) DOOMED.put(e, Boolean.TRUE);
    }

    // ---- the initial radiation of a burst ------------------------------------------------------------

    /** The neutrons and gamma rays of the burst, through whatever lies between. */
    public static void prompt(ServerLevel level, LivingEntity e, Blast b) {
        Vec3 burst = b.burst();
        Vec3 body = e.position().add(0, e.getBbHeight() * 0.5, 0);
        double open = Radiation.prompt(b.kt, body.distanceTo(burst));
        if (open < 0.05) return;
        addDose(level, e, open * Shield.line(level, body, burst, true, 72, null));
    }

    /** How far out a burst's initial radiation matters (0.3 Sv in the open). */
    public static double promptReach(double kt) {
        return Radiation.promptRange(kt, 0.3);
    }

    // ---- fallout -------------------------------------------------------------------------------------

    /** Fallout dose rate in the open at a point (Sv/h), from every burst in the level that touched the ground. */
    public static double falloutAt(ServerLevel level, double x, double z) {
        if (!com.harold.groundzero.Config.get(com.harold.groundzero.Config.FALLOUT)) return 0;
        double sum = 0;
        long now = level.getGameTime();
        for (Blast b : BlastManager.blasts(level)) {
            Weapon w = Weapon.byId(b.weapon);
            double fission = w != null ? w.fission() : 0.5;
            double ground = Radiation.groundFactor(b.height(), b.r.fireball());
            if (ground <= 0) continue;
            // the plume lies along the wind the cloud has drifted on (the weather's, see blast/Wind)
            double[] cw = cloudWind(level, b);
            double speed = Math.hypot(cw[0], cw[1]);
            double wx = speed > 1e-6 ? cw[0] / speed : 1, wz = speed > 1e-6 ? cw[1] / speed : 0;
            double dx = x - b.x, dz = z - b.z;
            double down = dx * wx + dz * wz, cross = -dx * wz + dz * wx;
            double hours = (now - b.t0) / Radiation.TICKS_PER_HOUR;
            sum += Radiation.fallout(b.kt, fission, ground, down, cross, hours, cw[2]);
        }
        return sum;
    }

    /** Mean wind the cloud has ridden: {east, south} direction (summed) and mean speed, m/s. */
    static double[] cloudWind(ServerLevel level, Blast b) {
        if (b.windN > 0) return new double[]{b.windE, b.windS, b.windV / b.windN};
        double[] w = Wind.at(level, b.x, b.groundY + b.r.cloudTop() * 0.7, b.z);
        return new double[]{w[0], w[1], Math.hypot(w[0], w[1])};
    }

    // ---- once a second -------------------------------------------------------------------------------
    public static void tick(ServerLevel level) {
        long now = level.getGameTime();
        if (now % 20 != 0) return;
        // the wind the clouds are drifting on, while they still have dust to drop (the first day)
        for (Blast b : BlastManager.blasts(level)) {
            if ((now - b.t0) / Radiation.TICKS_PER_HOUR > 24) continue;
            double[] w = Wind.at(level, b.x, b.groundY + b.r.cloudTop() * 0.7, b.z);
            b.windE += w[0];
            b.windS += w[1];
            b.windV += Math.hypot(w[0], w[1]);
            b.windN++;
        }
        double hoursPerSecond = 20 / Radiation.TICKS_PER_HOUR;
        for (ServerPlayer p : level.players()) {
            Vec3 eye = p.getEyePosition();
            double open = falloutAt(level, eye.x, eye.z);
            double rate = open > 1e-9 ? open * Shield.fallout(level, eye) : 0;
            // fresh fallout dust in the air is breathed in: a dose from inside that no wall stops,
            // only clean air does (a sealed room, a filtered vent)
            if (open > 1e-9) rate += open * inhaled(level, eye, now) * airFilter(level, p.blockPosition(), eye, true);
            double[] pt = POINT.remove(p);
            if (pt != null) rate += pt[0];
            if (!immune(p)) addDose(level, p, rate * hoursPerSecond);
            if (MeterItem.holding(p)) Net.sendMeter(p, rate + Radiation.BACKGROUND, dose(p));
            sickness(level, p, now);
        }
        // animals and villagers near players lie in the fallout too (every 5 s, a bounded number)
        if (now % 100 == 0) {
            java.util.Set<LivingEntity> seen = new java.util.HashSet<>();
            int budget = 300;
            for (ServerPlayer p : level.players()) {
                for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(96, 48, 96))) {
                    if (e instanceof Player || !e.isAlive() || immune(e) || !seen.add(e) || budget-- <= 0) continue;
                    Vec3 eye = e.getEyePosition();
                    double open = falloutAt(level, eye.x, eye.z);
                    if (open <= 1e-9) continue;
                    double rate = open * Shield.fallout(level, eye) + open * inhaled(level, eye, now) * airFilter(level, e.blockPosition(), eye, false);
                    addDose(level, e, rate * hoursPerSecond * 5);
                }
            }
        }
        // mobs a critical assembly is shining on
        for (Iterator<Map.Entry<LivingEntity, double[]>> it = POINT.entrySet().iterator(); it.hasNext(); ) {
            var en = it.next();
            it.remove();
            if (en.getKey().level() == level) addDose(level, en.getKey(), en.getValue()[0] * hoursPerSecond);
        }
        for (Iterator<LivingEntity> it = DOOMED.keySet().iterator(); it.hasNext(); ) {
            LivingEntity e = it.next();
            if (e.isRemoved() || !e.isAlive()) {
                it.remove();
                continue;
            }
            if (e.level() == level && !(e instanceof Player)) sickness(level, e, now);
        }
    }

    /**
     * Breathed-in dose as a fraction of the dose rate in the open: the dust is in the air while it is
     * coming down and for a few hours after, then it has settled and is mostly on the ground.
     */
    static double inhaled(ServerLevel level, Vec3 at, long now) {
        double air = 0;
        for (Blast b : BlastManager.blasts(level)) {
            double hours = (now - b.t0) / Radiation.TICKS_PER_HOUR;
            if (hours > 72) continue;
            air = Math.max(air, Math.exp(-hours / 8.0));
        }
        return 0.12 * air;
    }

    /**
     * How much of the outside dust gets into the air someone breathes: all of it in the open, some
     * under a roof (it blows in through every gap), almost none in a room breathing through a wet
     * filter (a wet sponge in the vent) the way fallout shelters were meant to.
     */
    static double airFilter(ServerLevel level, net.minecraft.core.BlockPos at, Vec3 eye, boolean lookForFilter) {
        boolean roofed = false;
        for (int dy = 1; dy <= 24 && !roofed; dy++) {
            if (level.getBlockState(at.above(dy + 1)).canOcclude()) roofed = true;
        }
        if (!roofed) return 1;
        if (lookForFilter) {
            net.minecraft.core.BlockPos.MutableBlockPos q = new net.minecraft.core.BlockPos.MutableBlockPos();
            for (int dx = -6; dx <= 6; dx++)
                for (int dy = -3; dy <= 8; dy++)
                    for (int dz = -6; dz <= 6; dz++)
                        if (level.getBlockState(q.set(at.getX() + dx, at.getY() + dy, at.getZ() + dz)).is(net.minecraft.world.level.block.Blocks.WET_SPONGE)) return 0.03;
        }
        return 0.35;
    }

    // ---- acute radiation syndrome --------------------------------------------------------------------

    /**
     * The course of the illness: within hours, nausea and vomiting (sooner and worse for a bigger
     * dose); then a latent spell of feeling better; then the bone marrow and gut fail: weakness,
     * fatigue, and for a lethal dose, death after days to weeks. Above about 30 Sv the nervous system
     * goes at once: collapse within the hour and death in a day or two.
     */
    static void sickness(ServerLevel level, LivingEntity e, long now) {
        CompoundTag t = e.getPersistentData();
        double d = t.getDoubleOr(DOSE, 0);
        if (d < 0.5 || immune(e)) return;
        double h = (now - t.getLongOr(T0, now)) / Radiation.TICKS_PER_HOUR;
        boolean dies = Radiation.lethal(d, t.getDoubleOr(LUCK, 0.5));
        double deathH = Radiation.daysToDeath(d) * 24;
        if (dies && h >= deathH) {
            e.hurtServer(level, Damage.source(level, Damage.RADIATION, null), Float.MAX_VALUE);
            DOOMED.remove(e);
            return;
        }
        double onset = Radiation.nauseaOnset(d), lasts = Radiation.nauseaLasts(d);
        double manifest = onset + lasts + Radiation.latentDays(d) * 24;
        double recovered = manifest + Radiation.illnessDays(d) * 24;
        boolean player = e instanceof Player;
        if (d >= 30) {
            // the central nervous system: disorientation and collapse
            effect(e, MobEffects.SLOWNESS, 2);
            effect(e, MobEffects.WEAKNESS, 2);
            effect(e, MobEffects.MINING_FATIGUE, 2);
            if (player) effect(e, MobEffects.NAUSEA, 0);
            return;
        }
        if (h >= onset && h < onset + lasts && player) {
            // waves of nausea and vomiting
            double chance = Math.min(0.6, 0.04 * d);
            if (e.getRandom().nextDouble() < chance) {
                e.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 200, 0, true, false, true));
                e.addEffect(new MobEffectInstance(MobEffects.HUNGER, 200, d > 4 ? 2 : 0, true, false, true));
            }
        }
        if (h >= manifest && (dies || h < recovered)) {
            // the blood count falls: weak, tired, slow to heal
            int amp = d >= 6 ? 1 : 0;
            effect(e, MobEffects.WEAKNESS, amp);
            if (d >= 2) effect(e, MobEffects.MINING_FATIGUE, amp);
            if (d >= 4) effect(e, MobEffects.SLOWNESS, 0);
            if (player && d >= 2) effect(e, MobEffects.HUNGER, d >= 6 ? 1 : 0);
            // the gut lining goes at high doses
            if (d >= 6 && e.getRandom().nextInt(60) == 0) e.hurtServer(level, Damage.source(level, Damage.RADIATION, null), 1F);
        }
    }

    private static void effect(LivingEntity e, Holder<MobEffect> what, int amp) {
        e.addEffect(new MobEffectInstance(what, 60, amp, true, false, true));
    }
}
