package com.harold.groundzero.blast;

/**
 * Weapons-effects maths, fitted to the scaling laws in Glasstone &amp; Dolan, "The Effects of
 * Nuclear Weapons" (1977). Distances are in metres (= blocks), yields in kilotons, pressures in
 * psi over ambient, thermal fluence in cal/cm².
 */
public final class Physics {
    private Physics() {
    }

    /** sea-level air pressure, psi */
    public static final double P0 = 14.7;
    /** speed of sound, m/s */
    public static final double C0 = 340.0;

    /** Fireball radius at its largest. 15 kt -> ~200 m, 1 Mt -> ~1 km, 50 Mt -> ~5 km. */
    public static double fireballRadius(double kt) {
        return 66.0 * Math.pow(kt, 0.4);
    }

    /** Seconds the fireball takes to reach full size. */
    public static double fireballGrowth(double kt) {
        return 0.25 * Math.pow(kt, 0.33);
    }

    /** Time of the thermal pulse's peak, seconds. */
    public static double thermalPeak(double kt) {
        return 0.0417 * Math.pow(kt, 0.44);
    }

    // scaled distance (m / kt^1/3) -> peak overpressure (psi), for a near-optimum height of burst
    private static final double[] Z = {20, 50, 120, 240, 520, 900, 1450, 2600, 5500, 12000, 30000};
    private static final double[] PSI = {20000, 1000, 100, 20, 5, 2, 1, 0.5, 0.2, 0.08, 0.02};

    /** Peak overpressure at slant range {@code r} metres. */
    public static double overpressure(double kt, double r) {
        double z = Math.max(r, 1) / Math.cbrt(kt);
        if (z <= Z[0]) return PSI[0];
        for (int i = 1; i < Z.length; i++) {
            if (z <= Z[i]) {
                double t = Math.log(z / Z[i - 1]) / Math.log(Z[i] / Z[i - 1]);
                return Math.exp(Math.log(PSI[i - 1]) + t * (Math.log(PSI[i]) - Math.log(PSI[i - 1])));
            }
        }
        return PSI[PSI.length - 1] * Math.pow(Z[Z.length - 1] / z, 1.3);
    }

    /** Slant range at which the overpressure falls to {@code psi}. */
    public static double rangeForPressure(double kt, double psi) {
        double lo = 1, hi = 4e6;
        for (int i = 0; i < 60; i++) {
            double mid = Math.sqrt(lo * hi);
            if (overpressure(kt, mid) > psi) lo = mid;
            else hi = mid;
        }
        return lo;
    }

    /** Peak wind speed behind the shock front, m/s (Rankine-Hugoniot). 5 psi -> ~70 m/s. */
    public static double windSpeed(double psi) {
        return 5 * psi / (7 * P0) * C0 / Math.sqrt(1 + 6 * psi / (7 * P0));
    }

    /** Shock front speed at the given overpressure, m/s. */
    public static double shockSpeed(double psi) {
        return C0 * Math.sqrt(1 + 6 * psi / (7 * P0));
    }

    /**
     * Thermal fluence at slant range {@code r} (cal/cm²): 35% of the yield leaves as heat, spread
     * over a sphere, dimmed by the air (visibility about 20 km). 15 kt at 1 km -> ~30 cal/cm².
     */
    public static double fluence(double kt, double r) {
        double rr = Math.max(r, 1);
        return 2.785e6 * kt / (rr * rr) * Math.exp(-rr / 20000.0);
    }

    /** Slant range at which fluence falls to {@code q} cal/cm². */
    public static double rangeForFluence(double kt, double q) {
        double lo = 1, hi = 4e6;
        for (int i = 0; i < 60; i++) {
            double mid = Math.sqrt(lo * hi);
            if (fluence(kt, mid) > q) lo = mid;
            else hi = mid;
        }
        return lo;
    }

    /** Apparent crater radius for a burst touching the ground (dry soil). 15 kt -> ~85 m. */
    public static double craterRadius(double kt, double burstHeight) {
        double rf = fireballRadius(kt);
        if (burstHeight >= rf * 0.8) return 0; // fireball never touched the ground: no crater
        double full = 38.0 * Math.pow(kt, 0.3);
        // a burst partly above ground digs a smaller crater
        double f = 1 - burstHeight / (rf * 0.8);
        return full * f * f;
    }

    /** Crater depth. */
    public static double craterDepth(double radius) {
        // small craters are bowls about a quarter as deep as they are wide in radius; big ones slump into
        // wide shallow pans (Ivy Mike: ~950 m radius, 50 m deep; Castle Bravo: ~1 km, 76 m)
        return Math.min(radius * 0.28, 25 + radius * 0.04);
    }

    /** Height the mushroom cloud's top settles at, metres. 15 kt -> ~7.5 km, 1 Mt -> ~19 km, 50 Mt -> ~48 km. */
    public static double cloudTop(double kt) {
        return 4000.0 * Math.pow(kt, 0.23);
    }

    /** Final radius of the mushroom cap, metres. */
    public static double capRadius(double kt) {
        return 0.3 * cloudTop(kt) * Math.pow(kt, 0.1);
    }

    /** Seconds for the cloud to reach its top. */
    public static double cloudRiseTime(double kt) {
        return 240 + 60 * Math.log10(Math.max(kt, 0.01));
    }

    /**
     * Seconds the shock takes to travel {@code r} metres of slant range. Integrated from the
     * shock speed, which is far above the speed of sound close in and settles to it far out.
     */
    public static double arrivalTime(double kt, double r) {
        double rf = fireballRadius(kt) * 0.3;
        if (r <= rf) return r / shockSpeed(overpressure(kt, rf)) ;
        double t = rf / shockSpeed(overpressure(kt, rf));
        int steps = 64;
        double ratio = Math.pow(r / rf, 1.0 / steps), x = rf;
        for (int i = 0; i < steps; i++) {
            double nx = x * ratio, mid = Math.sqrt(x * nx);
            t += (nx - x) / shockSpeed(overpressure(kt, mid));
            x = nx;
        }
        return t;
    }

    /** All the distances that matter for one burst, worked out once. */
    public record Radii(double kt, double burstHeight, double fireball, double crater, double psi20, double psi5,
                        double psi2, double psi1, double psiHalf, double ignite, double scorch, double burns,
                        double cloudTop, double cap) {
        public static Radii of(double kt, double h) {
            return new Radii(kt, h, fireballRadius(kt), craterRadius(kt, h), ground(h, rangeForPressure(kt, 20)),
                    ground(h, rangeForPressure(kt, 5)), ground(h, rangeForPressure(kt, 2)), ground(h, rangeForPressure(kt, 1)),
                    ground(h, rangeForPressure(kt, 0.5)), ground(h, rangeForFluence(kt, 10)), ground(h, rangeForFluence(kt, 25)),
                    ground(h, rangeForFluence(kt, 6)), Physics.cloudTop(kt), Physics.capRadius(kt));
        }

        /** How far out anything at all happens to blocks (broken windows), metres from ground zero. */
        public double reach() {
            return Math.max(psiHalf, burns);
        }

        private static double ground(double h, double slant) {
            return slant > h ? Math.sqrt(slant * slant - h * h) : 0;
        }
    }
}
