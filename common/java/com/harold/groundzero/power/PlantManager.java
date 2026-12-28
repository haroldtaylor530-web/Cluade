package com.harold.groundzero.power;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.harold.groundzero.ModContent;
import com.harold.groundzero.rad.RadiationManager;
import com.harold.groundzero.rad.Shield;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Runs the nuclear plants of a level once a second: the machines working through their batches,
 * the reactors (see {@link Reactor}) with their fuel burning, their heat, their electricity and
 * their radiation, and what is left after an accident. Shared by both versions; what differs
 * between them is in Compat, PowerData and PlantBlock.
 */
public final class PlantManager {
    private PlantManager() {
    }

    /** the largest reactor a controller will take in */
    static final int MAX_REACTOR = 600;

    /** last redstone outputs, so neighbours are only told when they change */
    private static final Map<Long, Integer> SIGNALS = new HashMap<>();

    // ---- what a position holds -----------------------------------------------------------------------

    static Role role(BlockState s) {
        return s.getBlock() instanceof PlantBlock pb ? pb.role : null;
    }

    static boolean is(BlockState s, Role r) {
        return role(s) == r;
    }

    static boolean graphite(BlockState s) {
        return s.is(ModContent.GRAPHITE_BLOCK.get());
    }

    static boolean casing(BlockState s) {
        return s.is(ModContent.REACTOR_CASING.get());
    }

    static boolean water(ServerLevel level, BlockPos p) {
        return level.getFluidState(p).is(FluidTags.WATER);
    }

    static PowerState data(ServerLevel level) {
        return PowerData.get(level).state;
    }

    static void dirty(ServerLevel level) {
        PowerData.get(level).setDirty();
    }

    // ---- placing -------------------------------------------------------------------------------------

    public static void placed(ServerLevel level, BlockPos pos, Role role) {
        PowerState s = data(level);
        long k = pos.asLong();
        if (role.machine()) s.machines.putIfAbsent(k, new PowerState.Machine(role.kind));
        else if (role == Role.CONTROLLER) s.reactors.putIfAbsent(k, new Reactor());
        else if (role == Role.FUEL_CHANNEL) s.rods.putIfAbsent(k, new PowerState.Rod());
        dirty(level);
    }

    // ---- right-click ---------------------------------------------------------------------------------

    /** A player using a plant block. Returns true if something happened. */
    public static boolean click(ServerLevel level, BlockPos pos, Role role, Player player, ItemStack held, boolean sneak) {
        placed(level, pos, role);
        PowerState s = data(level);
        long k = pos.asLong();
        if (role.machine()) return clickMachine(level, pos, s.machines.get(k), player, held, sneak);
        switch (role) {
            case FUEL_CHANNEL -> {
                PowerState.Rod r = s.rods.get(k);
                String id = held.isEmpty() ? "" : Compat.id(held);
                Reactor.Fuel f = fuelOf(id);
                if (!sneak && f != Reactor.Fuel.NONE && r.fuel == Reactor.Fuel.NONE) {
                    r.fuel = f;
                    r.item = id;
                    r.burnup = 0;
                    if (!player.isCreative()) held.shrink(1);
                    level.playSound(null, pos, SoundEvents.IRON_DOOR_CLOSE, SoundSource.BLOCKS, 0.6F, 0.7F);
                    say(player, Component.translatable("groundzero.plant.loaded", Compat.stack(id, 1).getHoverName()));
                    dirty(level);
                    return true;
                }
                if (!sneak && held.isEmpty() && r.fuel != Reactor.Fuel.NONE) {
                    give(player, Compat.stack(unloaded(r), 1));
                    r.fuel = Reactor.Fuel.NONE;
                    r.item = "";
                    r.burnup = 0;
                    level.playSound(null, pos, SoundEvents.IRON_DOOR_OPEN, SoundSource.BLOCKS, 0.6F, 0.7F);
                    dirty(level);
                    return true;
                }
                if (r.fuel == Reactor.Fuel.NONE) say(player, Component.translatable("groundzero.plant.channel_empty"));
                else say(player, Component.translatable("groundzero.plant.channel", Compat.stack(r.item, 1).getHoverName(),
                        String.format("%.1f", r.burnup * 100), Component.translatable(r.burnup < Reactor.LOW_BURNUP
                                ? "groundzero.plant.grade_weapons" : "groundzero.plant.grade_reactor")));
                return true;
            }
            case CONTROL_ROD -> {
                int sig = redstone(level, pos);
                say(player, Component.translatable("groundzero.plant.rod", Math.round(100 * (1 - sig / 15.0))));
                return true;
            }
            case TURBINE -> {
                Integer sig = SIGNALS.get(k);
                say(player, Component.translatable("groundzero.plant.turbine", sig == null ? 0 : sig));
                return true;
            }
            case CONTROLLER -> {
                Reactor r = s.reactors.get(k);
                if (!held.isEmpty() && held.is(ModContent.SCREWDRIVER.get())) {
                    // the safety system, which the operators at Chernobyl had switched off for their test
                    if (!s.unprotected.remove(k)) s.unprotected.add(k);
                    say(player, Component.translatable(s.unprotected.contains(k) ? "groundzero.plant.protection_off" : "groundzero.plant.protection_on")
                            .withStyle(s.unprotected.contains(k) ? ChatFormatting.RED : ChatFormatting.GREEN));
                    dirty(level);
                    return true;
                }
                if (sneak) {
                    r.scram = !r.scram;
                    level.playSound(null, pos, r.scram ? SoundEvents.ANVIL_LAND : SoundEvents.PISTON_EXTEND, SoundSource.BLOCKS, 0.7F, 0.6F);
                    say(player, Component.translatable(r.scram ? "groundzero.plant.scram" : "groundzero.plant.scram_reset")
                            .withStyle(r.scram ? ChatFormatting.RED : ChatFormatting.YELLOW));
                    dirty(level);
                    return true;
                }
                Core c = survey(level, pos);
                readout(player, r, c, s.unprotected.contains(k));
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    static Reactor.Fuel fuelOf(String id) {
        return switch (id) {
            case "groundzero:natural_fuel" -> Reactor.Fuel.NATURAL;
            case "groundzero:leu_fuel", "groundzero:mox_fuel" -> Reactor.Fuel.LEU;
            default -> Reactor.Fuel.NONE;
        };
    }

    /** what comes out of a channel: the fresh assembly if it never ran, else irradiated or spent fuel */
    static String unloaded(PowerState.Rod r) {
        if (r.burnup < 0.001) return r.item;
        return r.burnup < Reactor.LOW_BURNUP ? "groundzero:irradiated_fuel" : "groundzero:spent_fuel";
    }

    static boolean clickMachine(ServerLevel level, BlockPos pos, PowerState.Machine m, Player player, ItemStack held, boolean sneak) {
        String id = held.isEmpty() ? "" : Compat.id(held);
        if (!sneak && !held.isEmpty() && !Processes.using(m.kind, id).isEmpty()) {
            int room = Processes.capacity(m.kind, id) - m.in.getOrDefault(id, 0);
            int n = Math.min(room, held.getCount());
            if (n <= 0) {
                say(player, Component.translatable("groundzero.plant.full"));
                return true;
            }
            m.in.merge(id, n, Integer::sum);
            ItemStack shown = held.copy();
            if (!player.isCreative()) held.shrink(n);
            say(player, Component.translatable("groundzero.plant.added", n, shown.getHoverName()));
            level.playSound(null, pos, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.5F, 0.8F);
            dirty(level);
            return true;
        }
        if (!sneak && held.isEmpty() && !m.out.isEmpty()) {
            for (var e : m.out.entrySet()) giveMany(player, e.getKey(), e.getValue());
            m.out.clear();
            level.playSound(null, pos, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.5F, 1.2F);
            dirty(level);
            return true;
        }
        // status
        MutableComponent line = Component.translatable("groundzero.plant." + m.kind.name().toLowerCase()).withStyle(ChatFormatting.GOLD);
        if (m.kind == Processes.Kind.CENTRIFUGE) line.append(Component.translatable("groundzero.plant.cascade", cascade(level, pos, null)));
        Processes.Recipe r = Processes.ready(m.kind, m.in, m.kind == Processes.Kind.CENTRIFUGE ? cascade(level, pos, null) : 0);
        if (r != null) line.append(Component.translatable("groundzero.plant.working", Math.round(100 * m.progress / r.seconds())));
        else if (!m.in.isEmpty() && m.kind == Processes.Kind.CENTRIFUGE) line.append(Component.translatable("groundzero.plant.cascade_short"));
        say(player, line);
        if (!m.in.isEmpty()) say(player, Component.translatable("groundzero.plant.inputs").append(list(m.in)));
        if (!m.out.isEmpty()) say(player, Component.translatable("groundzero.plant.outputs").append(list(m.out)));
        if (m.in.isEmpty() && m.out.isEmpty()) say(player, Component.translatable("groundzero.plant.idle_" + m.kind.name().toLowerCase()).withStyle(ChatFormatting.GRAY));
        return true;
    }

    static MutableComponent list(Map<String, Integer> items) {
        MutableComponent c = Component.literal("");
        boolean first = true;
        for (var e : items.entrySet()) {
            if (!first) c.append(", ");
            first = false;
            c.append(Component.literal(e.getValue() + " ")).append(Compat.stack(e.getKey(), 1).getHoverName());
        }
        return c;
    }

    static void say(Player p, Component c) {
        Compat.say(p, c);
    }

    /** hot material: its dose falls as its short-lived fission products decay */
    static boolean hot(String id) {
        return id.equals("groundzero:spent_fuel") || id.equals("groundzero:irradiated_fuel") || id.equals("groundzero:nuclear_waste");
    }

    /** marks a batch of hot material with the game day it was made (to the day, so a day's batch stacks) */
    static ItemStack stamp(Level level, ItemStack st) {
        if (!st.isEmpty() && hot(Compat.id(st))) Compat.setMadeDay(st, level.getGameTime() / 24000L);
        return st;
    }

    /**
     * How much of its first radioactivity a batch still has after cooling: the mix of fission
     * products fades roughly as one over the square root of time (a tenth after about a hundred
     * days), and in the long run only the caesium, strontium and actinides are left.
     */
    static double cooling(Level level, ItemStack st) {
        long made = Compat.madeDay(st);
        if (made < 0) return 1;
        double days = Math.max(0, level.getGameTime() / 24000.0 - made);
        return Math.max(0.02, Math.pow(1 + days, -0.5));
    }

    static void give(Player p, ItemStack stack) {
        stamp(p.level(), stack);
        if (!p.getInventory().add(stack)) Block.popResource(p.level(), p.blockPosition(), stack);
    }

    static void giveMany(Player p, String id, int n) {
        while (n > 0) {
            ItemStack st = Compat.stack(id, 1);
            int take = Math.min(n, st.getMaxStackSize());
            st.setCount(take);
            give(p, st);
            n -= take;
        }
    }

    /** the centrifuges joined to this one (each touching the next) */
    static int cascade(ServerLevel level, BlockPos start, Set<Long> seen) {
        Set<Long> visit = seen != null ? seen : new HashSet<>();
        ArrayDeque<BlockPos> q = new ArrayDeque<>();
        q.add(start);
        visit.add(start.asLong());
        int n = 0;
        while (!q.isEmpty() && n < 128) {
            BlockPos p = q.poll();
            n++;
            for (Direction d : Direction.values()) {
                BlockPos o = p.relative(d);
                if (visit.contains(o.asLong()) || !level.isLoaded(o) || !is(level.getBlockState(o), Role.CENTRIFUGE)) continue;
                visit.add(o.asLong());
                q.add(o);
            }
        }
        return n;
    }

    // ---- the reactor as built --------------------------------------------------------------------

    /** one survey of the blocks joined to a controller */
    static final class Core {
        final List<BlockPos> channels = new ArrayList<>(), rods = new ArrayList<>(), turbines = new ArrayList<>();
        final List<Reactor.Channel> state = new ArrayList<>();
        double rodsIn, cooling, containment;
        int fuelled;
        boolean turbine;
        Vec3 centre;
    }

    static Core survey(ServerLevel level, BlockPos controller) {
        PowerState s = data(level);
        Core c = new Core();
        Set<Long> members = new HashSet<>();
        ArrayDeque<BlockPos> q = new ArrayDeque<>();
        q.add(controller);
        members.add(controller.asLong());
        int casingFaces = 0, faces = 0;
        double sx = 0, sy = 0, sz = 0;
        List<BlockPos> all = new ArrayList<>();
        while (!q.isEmpty() && members.size() < MAX_REACTOR) {
            BlockPos p = q.poll();
            all.add(p);
            BlockState st = level.getBlockState(p);
            Role r = role(st);
            if (r == Role.FUEL_CHANNEL) c.channels.add(p);
            else if (r == Role.CONTROL_ROD) c.rods.add(p);
            else if (r == Role.TURBINE) c.turbines.add(p);
            for (Direction d : Direction.values()) {
                BlockPos o = p.relative(d);
                if (members.contains(o.asLong())) continue;
                if (!level.isLoaded(o)) continue;
                BlockState os = level.getBlockState(o);
                Role orole = role(os);
                boolean part = (orole == Role.FUEL_CHANNEL || orole == Role.CONTROL_ROD || orole == Role.TURBINE) || graphite(os) || casing(os);
                if (part) {
                    members.add(o.asLong());
                    q.add(o);
                } else if (!water(level, o)) {
                    // an outside face of the reactor: is it the containment?
                    faces++;
                    if (casing(st)) casingFaces++;
                }
            }
        }
        c.containment = faces == 0 ? 1 : casingFaces / (double) faces;
        int wet = 0;
        for (BlockPos p : c.channels) {
            PowerState.Rod rod = s.rods.computeIfAbsent(p.asLong(), k -> new PowerState.Rod());
            int water = 0, gr = 0;
            for (Direction d : Direction.values()) {
                BlockPos o = p.relative(d);
                if (water(level, o)) water++;
                else if (graphite(level.getBlockState(o))) gr++;
            }
            c.state.add(new Reactor.Channel(rod.fuel, rod.burnup, water, gr));
            if (rod.fuel != Reactor.Fuel.NONE) {
                c.fuelled++;
                if (water > 0) wet++;
                sx += p.getX();
                sy += p.getY();
                sz += p.getZ();
            }
        }
        c.cooling = c.fuelled == 0 ? 0 : wet / (double) c.fuelled;
        for (BlockPos p : c.rods) c.rodsIn += 1 - redstone(level, p) / 15.0;
        c.turbine = !c.turbines.isEmpty();
        c.centre = c.fuelled > 0 ? new Vec3(sx / c.fuelled + 0.5, sy / c.fuelled + 0.5, sz / c.fuelled + 0.5) : Vec3.atCenterOf(controller);
        return c;
    }

    static void readout(Player p, Reactor r, Core c, boolean unprotected) {
        double thermal = r.n * Reactor.CHANNEL_MW * c.fuelled + r.decayFast + r.decaySlow;
        say(p, Component.translatable("groundzero.plant.reactor_title").withStyle(ChatFormatting.GOLD));
        if (r.melted) {
            say(p, Component.translatable("groundzero.plant.reactor_melted").withStyle(ChatFormatting.DARK_RED));
            return;
        }
        say(p, Component.translatable("groundzero.plant.reactor_core", c.fuelled, c.channels.size(), c.rods.size(),
                Math.round(c.cooling * 100), Math.round(c.containment * 100)));
        String power = r.n < 1e-4 ? String.format("%.1e", r.n * 100) : String.format("%.1f", r.n * 100);
        ChatFormatting tc = r.temp > 1200 ? ChatFormatting.RED : r.temp > 700 ? ChatFormatting.YELLOW : ChatFormatting.GREEN;
        say(p, Component.translatable("groundzero.plant.reactor_power", power, String.format("%.0f", thermal), String.format("%.0f", r.electric))
                .append(Component.translatable("groundzero.plant.reactor_temp", Math.round(r.temp - 273)).withStyle(tc)));
        say(p, Component.translatable("groundzero.plant.reactor_rho", String.format("%+.2f", r.rho / Reactor.BETA), String.format("%.2f", r.xenon),
                String.format("%.1f", r.rodsActual < 0 ? c.rodsIn : r.rodsActual)));
        if (r.scram) say(p, Component.translatable("groundzero.plant.scrammed").withStyle(ChatFormatting.RED));
        if (unprotected) say(p, Component.translatable("groundzero.plant.protection_off").withStyle(ChatFormatting.RED));
        if (!c.turbine) say(p, Component.translatable("groundzero.plant.no_turbine").withStyle(ChatFormatting.GRAY));
    }

    // ---- once a second ---------------------------------------------------------------------------

    public static void tick(ServerLevel level) {
        long now = level.getGameTime();
        if (now % 20 != 0) return;
        PowerData pd = PowerData.get(level);
        PowerState s = pd.state;
        boolean changed = false;
        changed |= machines(level, s);
        changed |= reactors(level, s, now);
        corium(level, s);
        spills(level, s, now);
        carried(level);
        ore(level, now);
        if (changed) pd.setDirty();
    }

    static boolean machines(ServerLevel level, PowerState s) {
        boolean changed = false;
        Map<Long, Integer> cascades = new HashMap<>();
        for (Iterator<Map.Entry<Long, PowerState.Machine>> it = s.machines.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            BlockPos pos = BlockPos.of(e.getKey());
            if (!level.isLoaded(pos)) continue;
            PowerState.Machine m = e.getValue();
            Role r = role(level.getBlockState(pos));
            if (r == null || r.kind != m.kind) {
                // the machine is gone: what was in it falls out
                for (var i : m.in.entrySet()) drop(level, pos, i.getKey(), i.getValue());
                for (var i : m.out.entrySet()) drop(level, pos, i.getKey(), i.getValue());
                it.remove();
                changed = true;
                continue;
            }
            int cas = 0;
            if (m.kind == Processes.Kind.CENTRIFUGE) {
                Integer known = cascades.get(e.getKey());
                if (known == null) {
                    Set<Long> group = new HashSet<>();
                    int n = cascade(level, pos, group);
                    for (long g : group) cascades.put(g, n);
                    known = n;
                }
                cas = known;
            }
            Processes.Recipe rec = Processes.ready(m.kind, m.in, cas);
            int outCount = 0;
            for (int v : m.out.values()) outCount += v;
            if (rec == null || outCount > 256) {
                if (m.progress != 0) {
                    m.progress = 0;
                    changed = true;
                }
                continue;
            }
            // a longer cascade than the step needs runs it faster
            double rate = rec.minCascade() > 0 ? Math.min(4, cas / (double) rec.minCascade()) : 1;
            m.progress += rate;
            changed = true;
            if (level.getRandom().nextInt(3) == 0) {
                Compat.particles(level, m.kind == Processes.Kind.CENTRIFUGE ? ParticleTypes.CLOUD : ParticleTypes.SMOKE,
                        pos.getX() + 0.5, pos.getY() + 1.05, pos.getZ() + 0.5, 2, 0.2, 0.05, 0.2, 0.01);
            }
            if (m.progress >= rec.seconds()) {
                m.progress = 0;
                for (var i : rec.in().entrySet()) {
                    int left = m.in.getOrDefault(i.getKey(), 0) - i.getValue();
                    if (left > 0) m.in.put(i.getKey(), left);
                    else m.in.remove(i.getKey());
                }
                for (var o : rec.out().entrySet()) m.out.merge(o.getKey(), o.getValue(), Integer::sum);
                level.playSound(null, pos, SoundEvents.UI_STONECUTTER_TAKE_RESULT, SoundSource.BLOCKS, 0.5F, 0.8F);
            }
        }
        return changed;
    }

    static void drop(ServerLevel level, BlockPos pos, String id, int n) {
        while (n > 0) {
            ItemStack st = Compat.stack(id, 1);
            int take = Math.min(n, st.getMaxStackSize());
            st.setCount(take);
            Block.popResource(level, pos, stamp(level, st));
            n -= take;
        }
    }

    static boolean reactors(ServerLevel level, PowerState s, long now) {
        boolean changed = false;
        // fuel channels that have been broken spill their fuel
        for (Iterator<Map.Entry<Long, PowerState.Rod>> it = s.rods.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            BlockPos pos = BlockPos.of(e.getKey());
            if (!level.isLoaded(pos) || is(level.getBlockState(pos), Role.FUEL_CHANNEL)) continue;
            if (e.getValue().fuel != Reactor.Fuel.NONE) drop(level, pos, unloaded(e.getValue()), 1);
            it.remove();
            changed = true;
        }
        for (Iterator<Map.Entry<Long, Reactor>> it = s.reactors.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            BlockPos pos = BlockPos.of(e.getKey());
            if (!level.isLoaded(pos)) continue;
            if (!is(level.getBlockState(pos), Role.CONTROLLER)) {
                it.remove();
                s.unprotected.remove(e.getKey());
                changed = true;
                continue;
            }
            Reactor r = e.getValue();
            Core c = survey(level, pos);
            boolean armed = !s.unprotected.contains(e.getKey());
            // a redstone signal into the controller is the scram button
            if (redstone(level, pos) > 0 && !r.scram) r.scram = true;
            // the protection system: trips on high power or a hot core, unless someone has disabled it
            if (armed && !r.scram && (r.n > 1.25 || r.temp > 900)) {
                r.scram = true;
                for (ServerPlayer p : level.players()) {
                    if (p.blockPosition().distSqr(pos) < 96 * 96) say(p, Component.translatable("groundzero.plant.auto_scram").withStyle(ChatFormatting.RED));
                }
            }
            // the rod drives: rods drop in at once, but with the protection armed they come out
            // slowly, and not at all while the power is rising fast (a rod withdrawal block)
            if (r.rodsActual < 0) r.rodsActual = c.rods.size();
            if (!armed || c.rodsIn >= r.rodsActual) r.rodsActual = c.rodsIn;
            else if (r.n > 1.02 || r.rho > 0.003) r.rodsActual = Math.min(c.rods.size(), r.rodsActual + 0.02 * c.rods.size()); // the regulator drives them back in
            else if (r.rho < (r.n < 0.01 ? 0.002 : 0.0005) && r.n < 1.0) r.rodsActual = Math.max(c.rodsIn, r.rodsActual - 0.01 * c.rods.size());
            double[] heat = new double[c.state.size()];
            for (int sub = 0; sub < 2; sub++) {
                double[] h = r.step(c.state, r.rodsActual, c.cooling, c.turbine, 0.5);
                for (int i = 0; i < h.length; i++) heat[i] += h[i] * 0.5;
                if (r.explosionNow || r.meltdownNow) break;
            }
            // the fuel burns
            for (int i = 0; i < c.channels.size(); i++) {
                PowerState.Rod rod = s.rods.get(c.channels.get(i).asLong());
                if (rod == null || rod.fuel == Reactor.Fuel.NONE || heat[i] <= 0) continue;
                rod.burnup = Math.min(1, rod.burnup + heat[i] / Reactor.CHANNEL_MW / Reactor.lifetime(rod.fuel));
            }
            changed = true;
            if (r.explosionNow) explode(level, s, r, c, pos);
            else if (r.meltdownNow) melt(level, s, r, c, pos);
            if (r.melted) continue;
            // boiling dry: past about 700 C the water round the fuel flashes to steam faster than it comes back
            if (r.temp > 1000 && c.fuelled > 0) {
                for (BlockPos p : c.channels) {
                    if (level.getRandom().nextDouble() > (r.temp - 1000) / 2000) continue;
                    for (Direction d : Direction.values()) {
                        BlockPos o = p.relative(d);
                        if (water(level, o)) {
                            level.setBlock(o, Blocks.AIR.defaultBlockState(), 3);
                            Compat.particles(level, ParticleTypes.CLOUD, o.getX() + 0.5, o.getY() + 0.5, o.getZ() + 0.5, 8, 0.3, 0.3, 0.3, 0.05);
                            break;
                        }
                    }
                }
                if (level.getRandom().nextInt(3) == 0) {
                    level.playSound(null, BlockPos.containing(c.centre), SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 1F, 0.5F);
                }
            }
            // electricity out of the turbines
            if (!c.turbines.isEmpty()) {
                double each = r.electric / c.turbines.size();
                int fe = (int) Math.min(Integer.MAX_VALUE / 2, each * 1000 * 20);
                for (BlockPos t : c.turbines) {
                    if (fe > 0) Compat.pushEnergy(level, t, fe);
                    signal(level, t, (int) Math.min(15, Math.round(each / 5)));
                    if (each > 0.5 && level.getRandom().nextInt(2) == 0) {
                        Compat.particles(level, ParticleTypes.CLOUD, t.getX() + 0.5, t.getY() + 1.1, t.getZ() + 0.5, 1, 0.1, 0.05, 0.1, 0.02);
                    }
                }
            }
            signal(level, pos, (int) Math.min(15, Math.ceil(r.n * 10 - 1e-9)));
            shine(level, r, c);
        }
        return changed;
    }

    /** redstone reaching a block, not counting the reactor's own turbines (they would drive it) */
    static int redstone(ServerLevel level, BlockPos pos) {
        int best = 0;
        for (Direction d : Direction.values()) {
            BlockPos o = pos.relative(d);
            if (is(level.getBlockState(o), Role.TURBINE)) continue;
            best = Math.max(best, level.getSignal(o, d));
        }
        return best;
    }

    static void signal(ServerLevel level, BlockPos pos, int value) {
        Integer was = SIGNALS.put(pos.asLong(), value);
        if (was == null || was != value) level.updateNeighborsAt(pos, level.getBlockState(pos).getBlock());
    }

    /** the redstone strength a turbine or controller gives out */
    public static int output(BlockPos pos) {
        Integer v = SIGNALS.get(pos.asLong());
        return v == null ? 0 : v;
    }

    /** a running core is a strong source of gamma rays and neutrons; water and concrete stop them */
    static void shine(ServerLevel level, Reactor r, Core c) {
        if (c.fuelled == 0) return;
        double decay = (r.decayFast + r.decaySlow) / (Reactor.CHANNEL_MW * c.fuelled);
        double perChannel = 4 * (r.n + 5 * decay); // Sv/h at a metre from one bare channel at full power
        if (perChannel < 1e-6) return;
        List<BlockPos> fuelled = new ArrayList<>();
        PowerState s = data(level);
        for (BlockPos p : c.channels) {
            PowerState.Rod rod = s.rods.get(p.asLong());
            if (rod != null && rod.fuel != Reactor.Fuel.NONE) fuelled.add(p);
        }
        int step = Math.max(1, fuelled.size() / 32);
        for (ServerPlayer pl : level.players()) {
            Vec3 body = pl.position().add(0, pl.getBbHeight() * 0.5, 0);
            if (body.distanceToSqr(c.centre) > 48 * 48) continue;
            double rate = 0;
            for (int i = 0; i < fuelled.size(); i += step) {
                BlockPos p = fuelled.get(i);
                Vec3 src = Vec3.atCenterOf(p);
                double d2 = body.distanceToSqr(src);
                rate += perChannel * step / (d2 + 1) * Shield.line(level, body, src, true, 50, p);
            }
            RadiationManager.addRate(pl, rate);
        }
    }

    // ---- accidents -----------------------------------------------------------------------------

    /** the fuel has melted through its cladding and run together: corium */
    static void melt(ServerLevel level, PowerState s, Reactor r, Core c, BlockPos controller) {
        for (BlockPos p : c.channels) {
            PowerState.Rod rod = s.rods.remove(p.asLong());
            if (rod == null || rod.fuel == Reactor.Fuel.NONE) continue;
            level.setBlock(p, ModContent.CORIUM.get().defaultBlockState(), 3);
            s.corium.add(p.asLong());
            // it eats down through what is below
            BlockPos below = p.below();
            if (!level.getBlockState(below).isAir() && !level.getBlockState(below).is(Blocks.BEDROCK) && level.getRandom().nextBoolean()) {
                level.setBlock(below, ModContent.CORIUM.get().defaultBlockState(), 3);
                s.corium.add(below.asLong());
            }
        }
        // some of the fission products get out through whatever the containment does not hold
        double escape = 1 - 0.95 * c.containment;
        if (escape > 0.05) s.spills.add(new PowerState.Spill(c.centre.x, c.centre.z, level.getGameTime(), 0.4 * c.fuelled * escape, 24 + 2 * c.fuelled));
        level.playSound(null, BlockPos.containing(c.centre), SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 2F, 0.4F);
        for (ServerPlayer p : level.players()) {
            if (p.blockPosition().distSqr(controller) < 128 * 128) say(p, Component.translatable("groundzero.plant.meltdown").withStyle(ChatFormatting.DARK_RED));
        }
    }

    /** prompt critical: the power jumps a thousandfold in a blink and the water flashes to steam */
    static void explode(ServerLevel level, PowerState s, Reactor r, Core c, BlockPos controller) {
        float power = (float) Math.min(16, 4 + 0.6 * c.fuelled);
        // a strong containment holds some of it (it did at Three Mile Island; Chernobyl had none to speak of)
        power *= (float) (1 - 0.5 * c.containment);
        level.explode(null, c.centre.x, c.centre.y, c.centre.z, power, true, Level.ExplosionInteraction.BLOCK);
        r.melted = true;
        melt(level, s, r, c, controller);
        // the burning core throws its fission products high: a plume the wind carries off
        double escape = 1 - 0.7 * c.containment;
        s.spills.add(new PowerState.Spill(c.centre.x, c.centre.z, level.getGameTime(), 2.0 * c.fuelled * escape, 48 + 6 * c.fuelled));
        for (ServerPlayer p : level.players()) {
            if (p.blockPosition().distSqr(controller) < 256 * 256) say(p, Component.translatable("groundzero.plant.explosion").withStyle(ChatFormatting.DARK_RED));
        }
    }

    static void corium(ServerLevel level, PowerState s) {
        if (s.corium.isEmpty()) return;
        for (Iterator<Long> it = s.corium.iterator(); it.hasNext(); ) {
            BlockPos p = BlockPos.of(it.next());
            if (!level.isLoaded(p)) continue;
            if (!level.getBlockState(p).is(ModContent.CORIUM.get())) it.remove();
        }
        for (ServerPlayer pl : level.players()) {
            Vec3 body = pl.position().add(0, pl.getBbHeight() * 0.5, 0);
            double rate = 0;
            int n = 0;
            for (long k : s.corium) {
                BlockPos p = BlockPos.of(k);
                Vec3 src = Vec3.atCenterOf(p);
                double d2 = body.distanceToSqr(src);
                if (d2 > 32 * 32 || n++ > 48) continue;
                // the Elephant's Foot gave a lethal dose in minutes when it was found
                rate += 60 / (d2 + 1) * Shield.line(level, body, src, true, 34, p);
            }
            if (rate > 0) RadiationManager.addRate(pl, rate);
        }
    }

    static void spills(ServerLevel level, PowerState s, long now) {
        if (s.spills.isEmpty()) return;
        for (ServerPlayer pl : level.players()) {
            double rate = 0;
            for (PowerState.Spill sp : s.spills) {
                double dx = pl.getX() - sp.x(), dz = pl.getZ() - sp.z();
                double d2 = dx * dx + dz * dz;
                if (d2 > 9 * sp.radius() * sp.radius()) continue;
                double hours = (now - sp.t0()) / 1000.0;
                // iodine-131 and the short-lived products first, then the caesium that stays for decades
                double t = 0.75 * Math.pow(hours + 1, -1.2) + 0.25;
                rate += sp.svh() * t * Math.exp(-d2 / (2 * sp.radius() * sp.radius()));
            }
            if (rate > 1e-7) RadiationManager.addRate(pl, rate * Shield.fallout(level, pl.getEyePosition()));
        }
    }

    /** spent fuel and waste in someone's pockets */
    static void carried(ServerLevel level) {
        for (ServerPlayer pl : level.players()) {
            double rate = 0;
            for (ItemStack st : Compat.inventory(pl)) {
                if (st.isEmpty()) continue;
                double each = switch (Compat.id(st)) {
                    case "groundzero:spent_fuel" -> 6;
                    case "groundzero:irradiated_fuel" -> 1.5;
                    case "groundzero:nuclear_waste" -> 3;
                    case "groundzero:reactor_plutonium" -> 0.004;
                    case "groundzero:plutonium", "groundzero:plutonium_core" -> 0.001;
                    case "groundzero:mox_fuel" -> 0.002;
                    // natural uranium: pitchblende carries radium and the rest of the decay chain
                    // (about 20 uSv/h at contact); the mill takes most of that out of yellowcake
                    case "groundzero:raw_uranium" -> 2e-5;
                    case "groundzero:yellowcake", "groundzero:uf6_natural" -> 4e-6;
                    case "groundzero:uf6_leu", "groundzero:uf6_haleu", "groundzero:uf6_heu", "groundzero:leu_fuel", "groundzero:natural_fuel" -> 3e-6;
                    case "groundzero:heu_ingot", "groundzero:uranium_core", "groundzero:depleted_uranium" -> 2e-6;
                    default -> 0;
                };
                rate += each * st.getCount() * (each > 0.5 ? cooling(level, st) : 1);
            }
            if (rate > 0) RadiationManager.addRate(pl, rate);
        }
    }

    /** pitchblende in the rock: a Geiger counter picks it up through a few blocks of stone */
    static void ore(ServerLevel level, long now) {
        BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
        for (ServerPlayer pl : level.players()) {
            if (!com.harold.groundzero.item.MeterItem.holding(pl)) continue;
            BlockPos at = pl.blockPosition();
            double rate = 0;
            for (int dx = -4; dx <= 4; dx++)
                for (int dy = -4; dy <= 4; dy++)
                    for (int dz = -4; dz <= 4; dz++) {
                        BlockState st = level.getBlockState(q.set(at.getX() + dx, at.getY() + dy, at.getZ() + dz));
                        if (st.is(ModContent.URANIUM_ORE.get()) || st.is(ModContent.DEEPSLATE_URANIUM_ORE.get())) {
                            rate += 2e-5 / (dx * dx + dy * dy + dz * dz + 1);
                        }
                    }
            if (rate > 0) RadiationManager.addRate(pl, rate);
        }
    }
}
