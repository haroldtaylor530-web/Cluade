package com.harold.groundzero.power;

import java.util.List;

/**
 * The physics of one reactor core, the same on both game versions. It is a point-kinetics model:
 * one neutron population for the whole core, with the reactivity built up from what the core is
 * made of and what state it is in.
 * <ul>
 * <li>Fuel: enriched (LEU) fuel goes critical with ordinary water around it, as in a pressurised
 * water reactor. Natural uranium only goes critical with graphite (Chicago Pile 1, the Hanford piles
 * that made the plutonium for Fat Man); light water absorbs too many neutrons for it.</li>
 * <li>Size: a small core leaks neutrons out of its sides; it needs enough channels to go critical
 * (about 7 of LEU, 25 of natural uranium in graphite).</li>
 * <li>Control rods take reactivity away in proportion to how far they are in.</li>
 * <li>Temperature: hotter fuel and water take reactivity away (the self-limiting feedback of a water
 * reactor) except in a graphite core cooled by water, where boiling water absorbs fewer neutrons and
 * adds reactivity: the positive void coefficient that destroyed Chernobyl 4.</li>
 * <li>Xenon-135 builds up from iodine after the power is cut and holds the core down for hours (the
 * "iodine pit" the Chernobyl crew fought).</li>
 * <li>Decay heat: a few percent of full power keeps coming after shutdown and falls off over hours.
 * Lose the cooling and that alone melts the core, as at Fukushima.</li>
 * </ul>
 * Time is in seconds of game time; the chemistry of xenon and decay heat runs on game hours.
 */
public final class Reactor {
    /** delayed neutron fraction of U-235: above this much reactivity the core is prompt critical */
    public static final double BETA = 0.0065;
    /** thermal power of one channel at full power, MW */
    public static final double CHANNEL_MW = 30;
    /** water temperature coming in, kelvin */
    public static final double INLET_K = 560;
    /** fuel damage starts, kelvin (cladding fails); meltdown (uranium oxide melts) */
    public static final double DAMAGE_K = 1500, MELT_K = 2800;

    public enum Fuel { NONE, NATURAL, LEU }

    /** One fuel channel as the core sees it. */
    public record Channel(Fuel fuel, double burnup, int water, int graphite) {
    }

    // ---- state, saved with the world ----
    /** neutron population, as a fraction of full power */
    public double n = 1e-8;
    /** average fuel and coolant temperature, kelvin */
    public double temp = 300;
    /** iodine-135 and xenon-135, in units of their full-power equilibrium */
    public double iodine, xenon;
    /** fast and slow parts of the decay heat, MW */
    public double decayFast, decaySlow;
    /** reactivity last step, and whether the core has already been destroyed */
    public double rho;
    public boolean melted, scram;
    /** where the rods actually are (summed insertion); the drives move them at a limited speed */
    public double rodsActual = -1;
    /** electrical output last step, MW */
    public double electric;

    // ---- what happened this step ----
    public boolean meltdownNow, explosionNow;

    /** k-infinity of one channel's surroundings: what its fuel does with its moderator. */
    static double kChannel(Channel c) {
        if (c.fuel == Fuel.NONE) return 0;
        double k;
        if (c.graphite >= 2) k = c.fuel == Fuel.LEU ? 1.34 : 1.085;
        else if (c.water >= 2) k = c.fuel == Fuel.LEU ? 1.30 : 0.88;
        else if (c.water + c.graphite >= 1) k = c.fuel == Fuel.LEU ? 1.05 : 0.70;
        else k = 0.45; // no moderator: fast neutrons, nothing much happens
        // fission products eat neutrons as the fuel burns
        return k - 0.28 * Math.min(1, c.burnup);
    }

    /**
     * One step. {@code rods} is the summed insertion of all control rods (1 each when fully in);
     * {@code waterCooling} the fraction of channels with water round them to take heat away;
     * {@code turbine} whether a turbine is taking the steam. Returns per-channel power, MW.
     */
    public double[] step(List<Channel> channels, double rods, double waterCooling, boolean turbine, double dt) {
        meltdownNow = false;
        explosionNow = false;
        int count = 0;
        double kSum = 0, graphiteShare = 0;
        for (Channel c : channels) {
            if (c.fuel == Fuel.NONE) continue;
            count++;
            kSum += kChannel(c);
            if (c.graphite >= 2) graphiteShare++;
        }
        double[] perChannel = new double[channels.size()];
        if (count == 0 || melted) {
            n = Math.max(1e-10, n * Math.exp(-dt / 5));
            heat(0, count, waterCooling, turbine, dt);
            return perChannel;
        }
        graphiteShare /= count;
        double kInf = kSum / count;
        // leakage out of a small core
        double leak = 1 / (1 + count / 2.0);
        double k = kInf * (1 - leak);
        // control rods: each fully inserted rod is worth about 0.15 spread over a pair of channels
        double rodWorth = (scram ? Math.max(rods, count * 0.6) : rods) * 0.15 / Math.max(1, count / 2.0);
        k -= rodWorth;
        // temperature feedback: negative in water, positive (void) where graphite meets boiling water
        double dT = temp - 300;
        k -= 2.2e-5 * dT;
        if (graphiteShare > 0.5 && waterCooling > 0 && temp > 573) k += 6e-5 * (temp - 573) * graphiteShare;
        // xenon poisoning: about 3% at equilibrium, more in the pit after a shutdown
        k -= 0.028 * xenon;
        rho = (k - 1) / Math.max(k, 0.01);
        // point kinetics with one delayed group: below prompt critical the power changes on the
        // delayed neutrons' timescale (seconds to minutes); at prompt critical in milliseconds
        double period;
        if (rho >= BETA) period = 0.0005 / (rho - BETA + 1e-4);
        else if (rho > 0) period = (BETA - rho) / (0.08 * rho);
        else if (rho < 0) period = -Math.max(80 * (BETA - rho) / -rho / 10, 1.5);
        else period = Double.POSITIVE_INFINITY;
        double grow = Double.isInfinite(period) ? 0 : dt / period;
        if (rho < -BETA) grow = Math.max(grow, -dt / 1.2); // the prompt drop after a scram
        n = n * Math.exp(Math.max(-30, Math.min(grow, 30)));
        n = Math.max(n, 1e-10 + 1e-9 * count); // spontaneous fission keeps a few neutrons about
        double power = n * CHANNEL_MW * count; // MW thermal
        if (n > 50) explosionNow = true; // a prompt-critical excursion: the fuel flashes the water to steam
        // share the power out by how hard each channel's surroundings drive it
        for (int i = 0; i < channels.size(); i++) {
            Channel c = channels.get(i);
            if (c.fuel == Fuel.NONE) continue;
            perChannel[i] = power * kChannel(c) / kSum;
        }
        // iodine and xenon (half-lives 6.6 h and 9.1 h); full power burns xenon away as fast as it forms
        double hours = dt / 50.0; // a game hour is 1000 ticks
        double p = Math.min(n, 3);
        iodine += (p - iodine) * (1 - Math.exp(-hours / 9.5));
        double xeEq = p > 0.01 ? 1 : 0;
        double burnOff = p * 2.0;
        xenon += hours * (0.105 * iodine + 0.05 * p - (0.076 + burnOff) * xenon) * 9.5;
        xenon = Math.max(0, Math.min(xenon, 3 + xeEq));
        heat(power, count, waterCooling, turbine, dt);
        return perChannel;
    }

    private void heat(double power, int count, double waterCooling, boolean turbine, double dt) {
        // decay heat follows the power: about 4.5% that dies away in a minute, 2.5% that lasts for
        // many hours. Cut the cooling and that alone melts the core within a quarter of an hour
        double hours = dt / 50.0;
        decayFast += (0.045 * power - decayFast) * (1 - Math.exp(-dt / 30));
        decaySlow += (0.025 * power - decaySlow) * (1 - Math.exp(-hours / 40));
        double heat = power + decayFast + decaySlow;
        int size = Math.max(count, 1);
        // the coolant carries heat away in proportion to how hot the core is above the inlet water
        // (at full power and full cooling the core sits near 590 K, as a water reactor does); a
        // little always leaks to the air. Solved exactly over the step so it never overshoots.
        double h = (temp > INLET_K ? (CHANNEL_MW / 30.0) * size * waterCooling : 0), a = 0.00005 * size;
        double capacity = 0.4 * size; // MJ per kelvin
        double big = h + a;
        double eq = (heat + h * INLET_K + a * 300) / big;
        double before = temp;
        temp = eq + (temp - eq) * Math.exp(-big * dt / capacity);
        if (before > INLET_K && temp < INLET_K && h > 0) temp = Math.max(temp, INLET_K - 1);
        temp = Math.max(300, temp);
        double removed = h * Math.max(0, temp - INLET_K);
        // steam to the turbine: a third of the heat becomes electricity (water reactors run at ~33%)
        electric = turbine && temp > 450 ? 0.33 * removed : 0;
        if (!melted && temp > MELT_K) {
            melted = true;
            meltdownNow = true;
        }
    }

    // ---- saving: a short line of numbers, the same on both versions ----
    public String save() {
        return n + ";" + temp + ";" + iodine + ";" + xenon + ";" + decayFast + ";" + decaySlow + ";" + (melted ? 1 : 0) + ";" + (scram ? 1 : 0) + ";" + rodsActual;
    }

    public static Reactor load(String s) {
        Reactor r = new Reactor();
        if (s == null || s.isEmpty()) return r;
        String[] p = s.split(";");
        try {
            r.n = Double.parseDouble(p[0]);
            r.temp = Double.parseDouble(p[1]);
            r.iodine = Double.parseDouble(p[2]);
            r.xenon = Double.parseDouble(p[3]);
            r.decayFast = Double.parseDouble(p[4]);
            r.decaySlow = Double.parseDouble(p[5]);
            r.melted = p[6].equals("1");
            r.scram = p[7].equals("1");
            if (p.length > 8) r.rodsActual = Double.parseDouble(p[8]);
        } catch (RuntimeException e) {
            // an older or damaged record: start cold
        }
        return r;
    }

    /** How long a channel of fuel lasts at full power, seconds of game time (two game days for LEU). */
    public static double lifetime(Fuel f) {
        return f == Fuel.LEU ? 2 * 24 * 50 : 12 * 50;
    }

    /** Fuel taken out below this burnup still has weapons-grade plutonium in it (little Pu-240 yet). */
    public static final double LOW_BURNUP = 0.06;
}
