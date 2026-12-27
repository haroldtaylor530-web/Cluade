package com.harold.groundzero.blast;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

import org.slf4j.Logger;

import com.harold.groundzero.Config;
import com.harold.groundzero.GroundZero;
import com.harold.groundzero.entity.BombEntity;
import com.harold.groundzero.entity.FlashShadowEntity;
import com.harold.groundzero.net.Net;
import com.harold.groundzero.weapon.Weapon;
import com.mojang.logging.LogUtils;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Runs every blast in a level. The flash is instant; the shock spreads at its real speed, and
 * each chunk is hit as the front reaches it. Work is spread over ticks within a time budget, so
 * even a 50-megaton burst, whose damage reaches tens of kilometres, never freezes the server:
 * it just takes longer to finish. Chunks that are not loaded are done when they load.
 */
public final class BlastManager {
    private BlastManager() {
    }

    private static final Logger LOG = LogUtils.getLogger();

    enum Stage {
        THERMAL, BLAST, ASH, MOBS_FLASH, MOBS_SHOCK, COLLAPSE
    }

    record Job(long due, Blast blast, long chunk, Stage stage, int pass) {
    }

    /** per level: the blasts, the chunks we know are loaded, and the work queue */
    static final class State {
        final List<Blast> blasts = new ArrayList<>();
        final LongOpenHashSet loaded = new LongOpenHashSet();
        final PriorityQueue<Job> queue = new PriorityQueue<>((a, b) -> Long.compare(a.due, b.due));
        final ConcurrentLinkedQueue<Long> newlyLoaded = new ConcurrentLinkedQueue<>();
        boolean restored;
        long nextId = 1;
    }

    private static final Map<ServerLevel, State> STATES = new WeakHashMap<>();

    static State state(ServerLevel level) {
        State s = STATES.computeIfAbsent(level, l -> new State());
        if (!s.restored) {
            s.restored = true;
            Saved saved = level.getDataStorage().computeIfAbsent(Saved.TYPE);
            s.blasts.addAll(saved.blasts);
            for (Blast b : s.blasts) s.nextId = Math.max(s.nextId, b.id + 1);
            saved.live = s;
            long now = level.getGameTime();
            for (long c : s.loaded) enqueueChunk(s, c, now);
        }
        return s;
    }

    public static List<Blast> blasts(ServerLevel level) {
        return state(level).blasts;
    }

    // ---- detonation ---------------------------------------------------------------------------------
    public static Blast detonate(ServerLevel level, Vec3 at, double kt, Weapon weapon) {
        State s = state(level);
        int ground = groundBelow(level, at);
        Blast b = new Blast(s.nextId++, at.x, at.y, at.z, Math.min(ground, at.y), kt, level.getGameTime(), weapon.id());
        s.blasts.add(b);
        markDirty(level);
        LOG.info("Ground Zero: {} ({} kt) burst at {} {} {}, {} m above ground; fireball {} m, 5 psi to {} m, burns to {} m, crater {} m",
                weapon.id(), kt, (int) at.x, (int) at.y, (int) at.z, (int) b.height(), (int) b.r.fireball(), (int) b.r.psi5(),
                (int) b.r.burns(), (int) b.r.crater());
        Net.sendBlast(level, b);
        flash(level, b);
        long now = level.getGameTime();
        for (long c : s.loaded) enqueue(s, b, c, now);
        return b;
    }

    private static int groundBelow(ServerLevel level, Vec3 at) {
        BlockPos p = BlockPos.containing(at);
        // the ground under the burst decides airburst or ground burst: load that one chunk if need be
        level.getChunk(p.getX() >> 4, p.getZ() >> 4);
        int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p.getX(), p.getZ());
        // the ground is the land (or water) itself, not a shot tower, a building or a bomb stand on it:
        // a bomb on a 30 m tower, like Trinity's, is a burst 30 m up
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos(p.getX(), Math.min(top, p.getY() + 1) - 1, p.getZ());
        for (int i = 0; i < 256 && m.getY() > level.getMinY(); i++, m.move(0, -1, 0)) {
            BlockState s = level.getBlockState(m);
            if (Materials.terrain(s) || !s.getFluidState().isEmpty()) return m.getY() + 1;
        }
        return top;
    }

    // ---- the flash: instant, out to where it can still burn skin -------------------------------------
    private static void flash(ServerLevel level, Blast b) {
        b.flashDone = true;
        Vec3 burst = b.burst();
        double reach = Math.max(b.r.burns() * 1.3, b.r.fireball() * 1.5);
        // flash blindness reaches much further than the burns
        for (ServerPlayer sp : level.players()) {
            if (sp.isSpectator()) continue;
            Vec3 eye = sp.getEyePosition();
            double slant = eye.distanceTo(burst);
            if (slant > reach * 6) continue;
            double facing = sp.getLookAngle().dot(burst.subtract(eye).normalize());
            if (facing > 0.2 && Sight.clear(level, eye, burst)) {
                int secs = (int) Math.clamp(Physics.fluence(b.kt, slant) * 2, 2, 25);
                sp.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, secs * 20, 0));
            }
        }
    }

    /** The flash on the entities in one chunk: vaporized, burned, shadows left behind. */
    static void flashEntities(ServerLevel level, LevelChunk chunk, Blast b) {
        Vec3 burst = b.burst();
        int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
        AABB box = new AABB(x0, level.getMinY(), z0, x0 + 16, level.getMaxY() + 1, z0 + 16);
        int shadows = 0;
        for (Entity e : level.getEntitiesOfClass(Entity.class, box)) {
            if (e.isRemoved() || e instanceof FlashShadowEntity) continue;
            Vec3 eye = e.getEyePosition();
            double slant = eye.distanceTo(burst);
            // inside the fireball: nothing survives
            if (slant < b.r.fireball() * 0.9) {
                vaporize(level, e, b);
                continue;
            }
            // the burst of neutrons and gamma rays, which goes through walls the heat cannot
            if (e instanceof LivingEntity irradiated && irradiated.isAlive()) com.harold.groundzero.rad.RadiationManager.prompt(level, irradiated, b);
            double q = Physics.fluence(b.kt, slant);
            if (q < 4) continue;
            if (!(e instanceof LivingEntity mob) || !mob.isAlive()) {
                // a body caught by the flash chars (Corpse Decay handles the fire damage)
                if (isCorpse(e) && q >= 10 && Sight.clear(level, e.position().add(0, 0.3, 0), burst)) {
                    e.hurtServer(level, Damage.source(level, Damage.FLASH, burst), 4);
                }
                continue;
            }
            if (e instanceof Player p && (p.isCreative() || p.isSpectator())) continue;
            if (!Sight.clear(level, eye, burst) && !Sight.clear(level, mob.position().add(0, 0.2, 0), burst)) continue;
            if (q >= 12 && shadows < 60 && Config.FLASH_SHADOWS.get()) {
                FlashShadowEntity sh = FlashShadowEntity.cast(level, mob, burst);
                if (sh != null) {
                    boolean added = level.addFreshEntity(sh);
                    shadows++;
                    LOG.info("Ground Zero: flash shadow of {} at {} added={}", mob.getType(), sh.blockPosition(), added);
                } else {
                    LOG.info("Ground Zero: no surface behind {} for a flash shadow", mob.getType());
                }
            }
            mob.igniteForSeconds((float) Math.clamp(q / 3, 2, 15));
            float dmg = q >= 35 ? 1000F : (float) ((q - 4) * 0.9);
            mob.hurtServer(level, Damage.source(level, Damage.FLASH, burst), dmg);
        }
    }

    private static boolean isCorpse(Entity e) {
        Identifier id = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());
        return id.getNamespace().equals("corpsedecay");
    }

    private static void vaporize(ServerLevel level, Entity e, Blast b) {
        if (e instanceof Player p && (p.isCreative() || p.isSpectator())) return;
        if (e instanceof LivingEntity mob) {
            mob.hurtServer(level, Damage.source(level, Damage.VAPORIZED, b.burst()), Float.MAX_VALUE);
            if (!(e instanceof Player) && mob.isAlive()) mob.discard();
        } else if (e instanceof ItemEntity || e instanceof BombEntity || isCorpse(e)
                || e instanceof net.minecraft.world.entity.item.FallingBlockEntity || e instanceof net.minecraft.world.entity.projectile.Projectile) {
            e.discard();
        }
    }

    // ---- the shock sweeping over entities ------------------------------------------------------------
    private static void wave(ServerLevel level, Blast b, long now) {
        if (b.waveDone >= b.r.reach()) return;
        double front = Math.min(b.waveRange(now - b.t0), b.r.reach());
        if (front <= b.waveDone) return;
        double inner = b.waveDone;
        b.waveDone = front;
        List<Entity> hit = new ArrayList<>();
        for (Entity e : level.getAllEntities()) {
            double gr = b.groundRange(e.getX(), e.getZ());
            if (gr >= inner && gr < front) hit.add(e);
        }
        shock(level, b, hit);
    }

    /**
     * How much of the shock and the wind behind it reaches someone. Out in the open: all of it. Under
     * a roof the wind cannot get at you, but the pressure still pushes in through doors and windows;
     * shut in behind solid walls and a roof (a cellar, a bunker), very little of it arrives.
     */
    static double shelter(ServerLevel level, Entity e, Vec3 burst) {
        net.minecraft.core.BlockPos head = net.minecraft.core.BlockPos.containing(e.getEyePosition());
        boolean roofed = false;
        for (int dy = 1; dy <= 24 && !roofed; dy++) {
            BlockState s = level.getBlockState(head.above(dy));
            if (s.canOcclude()) roofed = true;
        }
        if (!roofed) return 1;
        boolean seen = Sight.clear(level, e.getEyePosition(), burst) || Sight.clear(level, e.position().add(0, 0.2, 0), burst);
        return seen ? 0.5 : 0.12;
    }

    /** The shock and the wind behind it, on these entities. */
    static void shock(ServerLevel level, Blast b, List<Entity> hit) {
        Vec3 burst = b.burst();
        for (Entity e : hit) {
            if (e.isRemoved() || e instanceof FlashShadowEntity) continue;
            if (e instanceof Player p && (p.isCreative() || p.isSpectator())) continue;
            double slant = b.slant(e.getX(), e.getY(), e.getZ());
            double psi = Physics.overpressure(b.kt, slant) * shelter(level, e, burst);
            if (psi < 0.3) continue;
            // the wind behind the front throws things outward
            Vec3 away = e.position().subtract(b.x, Math.min(b.y, e.getY() - 1), b.z).normalize();
            double v = Math.min(Physics.windSpeed(psi) / 20.0, 3.5); // m/s to blocks per tick
            if (e instanceof BombEntity) continue;
            if (isCorpse(e)) {
                // Corpse Decay sets its ragdoll flying from the source of an explosion-type hit
                if (psi >= 1) e.hurtServer(level, Damage.source(level, Damage.OVERPRESSURE, burst), (float) psi);
                continue;
            }
            e.setDeltaMovement(e.getDeltaMovement().add(away.x * v, Math.max(away.y * v, 0.2 * v), away.z * v));
            e.needsSync = true;
            if (e instanceof LivingEntity mob && mob.isAlive()) {
                if (psi >= 20) mob.hurtServer(level, Damage.source(level, Damage.OVERPRESSURE, burst), 1000F);
                else if (psi >= 3) mob.hurtServer(level, Damage.source(level, Damage.BLAST_WAVE, burst), (float) ((psi - 2) * 2.2));
                else if (psi >= 1) mob.hurtServer(level, Damage.source(level, Damage.BLAST_WAVE, burst), (float) (psi * 1.2));
            }
        }
    }

    // ---- chunk work ---------------------------------------------------------------------------------
    private static void thermalChunk(ServerLevel level, State s, LevelChunk chunk, Blast b, long now) {
        // a chunk's mobs load a moment after its blocks: hold their flash until they are there
        s.queue.add(new Job(now, b, chunk.getPos().pack(), Stage.MOBS_FLASH, 0));
        if (Config.BLOCK_DAMAGE.get()) ChunkEffects.thermal(level, chunk, b);
    }

    private static void enqueueChunk(State s, long chunk, long now) {
        for (Blast b : s.blasts) enqueue(s, b, chunk, now);
    }

    private static void enqueue(State s, Blast b, long chunk, long now) {
        int cx = ChunkPos.getX(chunk), cz = ChunkPos.getZ(chunk);
        // nearest point of the chunk to ground zero
        double nx = Math.clamp(b.x, cx * 16, cx * 16 + 16), nz = Math.clamp(b.z, cz * 16, cz * 16 + 16);
        double gr = b.groundRange(nx, nz);
        double rad = com.harold.groundzero.rad.RadiationManager.promptReach(b.kt);
        if (gr > b.r.reach() + 24 && gr > b.r.crater() * 1.6 + 24 && gr > rad + 24) return;
        if (!b.thermalDone.contains(chunk) && gr <= Math.max(Math.max(b.r.burns() * 1.3, b.r.fireball() * 1.5), rad) + 24) s.queue.add(new Job(now, b, chunk, Stage.THERMAL, 0));
        if (!b.blastDone.contains(chunk)) {
            long due = Math.max(now, b.t0 + (long) b.arrivalTicks(gr));
            s.queue.add(new Job(due, b, chunk, Stage.BLAST, 0));
        }
        if (gr <= b.r.ignite() * 1.2) {
            int had = b.ashDone.get(chunk);
            for (int pass = had; pass < 3; pass++) {
                long due = Math.max(now + 20 * pass, b.t0 + (long) b.arrivalTicks(gr) + 20L * (40 + 50 * pass));
                s.queue.add(new Job(due, b, chunk, Stage.ASH, pass));
            }
        }
    }

    public static void tick(ServerLevel level) {
        State s = state(level);
        Long c;
        long now = level.getGameTime();
        while ((c = s.newlyLoaded.poll()) != null) {
            // every time a chunk loads, its blast work is queued again: what is already done is skipped,
            // and a chunk that loaded, unloaded and came back must not be left out
            s.loaded.add(c);
            enqueueChunk(s, c, now);
        }
        if (s.blasts.isEmpty()) return;
        for (Blast b : s.blasts) wave(level, b, now);
        long budget = Config.BUDGET_MS.get() * 1_000_000L;
        long start = System.nanoTime();
        RandomSource rand = level.getRandom();
        int done = 0;
        while (!s.queue.isEmpty() && s.queue.peek().due <= now && System.nanoTime() - start < budget) {
            Job j = s.queue.poll();
            if (!s.loaded.contains(j.chunk)) continue; // comes back when the chunk loads
            LevelChunk chunk = level.getChunkSource().getChunkNow(ChunkPos.getX(j.chunk), ChunkPos.getZ(j.chunk));
            if (chunk == null) {
                // reported loaded but not ready to edit yet: try again shortly rather than lose the job
                if (j.pass < 400) s.queue.add(new Job(now + 5, j.blast, j.chunk, j.stage, j.stage == Stage.ASH ? j.pass : j.pass + 1));
                continue;
            }
            Blast b = j.blast;
            switch (j.stage) {
                case THERMAL -> {
                    if (b.thermalDone.add(j.chunk)) thermalChunk(level, s, chunk, b, now);
                }
                case BLAST -> {
                    // the flash always comes first
                    if (b.thermalDone.add(j.chunk)) thermalChunk(level, s, chunk, b, now);
                    if (b.blastDone.add(j.chunk)) {
                        if (Config.BLOCK_DAMAGE.get() && ChunkEffects.blast(level, chunk, b, rand) > 0) {
                            // what lost its walls and columns comes down a moment after the shock
                            s.queue.add(new Job(now + 30 + rand.nextInt(50), b, j.chunk, Stage.COLLAPSE, 0));
                        }
                        // a chunk that loaded after the shock went by: its entities still get it
                        if (now > j.due + 10) s.queue.add(new Job(now + 1, b, j.chunk, Stage.MOBS_SHOCK, 0));
                    }
                }
                case MOBS_FLASH, MOBS_SHOCK -> {
                    if (!level.areEntitiesLoaded(j.chunk)) {
                        if (j.pass < 200) s.queue.add(new Job(now + (j.stage == Stage.MOBS_FLASH ? 2 : 3), b, j.chunk, j.stage, j.pass + 1));
                    } else if (j.stage == Stage.MOBS_FLASH) {
                        flashEntities(level, chunk, b);
                    } else {
                        int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
                        shock(level, b, level.getEntitiesOfClass(Entity.class,
                                new AABB(x0, level.getMinY(), z0, x0 + 16, level.getMaxY() + 1, z0 + 16)));
                    }
                }
                case COLLAPSE -> {
                    if (Config.COLLAPSE.get()) Collapse.run(level, chunk, b, rand);
                }
                case ASH -> {
                    if (b.ashDone.get(j.chunk) == j.pass) {
                        b.ashDone.put(j.chunk, (byte) (j.pass + 1));
                        if (Config.BLOCK_DAMAGE.get() && Config.ASH.get()) ChunkEffects.ash(level, chunk, b, rand, j.pass);
                    }
                }
            }
            done++;
        }
        if (done > 0) markDirty(level);
    }

    public static void chunkLoaded(ServerLevel level, ChunkPos pos) {
        state(level).newlyLoaded.add(pos.pack());
    }

    public static void chunkUnloaded(ServerLevel level, ChunkPos pos) {
        State s = STATES.get(level);
        if (s != null) s.loaded.remove(pos.pack());
    }

    /** Whether any blast still has work queued (used by the self test). */
    public static int pending(ServerLevel level) {
        return state(level).queue.size();
    }

    private static void markDirty(ServerLevel level) {
        level.getDataStorage().computeIfAbsent(Saved.TYPE).setDirty();
    }

    /** The blasts, saved with the world. */
    static final class Saved extends SavedData {
        final List<Blast> blasts = new ArrayList<>();
        State live;

        static Saved load(CompoundTag t) {
            Saved s = new Saved();
            for (Tag e : t.getListOrEmpty("Blasts")) {
                if (e instanceof CompoundTag c) s.blasts.add(Blast.load(c));
            }
            return s;
        }

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            ListTag list = new ListTag();
            for (Blast b : live != null ? live.blasts : blasts) list.add(b.save());
            t.put("Blasts", list);
            return t;
        }

        static final com.mojang.serialization.Codec<Saved> CODEC = CompoundTag.CODEC.xmap(Saved::load, Saved::save);
        static final SavedDataType<Saved> TYPE = new SavedDataType<>(GroundZero.id("blasts"), Saved::new, CODEC);
    }
}
