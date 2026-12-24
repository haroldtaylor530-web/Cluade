package com.harold.groundzero.weapon;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Every weapon in the mod, with its real dimensions and yields. One block is one metre, so the
 * models and the blast are both at true scale.
 *
 * @param id          registry name
 * @param name        display name
 * @param yields      selectable yields in kilotons (one entry for fixed-yield weapons; several
 *                    for "dial-a-yield" designs like the B61)
 * @param length      overall length in metres
 * @param diameter    body diameter in metres
 * @param kind        how it is delivered
 * @param burstHeight the fuze's default burst height above ground in metres (0 = contact)
 * @param parachute   whether it is parachute-retarded (falls slowly, gives the plane time to escape)
 * @param arming      what arming involves on the real weapon
 * @param fission     fraction of the yield from fission (drives the fallout ash)
 */
public record Weapon(String id, String name, double[] yields, double length, double diameter, Kind kind,
                     double burstHeight, boolean parachute, Arming arming, double fission, String blurb) {

    public enum Kind {
        /** free-fall or parachute bomb, dropped from height or set off where it lies */
        GRAVITY_BOMB,
        /** missile re-entry vehicle carrying a warhead */
        REENTRY_VEHICLE,
        /** artillery or recoilless-rifle shell */
        SHELL,
        /** man-portable demolition charge with a timer */
        DEMOLITION,
        /** a test device on a tower */
        DEVICE
    }

    /** What arming the weapon takes. */
    public enum Arming {
        /** Little Boy / Fat Man: swap the green safety plugs for red arming plugs */
        PLUGS,
        /** modern weapons: enter the Permissive Action Link code */
        PAL,
        /** shells: set the fuze, the round arms itself in flight */
        SHELL_FUZE,
        /** a mechanical timer */
        TIMER,
        /** a test device: wire it to the firing circuit */
        FIRING_CIRCUIT
    }

    public double defaultYield() {
        return yields[yields.length - 1];
    }

    public boolean dialAYield() {
        return yields.length > 1;
    }

    /** Mass in kilograms (shown on the tooltip). */
    public double mass() {
        return MASS.getOrDefault(id, 100.0);
    }

    private static final Map<String, Double> MASS = Map.ofEntries(
            Map.entry("little_boy", 4400.0), Map.entry("fat_man", 4670.0), Map.entry("gadget", 4000.0),
            Map.entry("mk17", 19000.0), Map.entry("tsar_bomba", 27000.0), Map.entry("b61", 320.0),
            Map.entry("b83", 1100.0), Map.entry("w76", 164.0), Map.entry("w88", 360.0), Map.entry("w87", 270.0),
            Map.entry("w9", 364.0), Map.entry("w48", 58.0), Map.entry("m388", 34.5), Map.entry("sadm", 68.0));

    public static final Map<String, Weapon> ALL = new LinkedHashMap<>();

    private static Weapon add(Weapon w) {
        ALL.put(w.id(), w);
        return w;
    }

    private static double[] y(double... kt) {
        return kt;
    }

    // ---- 1945 -------------------------------------------------------------------------------
    public static final Weapon GADGET = add(new Weapon("gadget", "The Gadget (Trinity)", y(25), 1.52, 1.52, Kind.DEVICE,
            0, false, Arming.FIRING_CIRCUIT, 1.0,
            "The first nuclear device, tested at Trinity on 16 July 1945 from a 30 m steel tower."));
    public static final Weapon LITTLE_BOY = add(new Weapon("little_boy", "Little Boy", y(15), 3.0, 0.71, Kind.GRAVITY_BOMB,
            580, false, Arming.PLUGS, 1.0,
            "Gun-type uranium bomb dropped on Hiroshima, 6 August 1945. Radar-fuzed to burst 580 m up."));
    public static final Weapon FAT_MAN = add(new Weapon("fat_man", "Fat Man", y(21), 3.25, 1.52, Kind.GRAVITY_BOMB,
            503, false, Arming.PLUGS, 1.0,
            "Implosion plutonium bomb dropped on Nagasaki, 9 August 1945. Burst 503 m up."));
    // ---- 1950s-60s thermonuclear ---------------------------------------------------------------
    public static final Weapon MK17 = add(new Weapon("mk17", "Mark 17", y(11000), 7.52, 1.56, Kind.GRAVITY_BOMB,
            0, true, Arming.PLUGS, 0.5,
            "The first US thermonuclear bomb to enter service (1954): 21 tonnes, about 11 megatons."));
    public static final Weapon TSAR_BOMBA = add(new Weapon("tsar_bomba", "Tsar Bomba (AN602)", y(50000), 8.0, 2.1, Kind.GRAVITY_BOMB,
            4000, true, Arming.PLUGS, 0.03,
            "The largest weapon ever detonated, 30 October 1961: 50 megatons, burst 4 km above Novaya Zemlya."));
    // ---- modern gravity bombs ----------------------------------------------------------------
    public static final Weapon B61 = add(new Weapon("b61", "B61", y(0.3, 1.5, 10, 45, 170, 340), 3.58, 0.34, Kind.GRAVITY_BOMB,
            0, true, Arming.PAL, 0.5,
            "Variable-yield tactical/strategic bomb: dial from 0.3 to 340 kilotons before release."));
    public static final Weapon B83 = add(new Weapon("b83", "B83", y(5, 20, 100, 500, 1200), 3.67, 0.46, Kind.GRAVITY_BOMB,
            0, true, Arming.PAL, 0.5,
            "The most powerful US weapon in service, up to 1.2 megatons. Parachute for laydown delivery."));
    // ---- missile warheads ---------------------------------------------------------------------
    public static final Weapon W76 = add(new Weapon("w76", "W76 (Mk4 re-entry vehicle)", y(100), 1.38, 0.53, Kind.REENTRY_VEHICLE,
            450, false, Arming.PAL, 0.5, "Trident II warhead in its Mk4 cone, 100 kilotons."));
    public static final Weapon W88 = add(new Weapon("w88", "W88 (Mk5 re-entry vehicle)", y(475), 1.75, 0.55, Kind.REENTRY_VEHICLE,
            700, false, Arming.PAL, 0.5, "Trident II's heavy warhead in its Mk5 cone, 475 kilotons."));
    public static final Weapon W87 = add(new Weapon("w87", "W87 (Mk21 re-entry vehicle)", y(300), 1.75, 0.55, Kind.REENTRY_VEHICLE,
            600, false, Arming.PAL, 0.5, "Minuteman III warhead in its Mk21 cone, 300 kilotons."));
    // ---- tactical -----------------------------------------------------------------------------
    public static final Weapon W9 = add(new Weapon("w9", "W9 280 mm shell", y(15), 1.38, 0.28, Kind.SHELL,
            150, false, Arming.SHELL_FUZE, 1.0, "Fired by the M65 Atomic Cannon in the Grable test, 1953: 15 kilotons."));
    public static final Weapon W48 = add(new Weapon("w48", "W48 155 mm shell", y(0.072), 0.846, 0.155, Kind.SHELL,
            0, false, Arming.SHELL_FUZE, 1.0, "The smallest US nuclear artillery shell, 72 tons."));
    public static final Weapon M388 = add(new Weapon("m388", "M388 Davy Crockett", y(0.02), 0.78, 0.28, Kind.SHELL,
            0, false, Arming.SHELL_FUZE, 1.0, "W54 round for the Davy Crockett recoilless rifle, 20 tons. The smallest nuke ever fielded."));
    public static final Weapon SADM = add(new Weapon("sadm", "SADM (W54 backpack)", y(0.01, 0.1, 1), 0.66, 0.40, Kind.DEMOLITION,
            0, false, Arming.TIMER, 1.0, "Special Atomic Demolition Munition: carried by one soldier, set on a timer."));

    public static final List<Weapon> LIST = List.copyOf(ALL.values());

    public static Weapon byId(String id) {
        return ALL.getOrDefault(id, LITTLE_BOY);
    }
}
