package com.harold.groundzero.blast;

/**
 * Ionising radiation: the burst of neutrons and gamma rays at detonation, local fallout from bursts
 * that touch the ground, criticality excursions, what a dose does to a body, and how the instruments
 * of the time respond. Doses are in sieverts (whole body), dose rates in sieverts per hour.
 *
 * Sources: Glasstone and Dolan, The Effects of Nuclear Weapons (1977), ch. 8 (initial radiation),
 * ch. 9 (fallout: the 7:10 rule, t^-1.2 decay, contour sizes), ch. 12 (acute radiation syndrome);
 * the 1945/46 Los Alamos criticality accidents (LA-13638); US civil-defence meters CD V-700, CD V-715,
 * CD V-742.
 *
 * Time on the body and on fallout runs on the game's clock: one Minecraft day is one day.
 */
public final class Radiation {
    private Radiation() {
    }

    /** game ticks in an hour of the Minecraft day */
    public static final double TICKS_PER_HOUR = 1000;
    /** natural background, Sv/h (about 0.1 uSv/h) */
    public static final double BACKGROUND = 1e-7;
    /** 1 roentgen of gamma in air is close to 0.01 Sv to a person */
    public static final double SV_PER_R = 0.01;

    // ---- initial radiation -----------------------------------------------------------------------

    /**
     * Neutron plus gamma dose in the open at {@code slant} metres from a {@code kt} burst. Falls off
     * as 1/r^2 with absorption in air; calibrated to Hiroshima (about 4 Gy at 1.3 km slant, the
     * edge of the 50% lethal zone) and to Glasstone's figures for larger yields, where the
     * fireball's rising low-density wake lets the gamma rays carry further.
     */
    public static double prompt(double kt, double slant) {
        double r = Math.max(slant, 20);
        double lambda = 330 + (kt > 100 ? 70 * Math.log10(kt / 100) : 0);
        return 2.31e7 * kt * Math.exp(-r / lambda) / (r * r);
    }

    /** Slant range (m) out to which the initial radiation in the open still gives {@code sv}. */
    public static double promptRange(double kt, double sv) {
        double lo = 20, hi = 50000;
        if (prompt(kt, lo) < sv) return 0;
        for (int i = 0; i < 48; i++) {
            double mid = (lo + hi) / 2;
            if (prompt(kt, mid) > sv) lo = mid;
            else hi = mid;
        }
        return lo;
    }

    // ---- fallout ---------------------------------------------------------------------------------

    /** How much of a burst's debris comes down locally: all of it at the surface, none once the fireball stays clear of the ground. */
    public static double groundFactor(double height, double fireballRadius) {
        if (fireballRadius <= 0) return 0;
        double s = height / fireballRadius;
        if (s <= 0.3) return 1;
        if (s >= 1) return 0;
        return (1 - s) / 0.7;
    }

    /** Mean wind carrying the cloud, m/s (Glasstone's examples use 15 mph). */
    public static final double WIND = 7;

    /**
     * Fallout dose rate (Sv/h) in the open, {@code hours} after the burst, at {@code down} metres
     * downwind and {@code cross} metres across the wind from ground zero. The plume is Glasstone's
     * idealised pattern: the H+1 reference rate falls with distance along the hot line as x^-2.24,
     * the contours grow with the fission yield, and every rate then decays as t^-1.2. Nothing has
     * landed at a point before the cloud can get there on the wind.
     */
    public static double fallout(double kt, double fission, double ground, double down, double cross, double hours) {
        return fallout(kt, fission, ground, down, cross, hours, WIND);
    }

    /** As above, with the cloud carried on a wind of {@code wind} m/s. */
    public static double fallout(double kt, double fission, double ground, double down, double cross, double hours, double wind) {
        if (ground <= 0 || fission <= 0) return 0;
        double wf = kt * fission / 1000; // fission megatons
        if (wf <= 0) return 0;
        double distance = Math.sqrt(down * down + cross * cross);
        double arrive = Math.max(down, 0) / Math.max(wind, 1) / 3600 + 0.05; // hours
        if (hours < arrive * 0.6) return 0;
        double build = Math.min(1, (hours - arrive * 0.6) / (arrive * 0.4 + 0.05));
        // close in: the heavy debris ringing the crater, all round it
        double maxR = 5000 * Math.pow(kt / 1000, 0.3);
        double ring = 1500 * Math.pow(wf, 0.33);
        double near = maxR * Math.exp(-Math.pow(distance / ring, 2));
        // the plume downwind
        double plume = 0;
        if (down > 0) {
            double x3000 = 35000 * Math.pow(wf, 0.45); // where the hot line reads 3000 R/h at H+1
            double hot = Math.min(maxR, 3000 * Math.pow(x3000 / Math.max(down, 200), 2.24));
            double sigma = 0.08 * down + 300 * Math.pow(wf, 0.33);
            plume = hot * Math.exp(-cross * cross / (2 * sigma * sigma));
        }
        double h1 = Math.max(near, plume) * ground; // R/h at H+1
        double decay = Math.pow(Math.max(hours, 0.05), -1.2);
        return h1 * decay * build * SV_PER_R;
    }

    // ---- criticality -----------------------------------------------------------------------------

    /**
     * The demon core going prompt critical (Slotin, 21 May 1946): about 3e15 fissions in a blue
     * flash. Slotin, leaning over it, took about 21 Sv; Graves, behind him, about 2 Sv. Dose in Sv
     * at {@code r} metres from the core.
     */
    public static double excursion(double r) {
        double d = Math.max(r, 0.3);
        return 4.0 / (d * d);
    }

    /**
     * Left closed, the assembly heats, swells a little and sits near critical, still pouring out
     * neutrons and gamma rays (Daghlian, 21 August 1945, until he pulled the reflector apart).
     * Dose rate in Sv/h at {@code r} metres.
     */
    public static double sustained(double r) {
        double d = Math.max(r, 0.3);
        return 50.0 / (d * d);
    }

    // ---- shielding -------------------------------------------------------------------------------

    /**
     * Fraction of gamma/neutron radiation that gets through one metre (one block) of a material,
     * from half-value layers: concrete or stone about 6 cm for fallout gamma (much more for prompt
     * radiation, which is harder), earth 9 cm, water 18 cm, wood 22 cm.
     */
    public static double transmission(String material, boolean prompt) {
        return switch (material) {
            case "stone" -> prompt ? 0.02 : 0.002;
            case "earth" -> prompt ? 0.04 : 0.006;
            case "metal" -> prompt ? 0.01 : 0.001;
            case "plate" -> prompt ? 0.15 : 0.01; // an iron door or hatch: a thick steel plate
            case "water" -> prompt ? 0.05 : 0.02;
            case "wood" -> prompt ? 0.35 : 0.05;
            case "glass" -> prompt ? 0.3 : 0.08;
            case "leaves" -> prompt ? 0.9 : 0.8;
            default -> 1;
        };
    }

    // ---- the body --------------------------------------------------------------------------------

    /** LD50/60 without treatment, Sv */
    public static final double LD50 = 4.5;

    /** Whether a dose kills: a probit around the LD50, decided by {@code u} in [0,1) drawn once per person. */
    public static boolean lethal(double dose, double u) {
        if (dose < 2) return false;
        if (dose >= 8) return true;
        double z = (dose - LD50) / 1.0;
        return u < cdf(z);
    }

    /** Days from exposure to death for a lethal dose (Daghlian 5.1 Sv: 25 days; Slotin 21 Sv: 9; Kelley ~45 Sv: 1.5). */
    public static double daysToDeath(double dose) {
        return Math.max(1.2, 120 / Math.pow(dose, 0.95));
    }

    /** Hours until the first vomiting: under an hour for lethal doses, most of a day for a mild one. */
    public static double nauseaOnset(double dose) {
        return Math.min(12, 4 / Math.max(dose, 0.3));
    }

    /** Hours the first wave of sickness lasts. */
    public static double nauseaLasts(double dose) {
        return Math.min(48, 6 + 4 * dose);
    }

    /** Days of the latent period, when the patient feels better (shorter the higher the dose). */
    public static double latentDays(double dose) {
        if (dose >= 30) return 0;
        return Math.max(0.3, 21 / Math.max(dose, 1) - 1);
    }

    /** Days a survivor stays ill before recovering. */
    public static double illnessDays(double dose) {
        return 4 + 4 * dose;
    }

    private static double cdf(double z) {
        // Abramowitz and Stegun 7.1.26
        double t = 1 / (1 + 0.3275911 * Math.abs(z) / Math.sqrt(2));
        double y = 1 - (((((1.061405429 * t - 1.453152027) * t) + 1.421413741) * t - 0.284496736) * t + 0.254829592) * t * Math.exp(-z * z / 2);
        return z >= 0 ? (1 + y) / 2 : (1 - y) / 2;
    }

    // ---- instruments -----------------------------------------------------------------------------

    /**
     * CD V-700 Geiger counter. Its tube gives about 1200 counts a minute per mR/h; after each count
     * it is dead for a while, so in a strong field the counts pile up, the tube stays paralysed and
     * the reading falls back towards zero: the reason a Geiger counter is the wrong instrument in
     * heavy fallout. Returns the counts per second the tube actually gives in {@code svh}.
     */
    public static double geigerCps(double svh) {
        double mrh = svh / SV_PER_R * 1000;
        double n = mrh * 20; // true counts per second
        double tau = 25e-6;  // paralysable dead time, s
        return n * Math.exp(-n * tau);
    }

    /** What the CD V-700 needle shows, mR/h, from the counts it gets; full scale is 50 mR/h. */
    public static double geigerReading(double cps) {
        return cps / 20;
    }
}
