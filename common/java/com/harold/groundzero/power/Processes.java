package com.harold.groundzero.power;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * What each plant does, from ore to fuel and back to plutonium. The ratios follow the real ones:
 * eight batches of natural uranium give one of reactor fuel (4% U-235), and five of each grade
 * give one of the next (20%, then about 90%), the rest leaving as depleted uranium. Two hundred
 * batches of ore for one of weapons-grade uranium, which is why so few countries have it.
 */
public final class Processes {
    private Processes() {
    }

    public enum Kind {
        /** crushes and leaches ore into a concentrate: yellowcake (U3O8) */
        MILL,
        /** turns yellowcake into uranium hexafluoride gas, filled into cylinders; also makes heavy water and lithium deuteride */
        CONVERSION,
        /** gas centrifuges: a cascade of them enriches the U-235 */
        CENTRIFUGE,
        /** presses pellets and builds fuel assemblies; reduces enriched uranium to metal */
        FABRICATOR,
        /** dissolves irradiated fuel and separates out the plutonium */
        REPROCESSING
    }

    /** One batch: what goes in, what comes out, how long it takes, how big a centrifuge cascade it needs. */
    public record Recipe(Kind kind, Map<String, Integer> in, Map<String, Integer> out, double seconds, int minCascade) {
    }

    public static final List<Recipe> ALL = new ArrayList<>();

    private static void add(Kind k, Map<String, Integer> in, Map<String, Integer> out, double seconds, int cascade) {
        ALL.add(new Recipe(k, in, out, seconds, cascade));
    }

    static {
        // ore to concentrate
        add(Kind.MILL, Map.of("groundzero:raw_uranium", 1), Map.of("groundzero:yellowcake", 1), 8, 0);
        add(Kind.MILL, Map.of("groundzero:raw_lithium", 1), Map.of("groundzero:lithium", 1), 8, 0);
        // conversion to UF6, and the fusion fuel
        add(Kind.CONVERSION, Map.of("groundzero:yellowcake", 1, "groundzero:empty_cylinder", 1), Map.of("groundzero:uf6_natural", 1), 10, 0);
        add(Kind.CONVERSION, Map.of("minecraft:water_bucket", 8), Map.of("groundzero:heavy_water", 1, "minecraft:bucket", 8), 90, 0);
        add(Kind.CONVERSION, Map.of("groundzero:lithium", 1, "groundzero:heavy_water", 1), Map.of("groundzero:lithium_deuteride", 1), 30, 0);
        // enrichment: each step needs a longer cascade, as real plants do
        add(Kind.CENTRIFUGE, Map.of("groundzero:uf6_natural", 8), Map.of("groundzero:uf6_leu", 1, "groundzero:depleted_uranium", 7), 240, 4);
        add(Kind.CENTRIFUGE, Map.of("groundzero:uf6_leu", 5), Map.of("groundzero:uf6_haleu", 1, "groundzero:depleted_uranium", 4), 240, 8);
        add(Kind.CENTRIFUGE, Map.of("groundzero:uf6_haleu", 5), Map.of("groundzero:uf6_heu", 1, "groundzero:depleted_uranium", 4), 240, 16);
        // fuel and metal
        add(Kind.FABRICATOR, Map.of("groundzero:uf6_leu", 1), Map.of("groundzero:leu_fuel", 1, "groundzero:empty_cylinder", 1), 20, 0);
        add(Kind.FABRICATOR, Map.of("groundzero:yellowcake", 4), Map.of("groundzero:natural_fuel", 1), 20, 0);
        add(Kind.FABRICATOR, Map.of("groundzero:uf6_heu", 1), Map.of("groundzero:heu_ingot", 4, "groundzero:empty_cylinder", 1), 30, 0);
        // reprocessing: fuel taken out early (low burnup) gives weapons-grade plutonium; fuel run to
        // the end gives plutonium too full of Pu-240 to make a reliable bomb
        add(Kind.REPROCESSING, Map.of("groundzero:irradiated_fuel", 2),
                Map.of("groundzero:plutonium", 1, "groundzero:depleted_uranium", 1, "groundzero:nuclear_waste", 1), 60, 0);
        add(Kind.REPROCESSING, Map.of("groundzero:spent_fuel", 2),
                Map.of("groundzero:reactor_plutonium", 1, "groundzero:depleted_uranium", 1, "groundzero:nuclear_waste", 2), 60, 0);
        // reactor-grade plutonium is no good for a bomb, but mixed with depleted uranium it is fuel again (MOX)
        add(Kind.FABRICATOR, Map.of("groundzero:reactor_plutonium", 1, "groundzero:depleted_uranium", 4), Map.of("groundzero:mox_fuel", 1), 30, 0);
    }

    /** Recipes of this kind that use this item. */
    public static List<Recipe> using(Kind k, String item) {
        List<Recipe> out = new ArrayList<>();
        for (Recipe r : ALL) if (r.kind == k && r.in.containsKey(item)) out.add(r);
        return out;
    }

    /** The first recipe of this kind whose inputs are all in {@code have}, or null. */
    public static Recipe ready(Kind k, Map<String, Integer> have, int cascade) {
        for (Recipe r : ALL) {
            if (r.kind != k || cascade < r.minCascade) continue;
            boolean ok = true;
            for (var e : r.in.entrySet()) {
                if (have.getOrDefault(e.getKey(), 0) < e.getValue()) {
                    ok = false;
                    break;
                }
            }
            if (ok) return r;
        }
        return null;
    }

    /** How many of an item a machine will hold waiting: enough for a few batches. */
    public static int capacity(Kind k, String item) {
        int most = 0;
        for (Recipe r : using(k, item)) most = Math.max(most, r.in.get(item));
        return most * 4;
    }
}
