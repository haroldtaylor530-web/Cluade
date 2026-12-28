package com.harold.groundzero.power;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Everything the nuclear plants in a level remember, as plain data. Saved as lines of text so
 * both versions store it the same way.
 */
public final class PowerState {
    /** a machine's waiting inputs, finished outputs and progress on the batch in hand */
    public static final class Machine {
        public final Processes.Kind kind;
        public final Map<String, Integer> in = new LinkedHashMap<>(), out = new LinkedHashMap<>();
        public double progress;

        public Machine(Processes.Kind kind) {
            this.kind = kind;
        }

        String encode() {
            return kind.name() + "/" + progress + "/" + map(in) + "/" + map(out);
        }

        static Machine decode(String s) {
            String[] p = s.split("/", -1);
            Machine m = new Machine(Processes.Kind.valueOf(p[0]));
            m.progress = Double.parseDouble(p[1]);
            unmap(p[2], m.in);
            unmap(p[3], m.out);
            return m;
        }
    }

    /** the fuel in one channel */
    public static final class Rod {
        public Reactor.Fuel fuel = Reactor.Fuel.NONE;
        /** the fresh fuel item that went in (LEU and MOX behave alike in the core) */
        public String item = "";
        public double burnup;
    }

    /** ground contaminated by a reactor accident: caesium and iodine, washed out round the site */
    public record Spill(double x, double z, long t0, double svh, double radius) {
    }

    public final Map<Long, Machine> machines = new HashMap<>();
    public final Map<Long, Rod> rods = new HashMap<>();
    public final Map<Long, Reactor> reactors = new HashMap<>();
    /** controllers whose automatic protection has been switched off */
    public final Set<Long> unprotected = new HashSet<>();
    public final Set<Long> corium = new HashSet<>();
    public final List<Spill> spills = new ArrayList<>();

    public List<String> encode() {
        List<String> out = new ArrayList<>();
        machines.forEach((p, m) -> out.add("M|" + p + "|" + m.encode()));
        rods.forEach((p, r) -> out.add("C|" + p + "|" + r.fuel.name() + "|" + r.burnup + "|" + r.item));
        reactors.forEach((p, r) -> out.add("R|" + p + "|" + r.save() + "|" + (unprotected.contains(p) ? 1 : 0)));
        for (long p : corium) out.add("X|" + p);
        for (Spill s : spills) out.add("S|" + s.x + "|" + s.z + "|" + s.t0 + "|" + s.svh + "|" + s.radius);
        return out;
    }

    public static PowerState decode(Iterable<String> lines) {
        PowerState s = new PowerState();
        for (String line : lines) {
            try {
                String[] p = line.split("\\|", -1);
                switch (p[0]) {
                    case "M" -> s.machines.put(Long.parseLong(p[1]), Machine.decode(p[2]));
                    case "C" -> {
                        Rod r = new Rod();
                        r.fuel = Reactor.Fuel.valueOf(p[2]);
                        r.burnup = Double.parseDouble(p[3]);
                        r.item = p.length > 4 ? p[4] : "";
                        s.rods.put(Long.parseLong(p[1]), r);
                    }
                    case "R" -> {
                        long at = Long.parseLong(p[1]);
                        s.reactors.put(at, Reactor.load(p[2]));
                        if (p.length > 3 && p[3].equals("1")) s.unprotected.add(at);
                    }
                    case "X" -> s.corium.add(Long.parseLong(p[1]));
                    case "S" -> s.spills.add(new Spill(Double.parseDouble(p[1]), Double.parseDouble(p[2]), Long.parseLong(p[3]),
                            Double.parseDouble(p[4]), Double.parseDouble(p[5])));
                    default -> {
                    }
                }
            } catch (RuntimeException e) {
                // a damaged line: skip it
            }
        }
        return s;
    }

    static String map(Map<String, Integer> m) {
        StringBuilder b = new StringBuilder();
        m.forEach((k, v) -> {
            if (v > 0) b.append(b.length() > 0 ? "," : "").append(k).append('=').append(v);
        });
        return b.toString();
    }

    static void unmap(String s, Map<String, Integer> into) {
        if (s.isEmpty()) return;
        for (String e : s.split(",")) {
            int i = e.lastIndexOf('=');
            into.put(e.substring(0, i), Integer.parseInt(e.substring(i + 1)));
        }
    }
}
