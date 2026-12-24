package com.harold.groundzero.blast;

/**
 * The mushroom cloud as a buoyant thermal (Morton, Taylor &amp; Turner 1956). The fireball's leftover
 * heat makes it a bubble of air much lighter than its surroundings. It rises; it mixes in the cold
 * air around it (entrainment), which slows it and makes it swell; it expands as the air thins
 * with height; the atmosphere's stratification (gentle in the troposphere, stiff above the
 * tropopause at 11 km) eats its buoyancy, until it overshoots, falls back a little and settles
 * at the level where it is no longer lighter than the air, then spreads out sideways as the cap.
 *
 * A hot, light cloud entrains less air than a cool one (Ricou &amp; Spalding), and large fireballs
 * rise as one coherent vortex ring that mixes proportionally less. The simulated top is finally
 * pinned to the measured stabilised cloud tops (Glasstone &amp; Dolan, fig. 2.16, and Tsar Bomba's
 * 64 km), so the motion is physical and the end height matches what was seen.
 */
public final class CloudPhysics {
    private static final double G = 9.81, RHO0 = 1.225, CP = 1005, T0 = 288.15, SCALE_HEIGHT = 8500;
    /** how much of the yield is still heat in the cloud once the flash has gone */
    private static final double HEAT = 0.45;
    public static final double DT = 0.5;

    /** height of the cap's centre, its radius and rise speed, every DT seconds */
    public final double[] z, r, w;
    /** seconds at which the cloud stopped rising */
    public final double peakTime;
    /** height scale applied to match observed tops */
    public final double scale;
    public final double startHeight;

    // measured stabilised cloud tops: yield (kt) -> km
    private static final double[] TOP_KT = {0.01, 1, 10, 20, 100, 1000, 10000, 50000};
    private static final double[] TOP_KM = {1.2, 4, 9, 11, 15, 22, 35, 64};

    public static double observedTop(double kt) {
        if (kt <= TOP_KT[0]) return TOP_KM[0] * 1000;
        for (int i = 1; i < TOP_KT.length; i++) {
            if (kt <= TOP_KT[i]) {
                double f = Math.log(kt / TOP_KT[i - 1]) / Math.log(TOP_KT[i] / TOP_KT[i - 1]);
                return Math.exp(Math.log(TOP_KM[i - 1]) + f * (Math.log(TOP_KM[i]) - Math.log(TOP_KM[i - 1]))) * 1000;
            }
        }
        return TOP_KM[TOP_KM.length - 1] * 1000 * Math.pow(kt / TOP_KT[TOP_KT.length - 1], 0.2);
    }

    /** Brunt-Vaisala frequency squared: standard lapse rate below 11 km, isothermal above. */
    private static double n2(double zAboveGround, double groundAltitude) {
        return zAboveGround + groundAltitude < 11000 ? 1.11e-4 : 4.4e-4;
    }

    public CloudPhysics(double kt, double burstHeight, double seconds) {
        int n = (int) Math.ceil(seconds / DT) + 1;
        z = new double[n];
        r = new double[n];
        w = new double[n];
        double rf = Physics.fireballRadius(kt);
        double alpha = Math.min(0.2, Math.max(0.005, 0.14 * Math.pow(kt / 15, -0.15)));
        double e = kt * 4.184e12 * HEAT;
        double height = Math.max(burstHeight, rf);
        double vol = 4.0 / 3 * Math.PI * rf * rf * rf;
        double buoy = G * e / (RHO0 * CP * T0); // V g'
        double mom = 0; // (1 + k) V w
        double k = 0.5; // added mass of a sphere
        double peak = -1, zmax = 0;
        startHeight = height;
        double zz = height;
        for (int i = 0; i < n; i++) {
            double rad = Math.cbrt(3 * vol / (4 * Math.PI));
            double vel = mom / ((1 + k) * vol);
            z[i] = zz;
            r[i] = rad;
            w[i] = vel;
            double gp = Math.min(buoy / vol, 0.95 * G);
            double a = alpha * Math.sqrt(Math.max(1 - gp / G, 0.01));
            double dVol = 4 * Math.PI * rad * rad * a * Math.abs(vel) + vol * vel / SCALE_HEIGHT;
            mom += gp * vol * DT;
            buoy += (-vol * vel * n2(zz, 0) + buoy * vel / SCALE_HEIGHT) * DT;
            vol = Math.max(vol + dVol * DT, 1);
            zz = Math.max(zz + vel * DT, height * 0.5);
            if (zz > zmax) zmax = zz;
            else if (peak < 0 && vel < 0) peak = i * DT;
            // once it has settled, it stays at its level and only spreads
            if (peak > 0 && i * DT > peak + 240) {
                mom = 0;
                buoy = 0;
            }
        }
        peakTime = peak < 0 ? seconds : peak;
        // the top of the cloud is the centre plus its radius; pin that to what was observed
        double modelTop = zmax + r[Math.min(n - 1, (int) (peakTime / DT))];
        scale = observedTop(kt) / Math.max(modelTop, 1);
    }

    private int idx(double t) {
        return (int) Math.max(0, Math.min(z.length - 1, t / DT));
    }

    private double lerp(double[] a, double t) {
        double f = t / DT;
        int i = (int) Math.max(0, Math.min(a.length - 2, Math.floor(f)));
        double u = Math.max(0, Math.min(1, f - i));
        return a[i] + (a[i + 1] - a[i]) * u;
    }

    /** Height of the cap's centre above the ground at {@code t} seconds. */
    public double height(double t) {
        double h0 = startHeight;
        double raw = lerp(z, t);
        if (t > peakTime) {
            // after the overshoot it settles a little below its highest point and stays there
            double top = lerp(z, peakTime), settle = top - (top - h0) * 0.08;
            raw = settle + (raw - settle) * Math.exp(-(t - peakTime) / 90.0);
        }
        return h0 + (raw - h0) * scale;
    }

    /** Radius of the rising bubble (the cap's thickness). */
    public double radius(double t) {
        return lerp(r, t) * Math.sqrt(scale);
    }

    /** Rise speed, m/s. */
    public double speed(double t) {
        return lerp(w, t) * scale;
    }

    /** Sideways spreading of the cap once it has stopped rising, as a factor on its radius. */
    public double spread(double t) {
        if (t <= peakTime) return 1;
        double s = t - peakTime;
        return 1 + 1.6 * (1 - Math.exp(-s / 900.0)) + s / 3600.0;
    }
}
