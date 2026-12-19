package com.harold.corpsedecay.test;

import java.util.ArrayList;
import java.util.List;

import org.joml.Vector3f;
import org.slf4j.Logger;

import com.harold.corpsedecay.CorpseKind;
import com.harold.corpsedecay.corpse.CorpseEntity;
import com.mojang.logging.LogUtils;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/** Runs on a dedicated server in CI (-Dcorpsedecay.selftest=true): kills mobs and checks the corpses. */
public final class SelfTest {
    private static final Logger LOG = LogUtils.getLogger();
    private static int tick;
    private static int failures;
    private static int passes;
    private static ServerLevel level;
    private static int groundY;
    private static Mob zombie;
    private static CorpseEntity zombieCorpse;
    private static final List<Mob> others = new ArrayList<>();
    private static int settleStart;
    private static boolean done;

    private SelfTest() {
    }

    private static void check(boolean ok, String what) {
        if (ok) {
            passes++;
            LOG.info("SELFTEST ok   {}", what);
        } else {
            failures++;
            LOG.error("SELFTEST FAIL {}", what);
        }
    }

    @SubscribeEvent
    public static void onTick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post e) {
        if (done) return;
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        tick++;
        try {
            run(server);
        } catch (Throwable t) {
            LOG.error("SELFTEST crashed", t);
            failures++;
            finish(server);
        }
    }

    private static void run(MinecraftServer server) {
        if (zombie != null && tick <= 62) {
            LOG.info("SELFTEST trace t={} zombie alive={} removed={} reason={} hp={} pos={} inLevel={}", tick, zombie.isAlive(), zombie.isRemoved(),
                    zombie.getRemovalReason(), zombie.getHealth(), zombie.position(), level.getEntity(zombie.getId()) != null);
            for (Mob m : others) if (m != null && tick % 10 == 1) LOG.info("SELFTEST trace   {} alive={} removed={} reason={}", m.getType(), m.isAlive(), m.isRemoved(), m.getRemovalReason());
        }
        switch (tick) {
            case 40 -> setup(server);
            case 45 -> shootZombie();
            case 60 -> {
                check(zombie.isAlive(), "zombie survives one arrow");
                check(zombie.getPersistentData().getListOrEmpty("corpsedecay_arrows").size() == 1, "arrow hit is remembered");
                killOthers();
                zombie.hurt(level.damageSources().generic(), 1000F);
            }
            case 61 -> afterDeath();
            default -> {
            }
        }
        if (tick > 61 && settleStart > 0 && !done) {
            if (zombieCorpse.settled() || tick - settleStart > 400) {
                int took = tick - settleStart;
                settleStart = -1;
                LOG.info("SELFTEST settled after {} ticks", took);
                settled(server);
            }
        }
    }

    private static void setup(MinecraftServer server) {
        level = server.overworld();
        GameRules rules = level.getGameRules();
        rules.set(GameRules.SPAWN_MOBS, false, server);
        rules.set(GameRules.ADVANCE_TIME, false, server);
        rules.set(GameRules.ADVANCE_WEATHER, false, server);
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "time set noon");
        for (int cx = -8; cx <= 8; cx++) {
            for (int cz = -8; cz <= 8; cz++) {
                // 26.x keeps nothing loaded on an empty server: hold the test area open
                level.setChunkForced(cx, cz, true);
                level.getChunk(cx, cz);
            }
        }
        groundY = level.getChunk(0, 0).getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0) + 1;
        if (groundY <= level.getMinY() + 1) {
            // no flat floor came through: lay one so the mobs have somewhere to die
            groundY = 64;
            for (int x = -24; x <= 24; x++) for (int z = -24; z <= 24; z++)
                level.setBlock(new BlockPos(x, groundY - 1, z), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 2);
        }
        LOG.info("SELFTEST ground at y={}", groundY);
        zombie = spawn(net.minecraft.world.entity.EntityTypes.ZOMBIE, 0, 0);
        zombie.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        zombie.setDropChance(EquipmentSlot.HEAD, 0F);
        zombie.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
        zombie.setDropChance(EquipmentSlot.CHEST, 2F);
        zombie.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        zombie.setDropChance(EquipmentSlot.MAINHAND, 0F);
        others.add(spawn(net.minecraft.world.entity.EntityTypes.COW, 4, 0));
        others.add(spawn(net.minecraft.world.entity.EntityTypes.SPIDER, -4, 0));
        Mob skeleton = spawn(net.minecraft.world.entity.EntityTypes.SKELETON, 0, 4);
        skeleton.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
        others.add(skeleton);
        others.add(spawn(net.minecraft.world.entity.EntityTypes.VILLAGER, 4, 4));
        others.add(spawn(net.minecraft.world.entity.EntityTypes.IRON_GOLEM, -4, 4));
        Entity stand = net.minecraft.world.entity.EntityTypes.ARMOR_STAND.create(level, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);
        stand.snapTo(8, groundY, 8, 0, 0);
        level.addFreshEntity(stand);
        others.add(null);
        stand.hurt(level.damageSources().generic(), 1000F);
    }

    private static <T extends Mob> T spawn(EntityType<T> type, double x, double z) {
        T mob = type.create(level, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);
        mob.snapTo(x + 0.5, groundY, z + 0.5, 0, 0);
        mob.setNoAi(true);
        mob.setPersistenceRequired();
        boolean added = level.addFreshEntity(mob);
        LOG.info("SELFTEST trace spawned {} added={}", type, added);
        return mob;
    }

    private static void shootZombie() {
        Arrow arrow = new Arrow(level, zombie.getX(), zombie.getY() + 1.3, zombie.getZ() - 4, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW), null);
        arrow.shoot(0, 0, 1, 2.0F, 0F);
        arrow.pickup = AbstractArrow.Pickup.ALLOWED;
        arrow.setBaseDamage(1.0);
        level.addFreshEntity(arrow);
    }

    private static void killOthers() {
        for (Mob m : others) {
            if (m != null) m.hurt(level.damageSources().generic(), 1000F);
        }
    }

    private static void afterDeath() {
        check(zombie.isRemoved(), "dead zombie is removed straight away (no vanilla poof)");
        List<CorpseEntity> corpses = corpses(new AABB(-20, groundY - 5, -20, 20, groundY + 10, 20));
        LOG.info("SELFTEST corpses found: {}", corpses.size());
        for (CorpseEntity c : corpses) LOG.info("SELFTEST   {} at {}", c.mobType(), c.position());
        for (Entity en : level.getAllEntities()) {
            if (en instanceof CorpseEntity c) LOG.info("SELFTEST   (anywhere) {} at {} removed={}", c.mobType(), c.position(), c.isRemoved());
        }
        check(corpses.size() == 6, "six mobs leave six corpses (armour stand leaves none), got " + corpses.size());
        zombieCorpse = nearest(corpses, 0.5, 0.5);
        check(zombieCorpse != null && zombieCorpse.mobType().equals("minecraft:zombie"), "zombie corpse where the zombie died");
        if (zombieCorpse == null) {
            finish(level.getServer());
            return;
        }
        check(zombieCorpse.equipment(EquipmentSlot.CHEST).is(Items.DIAMOND_CHESTPLATE), "corpse still wears the chestplate");
        check(zombieCorpse.lootable(EquipmentSlot.CHEST), "chestplate it would have dropped can be taken off it");
        check(zombieCorpse.equipment(EquipmentSlot.HEAD).is(Items.IRON_HELMET), "corpse still wears the helmet");
        check(!zombieCorpse.lootable(EquipmentSlot.HEAD), "helmet it wouldn't have dropped stays on");
        check(zombieCorpse.equipment(EquipmentSlot.MAINHAND).is(Items.IRON_SWORD), "corpse still holds its sword");
        check(items(Items.DIAMOND_CHESTPLATE).isEmpty(), "chestplate didn't also drop on the ground");
        check(zombieCorpse.arrows().size() == 1, "the arrow is still in the body");
        check(!zombieCorpse.settled(), "body is still falling right after death");
        check(kindOf(corpses, "minecraft:cow") == CorpseKind.FLESH, "cow rots to a skeleton");
        check(kindOf(corpses, "minecraft:spider") == CorpseKind.NO_BONES, "spider has no skeleton");
        check(kindOf(corpses, "minecraft:skeleton") == CorpseKind.BONES, "skeleton is already bones");
        check(kindOf(corpses, "minecraft:iron_golem") == CorpseKind.NO_DECAY, "iron golem doesn't rot");
        CorpseEntity skel = byType(corpses, "minecraft:skeleton");
        check(skel != null && skel.equipment(EquipmentSlot.MAINHAND).is(Items.BOW), "skeleton's body keeps its bow");
        settleStart = tick;
    }

    private static void settled(MinecraftServer server) {
        check(zombieCorpse.settled(), "body comes to rest");
        Vector3f up = zombieCorpse.orientation().transform(new Vector3f(0, 1, 0));
        check(up.y < 0.6F, "zombie ends up lying down (up axis y=" + up.y + ")");
        check(zombieCorpse.getY() > groundY - 0.05 && zombieCorpse.getY() < groundY + 1.2, "body rests on the ground (y=" + zombieCorpse.getY() + ")");
        for (CorpseEntity c : corpses(new AABB(-20, groundY - 5, -20, 20, groundY + 10, 20))) {
            check(c.getY() > groundY - 0.3, c.mobType() + " didn't sink into the ground (y=" + c.getY() + ")");
        }

        // save and load
        CompoundTag saved = com.harold.corpsedecay.Nbt.saveEntity(zombieCorpse);
        CorpseEntity copy = com.harold.corpsedecay.ModRegistry.CORPSE.get().create(level, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);
        com.harold.corpsedecay.Nbt.loadEntity(copy, saved);
        check(copy.settled() && copy.equipment(EquipmentSlot.CHEST).is(Items.DIAMOND_CHESTPLATE) && copy.arrows().size() == 1
                && copy.lootable(EquipmentSlot.CHEST) && copy.deathTime() == zombieCorpse.deathTime(), "corpse saves and loads");

        // looting: the body's belongings
        FakePlayer player = FakePlayerFactory.getMinecraft(level);
        player.snapTo(zombieCorpse.getX(), zombieCorpse.getY(), zombieCorpse.getZ() - 1.5);
        com.harold.corpsedecay.corpse.CorpseLoot loot = new com.harold.corpsedecay.corpse.CorpseLoot(zombieCorpse);
        ItemStack tookChest = ItemStack.EMPTY, tookArrow = ItemStack.EMPTY;
        for (int i = 0; i < loot.getContainerSize(); i++) {
            if (loot.getItem(i).is(Items.DIAMOND_CHESTPLATE)) tookChest = loot.removeItemNoUpdate(i);
            else if (loot.getItem(i).is(Items.ARROW)) tookArrow = loot.removeItemNoUpdate(i);
        }
        check(tookChest.is(Items.DIAMOND_CHESTPLATE), "the chestplate can be taken out of the body's belongings");
        check(tookArrow.is(Items.ARROW), "the arrow can be pulled out from the belongings");
        check(!loot.canPlaceItem(0, new ItemStack(Items.DIRT)), "nothing can be put into a body");
        check(zombieCorpse.equipment(EquipmentSlot.CHEST).isEmpty(), "chestplate is gone from the body");
        check(zombieCorpse.equipment(EquipmentSlot.HEAD).is(Items.IRON_HELMET), "helmet stays on");
        check(zombieCorpse.arrows().isEmpty(), "arrow is gone from the body");

        // shoving
        zombieCorpse.hurt(level.damageSources().playerAttack(player), 3F);
        check(!zombieCorpse.settled(), "hitting the body makes it ragdoll again");

        // arrows hitting a corpse stick in it (aimed at the golem's body, which is lying still)
        CorpseEntity golem = byType(corpses(new AABB(-20, groundY - 5, -20, 20, groundY + 10, 20)), "minecraft:iron_golem");
        if (golem != null) {
            net.minecraft.world.phys.Vec3 target = golem.getBoundingBox().getCenter();
            net.minecraft.world.phys.Vec3 from = target.add(0, 1.2, -3);
            Arrow arrow = new Arrow(level, from.x, from.y, from.z, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW), null);
            net.minecraft.world.phys.Vec3 dir = target.subtract(from).normalize();
            arrow.shoot(dir.x, dir.y, dir.z, 2.5F, 0F);
            level.addFreshEntity(arrow);
        }

        // rotting away
        CorpseEntity spider = byType(corpses(new AABB(-20, groundY - 5, -20, 20, groundY + 10, 20)), "minecraft:spider");
        if (spider != null) spider.setDeathTime(level.getGameTime() - spider.decayTicks() - 5);
        CorpseEntity cow = byType(corpses(new AABB(-20, groundY - 5, -20, 20, groundY + 10, 20)), "minecraft:cow");
        if (cow != null) cow.setDeathTime(level.getGameTime() - cow.decayTicks() - 5);
        CorpseEntity villager = byType(corpses(new AABB(-20, groundY - 5, -20, 20, groundY + 10, 20)), "minecraft:villager");
        long skeletonEnd = (long) (com.harold.corpsedecay.Config.SKELETON_MINUTES.get() * 1200);
        if (villager != null) villager.setDeathTime(level.getGameTime() - villager.decayTicks() - skeletonEnd - 5);
        later(server, 45, () -> {
            List<CorpseEntity> left = corpses(new AABB(-20, groundY - 5, -20, 20, groundY + 10, 20));
            check(byType(left, "minecraft:spider") == null, "a spider's husk fades away completely");
            CorpseEntity cowNow = byType(left, "minecraft:cow");
            check(cowNow != null && cowNow.decay(0) >= 1F, "a cow skeleton stays once the flesh has gone");
            check(byType(left, "minecraft:villager") == null, "an old skeleton crumbles away");
            CorpseEntity golemNow = byType(left, "minecraft:iron_golem");
            check(golemNow != null && golemNow.arrows().size() == 1, "an arrow shot into a corpse sticks in it");
            wallTest(server);
        });
    }

    /** A mob killed while pushed against a wall must still end up lying down, not propped up. */
    private static void wallTest(MinecraftServer server) {
        for (int y = 0; y < 4; y++) {
            for (int x = 18; x <= 22; x++) level.setBlockAndUpdate(new BlockPos(x, groundY + y, 21), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        }
        Mob victim = spawn(net.minecraft.world.entity.EntityTypes.ZOMBIE, 20, 20);
        victim.snapTo(20.5, groundY, 20.65, 0, 0);
        Mob attacker = spawn(net.minecraft.world.entity.EntityTypes.ZOMBIE, 20, 18);
        victim.hurt(level.damageSources().mobAttack(attacker), 1000F);
        attacker.discard();
        later(server, 120, () -> {
            CorpseEntity c = byType(corpses(new AABB(17, groundY - 2, 17, 24, groundY + 4, 24)), "minecraft:zombie");
            check(c != null, "zombie by the wall leaves a corpse");
            if (c != null) {
                Vector3f up = c.orientation().transform(new Vector3f(0, 1, 0));
                check(up.y < 0.6F, "body killed against a wall still ends up lying down (up y=" + up.y + ")");
            }
            fireTest(server);
        });
    }

    /** Burning to death leaves a charred body; setting a body alight chars it too. */
    private static void fireTest(MinecraftServer server) {
        Mob cow = spawn(net.minecraft.world.entity.EntityTypes.COW, 26, 26);
        cow.igniteForSeconds(5);
        cow.hurt(level.damageSources().onFire(), 1000F);
        CorpseEntity plain = zombieCorpse;
        boolean wasBurnt = plain != null && plain.burnt();
        if (plain != null) {
            plain.setDeathTime(level.getGameTime());
            plain.hurt(level.damageSources().inFire(), 1F);
        }
        later(server, 3, () -> {
            CorpseEntity c = byType(corpses(new AABB(23, groundY - 2, 23, 30, groundY + 4, 30)), "minecraft:cow");
            check(c != null && c.burnt(), "a cow that burns to death leaves a charred body");
            check(c != null && c.decay(0) >= 0.74F && c.decay(0) < 0.9F, "a charred body starts just short of a skeleton (" + (c == null ? -1 : c.decay(0)) + ")");
            check(c != null && c.isOnFire(), "a charred body keeps burning for a moment");
            check(!wasBurnt && plain != null && plain.burnt() && plain.decay(0) >= 0.74F, "setting an old body alight chars it");
            causeTest(server);
        });
    }

    /** Each way of dying leaves its own kind of remains. */
    private static void causeTest(MinecraftServer server) {
        var ds = level.damageSources();
        Object[][] cases = {
                {ds.drown(), com.harold.corpsedecay.DeathCause.DROWNED},
                {ds.freeze(), com.harold.corpsedecay.DeathCause.FROZEN},
                {ds.explosion(null, null), com.harold.corpsedecay.DeathCause.EXPLODED},
                {ds.wither(), com.harold.corpsedecay.DeathCause.WITHERED},
                {ds.fall(), com.harold.corpsedecay.DeathCause.FELL},
                {ds.anvil(null), com.harold.corpsedecay.DeathCause.CRUSHED},
        };
        for (int i = 0; i < cases.length; i++) {
            Mob cow = spawn(net.minecraft.world.entity.EntityTypes.COW, 40 + i * 4, 40);
            cow.hurt((net.minecraft.world.damagesource.DamageSource) cases[i][0], 1000F);
        }
        later(server, 3, () -> {
            int base = (int) Math.max(20, com.harold.corpsedecay.Config.MINUTES_TO_SKELETON.get() * 1200.0);
            for (int i = 0; i < cases.length; i++) {
                com.harold.corpsedecay.DeathCause want = (com.harold.corpsedecay.DeathCause) cases[i][1];
                CorpseEntity c = nearest(corpses(new AABB(37 + i * 4, groundY - 3, 37, 43 + i * 4, groundY + 5, 43)), 40.5 + i * 4, 40.5);
                check(c != null && c.cause() == want, "a cow killed by " + want + " leaves " + want + " remains (" + (c == null ? "none" : c.cause()) + ")");
                if (c == null) continue;
                if (want == com.harold.corpsedecay.DeathCause.FROZEN) check(c.decayTicks() == base * 4, "frozen bodies rot four times slower");
                if (want == com.harold.corpsedecay.DeathCause.WITHERED) check(c.decay(0) >= 0.54F, "withered bodies start as a dried husk");
                if (want == com.harold.corpsedecay.DeathCause.CRUSHED) check(c.squash() < 0.5F, "crushed bodies are flattened");
            }
            later(server, 100, () -> {
                CorpseEntity crushed = nearest(corpses(new AABB(57, groundY - 3, 37, 63, groundY + 5, 43)), 60.5, 40.5);
                if (crushed != null) {
                    Vector3f up = crushed.orientation().transform(new Vector3f(0, 1, 0));
                    check(up.y > 0.9F && crushed.getY() < groundY + 0.5, "a crushed body stays squashed flat where it stood (y=" + crushed.getY() + ")");
                }
                fossilTest(server);
            });
        });
    }

    /** Remains: placed like world generation places them, they last, can be looted and break into bones. */
    private static void fossilTest(MinecraftServer server) {
        var placed = server.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.PLACED_FEATURE);
        for (String f : new String[] {"cave_remains", "surface_remains", "nether_remains", "end_remains", "fossil_bed",
                "ammonite_fossil", "trilobite_fossil", "fish_fossil", "fern_fossil"}) {
            check(placed.containsKey(net.minecraft.resources.Identifier.fromNamespaceAndPath("corpsedecay", f)), f + " placement is loaded");
        }
        var mods = server.registryAccess().lookupOrThrow(net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.BIOME_MODIFIERS);
        for (String m : new String[] {"cave_remains", "surface_remains", "nether_remains", "end_remains", "fossil_beds", "small_fossils"}) {
            check(mods.containsKey(net.minecraft.resources.Identifier.fromNamespaceAndPath("corpsedecay", m)), m + " is added to biomes");
        }
        check(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.get(CorpseKind.REMAINS_MOBS)
                .map(t -> t.size() > 10).orElse(false), "there's a list of mobs whose remains turn up");
        net.minecraft.util.RandomSource rand = net.minecraft.util.RandomSource.create(5);
        EntityType<?>[] mobs = {net.minecraft.world.entity.EntityTypes.COW, net.minecraft.world.entity.EntityTypes.HORSE, net.minecraft.world.entity.EntityTypes.SKELETON, net.minecraft.world.entity.EntityTypes.SNIFFER};
        for (int i = 0; i < mobs.length; i++) {
            BlockPos floor = new BlockPos(40 + i * 5, groundY - 1, 50);
            CorpseEntity r = com.harold.corpsedecay.world.RemainsFeature.placeBody(level, level, floor, mobs[i], rand, i, i == 3 ? 0.4 : 0.1);
            check(r != null, "remains " + i + " made");
            if (r == null) continue;
            if (mobs[i] == net.minecraft.world.entity.EntityTypes.SKELETON) {
                r.giveGear(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new net.minecraft.world.item.ItemStack(Items.IRON_SWORD));
                r.addOldArrow(rand);
                r.addGrowth(net.minecraft.world.level.block.Blocks.BROWN_MUSHROOM, 0.5F, rand);
            }
            level.addFreshEntity(r);
        }
        // whole finds, the way world generation lays them out
        int finds = 0;
        for (int i = 0; i < 3; i++) {
            BlockPos floor = new BlockPos(40 + i * 6, groundY - 1, 58);
            if (com.harold.corpsedecay.world.RemainsFeature.placeRemains(level, level, floor, rand,
                    com.harold.corpsedecay.world.RemainsFeature.Where.SURFACE) != null) finds++;
        }
        check(finds == 3, "whole finds laid out (" + finds + ")");
        final int extra = finds;
        fossilBlockTest(server);
        later(server, 60, () -> {
            List<CorpseEntity> remains = corpses(new AABB(37, groundY - 4, 47, 62, groundY + 6, 53));
            check(remains.size() == 4, "remains stay put (" + remains.size() + ")");
            boolean all = true;
            for (CorpseEntity f : remains) all &= f.kind() == CorpseKind.REMAINS && f.settled();
            check(all, "remains lie still");
            CorpseEntity sniffer = byType(remains, "minecraft:sniffer");
            check(sniffer != null && sniffer.getY() < groundY + sniffer.getBoundingBox().getYsize() / 2 - 0.05,
                    "remains can lie half buried");
            CorpseEntity adventurer = byType(remains, "minecraft:skeleton");
            check(adventurer != null && adventurer.growths().size() == 1 && adventurer.arrows().size() == 1, "remains carry growths and old arrows");
            if (adventurer != null) {
                FakePlayer looter = FakePlayerFactory.getMinecraft(level);
                looter.snapTo(adventurer.getX(), adventurer.getY(), adventurer.getZ() - 1.5);
                com.harold.corpsedecay.corpse.CorpseLoot oldLoot = new com.harold.corpsedecay.corpse.CorpseLoot(adventurer);
                ItemStack sword = ItemStack.EMPTY;
                for (int i = 0; i < oldLoot.getContainerSize(); i++) if (oldLoot.getItem(i).is(Items.IRON_SWORD)) sword = oldLoot.removeItemNoUpdate(i);
                check(sword.is(Items.IRON_SWORD), "an adventurer's sword can be taken off its remains");
            }
            CorpseEntity f = byType(remains, "minecraft:cow");
            if (f != null) {
                FakePlayer p = FakePlayerFactory.getMinecraft(level);
                p.snapTo(f.getX(), f.getY(), f.getZ() - 1.5);
                p.setShiftKeyDown(true);
                f.hurt(level.damageSources().playerAttack(p), 1F);
                p.setShiftKeyDown(false);
                check(f.isRemoved() && !level.getEntitiesOfClass(ItemEntity.class,
                        f.getBoundingBox().inflate(3), it -> it.getItem().is(Items.BONE)).isEmpty(), "breaking remains gives bones");
            }
            mummyAndWhaleTest(server, () -> {
                remainsLeft = 3 + extra + diggers + extraRemains;
                handlingTest(server, () -> limitTest(server));
            });
        });
    }

    /**
     * Bodies left in a swamp or the frozen north mummify; old bog bodies and frozen mummies; whale
     * skeletons on the sea floor and in the desert.
     */
    private static void mummyAndWhaleTest(MinecraftServer server, Runnable then) {
        var placed = server.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.PLACED_FEATURE);
        var mods = server.registryAccess().lookupOrThrow(net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.BIOME_MODIFIERS);
        for (String f : new String[] {"bog_body", "ice_mummy", "whale_fall", "desert_whales"}) {
            check(placed.containsKey(net.minecraft.resources.Identifier.fromNamespaceAndPath("corpsedecay", f)), f + " placement is loaded");
        }
        for (String m : new String[] {"bog_bodies", "ice_mummies", "whale_falls", "desert_whales"}) {
            check(mods.containsKey(net.minecraft.resources.Identifier.fromNamespaceAndPath("corpsedecay", m)), m + " is added to biomes");
        }
        // a strip of swamp and a strip of snowy plains, and animals dying in each
        var src = server.createCommandSourceStack().withSuppressedOutput();
        server.getCommands().performPrefixedCommand(src, "fillbiome 8 " + (groundY - 4) + " -48 19 " + (groundY + 6) + " -38 minecraft:swamp");
        server.getCommands().performPrefixedCommand(src, "fillbiome 24 " + (groundY - 4) + " -48 35 " + (groundY + 6) + " -38 minecraft:snowy_plains");
        check(level.getBiome(new BlockPos(12, groundY, -44)).is(net.minecraft.world.level.biome.Biomes.SWAMP), "the test strip is swamp now");
        for (int cx = -1; cx <= 2; cx++) level.setChunkForced(cx, -3, true); // keep the strip ticking
        spawn(net.minecraft.world.entity.EntityTypes.COW, 11, -44).hurt(level.damageSources().generic(), 1000F);
        Mob burnt = spawn(net.minecraft.world.entity.EntityTypes.COW, 16, -44);
        burnt.igniteForSeconds(5);
        burnt.hurt(level.damageSources().onFire(), 1000F);
        spawn(net.minecraft.world.entity.EntityTypes.VILLAGER, 27, -44).hurt(level.damageSources().generic(), 1000F);
        spawn(net.minecraft.world.entity.EntityTypes.SKELETON, 32, -44).hurt(level.damageSources().generic(), 1000F);
        spawn(net.minecraft.world.entity.EntityTypes.COW, 0, -44).hurt(level.damageSources().generic(), 1000F);
        spawn(net.minecraft.world.entity.EntityTypes.SQUID, -30, -30).hurt(level.damageSources().generic(), 1000F);
        spawn(net.minecraft.world.entity.EntityTypes.SPIDER, -34, -30).hurt(level.damageSources().generic(), 1000F);
        // an old bog body and an old frozen hunter in a lump of ice
        net.minecraft.util.RandomSource rand = net.minecraft.util.RandomSource.create(77);
        CorpseEntity bog = com.harold.corpsedecay.world.MummyFeature.bogBody(level, new BlockPos(38, groundY - 1, -24), rand);
        check(bog != null && bog.mummy() == CorpseEntity.BOG && level.getBlockState(new BlockPos(38, groundY - 1, -24)).is(net.minecraft.world.level.block.Blocks.MUD),
                "a bog body lies in the mud");
        CorpseEntity ice = com.harold.corpsedecay.world.MummyFeature.iceMummy(level, new BlockPos(44, groundY - 1, -30), rand, true);
        int iceBlocks = 0;
        if (ice != null) {
            for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(ice.position()).offset(-4, -3, -4), BlockPos.containing(ice.position()).offset(4, 3, 4))) {
                if (level.getBlockState(p).is(net.minecraft.world.level.block.Blocks.ICE)) iceBlocks++;
            }
        }
        check(ice != null && ice.mummy() == CorpseEntity.ICE && iceBlocks >= 4, "a frozen mummy is melting out of the ice (" + iceBlocks + " ice)");
        if (ice != null) extraRemains++;
        if (bog != null) {
            FakePlayer p = FakePlayerFactory.getMinecraft(level);
            p.snapTo(bog.getX(), bog.getY(), bog.getZ() - 1.5);
            p.setShiftKeyDown(true);
            bog.hurt(level.damageSources().playerAttack(p), 1F);
            p.setShiftKeyDown(false);
            check(bog.isRemoved() && !level.getEntitiesOfClass(ItemEntity.class, bog.getBoundingBox().inflate(3),
                    it -> it.getItem().is(Items.LEATHER)).isEmpty(), "breaking up a mummy gives its dried skin as leather");
        }
        // whales: skeletons lying on the floor, one turned to stone in the sand
        var blue = com.harold.corpsedecay.world.WhaleFeature.seaWhale(level, new BlockPos(25, groundY - 1, -22), net.minecraft.util.RandomSource.create(5),
                com.harold.corpsedecay.world.WhaleFeature.Kind.BLUE, net.minecraft.core.Direction.EAST);
        var sperm = com.harold.corpsedecay.world.WhaleFeature.seaWhale(level, new BlockPos(20, groundY - 1, -12), net.minecraft.util.RandomSource.create(6),
                com.harold.corpsedecay.world.WhaleFeature.Kind.SPERM, net.minecraft.core.Direction.WEST);
        check(blue != null && blue.length() >= 23 && blue.getBoundingBox().getXsize() > 20 && sperm != null
                && sperm.kind() == com.harold.corpsedecay.corpse.WhaleRemainsEntity.SPERM, "whale skeletons lie on the sea floor, full size");
        if (sperm != null) {
            FakePlayer p = FakePlayerFactory.getMinecraft(level);
            p.snapTo(sperm.getX(), sperm.getY(), sperm.getZ() - 3);
            sperm.hurt(level.damageSources().playerAttack(p), 1F);
            boolean stays = !sperm.isRemoved();
            p.setShiftKeyDown(true);
            sperm.hurt(level.damageSources().playerAttack(p), 1F);
            p.setShiftKeyDown(false);
            check(stays && sperm.isRemoved() && !level.getEntitiesOfClass(ItemEntity.class, sperm.getBoundingBox().inflate(3),
                    it -> it.getItem().is(Items.BONE)).isEmpty(), "a whale skeleton stays put until broken up for bones");
        }
        if (blue != null) {
            CompoundTag saved = new CompoundTag();
            saved = com.harold.corpsedecay.Nbt.saveEntity(blue);
            var copy = com.harold.corpsedecay.ModRegistry.WHALE.get().create(level, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);
            com.harold.corpsedecay.Nbt.loadEntity(copy, saved);
            check(copy.length() == blue.length() && copy.seed() == blue.seed() && copy.facing() == blue.facing() && copy.flesh() == blue.flesh(),
                    "a whale skeleton saves and loads");
        }
        var beaked = com.harold.corpsedecay.world.WhaleFeature.seaWhale(level, new BlockPos(30, groundY - 1, -4), net.minecraft.util.RandomSource.create(9),
                com.harold.corpsedecay.world.WhaleFeature.Kind.BEAKED, net.minecraft.core.Direction.NORTH, 0.6F);
        check(beaked != null && beaked.kind() == com.harold.corpsedecay.corpse.WhaleRemainsEntity.BEAKED && beaked.flesh() == 0.6F && beaked.length() < 12,
                "a beaked whale, still with flesh on it");
        for (BlockPos p : BlockPos.betweenClosed(6, groundY + 22, -48, 44, groundY + 24, -12)) {
            level.setBlock(p, (p.getY() == groundY + 24 ? net.minecraft.world.level.block.Blocks.SAND : net.minecraft.world.level.block.Blocks.SANDSTONE).defaultBlockState(), 2);
        }
        int stone = com.harold.corpsedecay.world.WhaleFeature.desertWhale(level, new BlockPos(25, groundY + 24, -30), net.minecraft.util.RandomSource.create(7),
                net.minecraft.core.Direction.SOUTH);
        int fossilBones = 0;
        for (BlockPos p : BlockPos.betweenClosed(6, groundY + 24, -48, 44, groundY + 25, -12)) {
            if (level.getBlockState(p).is(com.harold.corpsedecay.block.FossilBlocks.FOSSIL_BONE.get())) fossilBones++;
        }
        check(stone > 20 && fossilBones > 15, "a stone whale lies half buried in the sand (" + fossilBones + " bones showing)");
        int cells = 0;
        for (int cx = 0; cx < 300; cx++) {
            for (int cz = 0; cz < 300; cz++) {
                if (com.harold.corpsedecay.world.WhaleFeature.graveyard(12345L, cx * com.harold.corpsedecay.world.WhaleFeature.CELL,
                        cz * com.harold.corpsedecay.world.WhaleFeature.CELL)) cells++;
            }
        }
        check(cells > 90000 * 0.02 && cells < 90000 * 0.04, "whale gatherings are rare (" + cells + " of 90000 stretches of sea)");
        later(server, 3, () -> {
            List<CorpseEntity> strip = corpses(new AABB(-4, groundY - 4, -48, 40, groundY + 6, -38));
            CorpseEntity bogCow = nearest(strip, 11.5, -43.5), burntCow = nearest(strip, 16.5, -43.5);
            CorpseEntity iceMan = byType(strip, "minecraft:villager"), skel = byType(strip, "minecraft:skeleton");
            CorpseEntity plainCow = nearest(strip, 0.5, -43.5);
            check(bogCow != null && bogCow.mummy() == CorpseEntity.BOG, "a cow that dies in a swamp turns into a bog body");
            check(burntCow != null && burntCow.burnt() && burntCow.mummy() == 0, "but not if it burnt");
            check(iceMan != null && iceMan.mummy() == CorpseEntity.ICE, "a villager that dies in the snow freeze-dries");
            check(skel != null && skel.mummy() == 0, "a skeleton has no skin to mummify");
            check(plainCow != null && plainCow.mummy() == 0, "a cow that dies on the plains rots as usual");
            long skeletonEnd = (long) (com.harold.corpsedecay.Config.SKELETON_MINUTES.get() * 1200);
            List<CorpseEntity> sea = corpses(new AABB(-40, groundY - 4, -36, -24, groundY + 6, -24));
            squid = byType(sea, "minecraft:squid");
            spider = byType(sea, "minecraft:spider");
            check(squid != null && squid.kind() == CorpseKind.NO_BONES && squid.leavesBeakAndPen(), "a squid rots with no bones but leaves a beak and a pen");
            check(spider != null && spider.kind() == CorpseKind.NO_BONES && !spider.leavesBeakAndPen(), "a spider leaves nothing");
            if (squid != null) squid.setDeathTime(level.getGameTime() - squid.decayTicks() - 5);
            if (spider != null) spider.setDeathTime(level.getGameTime() - spider.decayTicks() - 5);
            if (bogCow != null) bogCow.setDeathTime(level.getGameTime() - bogCow.decayTicks() - skeletonEnd - 5);
            if (plainCow != null) plainCow.setDeathTime(level.getGameTime() - plainCow.decayTicks() - skeletonEnd - 5);
            later(server, 45, () -> {
                List<CorpseEntity> left = corpses(new AABB(-4, groundY - 4, -48, 40, groundY + 6, -38));
                check(bogCow != null && !bogCow.isRemoved() && bogCow.decay(0) >= 1F, "a mummy keeps long after a skeleton would have crumbled");
                check(plainCow != null && plainCow.isRemoved(), "while an ordinary skeleton of the same age has crumbled");
                check(squid != null && !squid.isRemoved() && squid.decay(0) >= 1F, "a squid's beak and pen stay when the rest has rotted away");
                check(spider != null && spider.isRemoved(), "while a spider fades to nothing");
                if (squid != null) squid.discard();
                for (CorpseEntity c : left) if (c.kind() != CorpseKind.REMAINS) c.discard();
                pirateTest(server);
                ghostShipTest(server);
                then.run();
            });
        });
    }

    /** The crews of shipwrecks: dressed as pirates, lying on plank decks, in the right structures. */
    private static void pirateTest(MinecraftServer server) {
        var placed = server.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.PLACED_FEATURE);
        var mods = server.registryAccess().lookupOrThrow(net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.BIOME_MODIFIERS);
        check(placed.containsKey(net.minecraft.resources.Identifier.fromNamespaceAndPath("corpsedecay", "pirate_crew")), "pirate_crew placement is loaded");
        check(mods.containsKey(net.minecraft.resources.Identifier.fromNamespaceAndPath("corpsedecay", "pirate_crews")), "pirate_crews is added to biomes");
        var structures = server.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.STRUCTURE);
        boolean ships = true, others = false;
        for (String id : new String[] {"shipwreck", "shipwreck_beached"}) {
            var s = structures.getValue(net.minecraft.resources.Identifier.fromNamespaceAndPath("minecraft", id));
            ships &= s != null && com.harold.corpsedecay.world.PirateFeature.isShipwreck(structures, s);
        }
        for (String id : new String[] {"village_plains", "ocean_ruin_cold", "mineshaft"}) {
            var s = structures.getValue(net.minecraft.resources.Identifier.fromNamespaceAndPath("minecraft", id));
            others |= s != null && com.harold.corpsedecay.world.PirateFeature.isShipwreck(structures, s);
        }
        check(ships, "both kinds of shipwreck count as ships");
        check(!others, "villages, ocean ruins and mineshafts don't");
        // a plank deck: a ship's worth of crew lies on it, once, however often it is asked for
        int y = groundY;
        for (BlockPos p : BlockPos.betweenClosed(50, y, -60, 60, y, -44)) {
            level.setBlock(p, net.minecraft.world.level.block.Blocks.OAK_PLANKS.defaultBlockState(), 2);
            for (int up = 1; up <= 4; up++) level.setBlock(p.above(up), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
        }
        var box = new net.minecraft.world.level.levelgen.structure.BoundingBox(50, y - 1, -60, 60, y + 4, -44);
        int crew = com.harold.corpsedecay.world.PirateFeature.crewIn(level, List.of(box), null, net.minecraft.util.RandomSource.create(77));
        List<CorpseEntity> sailors = corpses(new AABB(48, y, -62, 62, y + 4, -42));
        check(crew >= 1 && sailors.size() == crew, "a crew lies on the deck (" + crew + " of " + sailors.size() + " bodies)");
        boolean all = true, dressed = false;
        for (CorpseEntity c : sailors) {
            all &= c.kind() == CorpseKind.REMAINS && c.getY() > y && c.getY() < y + 2.5;
            dressed |= !c.equipment(EquipmentSlot.CHEST).isEmpty() || !c.equipment(EquipmentSlot.MAINHAND).isEmpty();
        }
        check(all, "they lie on the planks as old remains");
        check(dressed, "some of them still have their clothes or a weapon");
        // the same ship asked again chunk by chunk puts the same crew in the same spots, no more
        for (CorpseEntity c : sailors) c.discard();
        var rows = new ArrayList<CorpseEntity>();
        for (int cx = 3; cx <= 3; cx++) {
            for (int cz = -4; cz <= -3; cz++) {
                com.harold.corpsedecay.world.PirateFeature.crewIn(level, List.of(box), new net.minecraft.world.level.ChunkPos(cx, cz),
                        net.minecraft.util.RandomSource.create(77));
            }
        }
        rows.addAll(corpses(new AABB(48, y, -62, 62, y + 4, -42)));
        check(rows.size() == crew, "asked a chunk at a time the same crew turns up, no more, no fewer (" + rows.size() + " vs " + crew + ")");
        for (CorpseEntity c : rows) c.discard();
        // the captain: a tricorn, a coat, a cutlass
        CorpseEntity cap = com.harold.corpsedecay.world.PirateFeature.crewMember(level, new BlockPos(55, y, -56),
                net.minecraft.util.RandomSource.create(3), true);
        check(cap != null && cap.equipment(EquipmentSlot.HEAD).is(Items.LEATHER_HELMET) && cap.equipment(EquipmentSlot.CHEST).is(Items.LEATHER_CHESTPLATE)
                && cap.equipment(EquipmentSlot.MAINHAND).is(Items.IRON_SWORD), "the captain has a hat, a coat and a cutlass");
        if (cap != null) cap.discard();
    }

    /** A frozen ghost ship: whole, her crew standing where they froze, the captain's log on the chart table. */
    private static void ghostShipTest(MinecraftServer server) {
        var placed = server.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.PLACED_FEATURE);
        var mods = server.registryAccess().lookupOrThrow(net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.BIOME_MODIFIERS);
        check(placed.containsKey(net.minecraft.resources.Identifier.fromNamespaceAndPath("corpsedecay", "ghost_ship"))
                && mods.containsKey(net.minecraft.resources.Identifier.fromNamespaceAndPath("corpsedecay", "ghost_ships")), "ghost ships sail the frozen oceans");
        int sea = groundY + 30, cx = 150;
        var kinds = com.harold.corpsedecay.world.GhostShipFeature.Kind.values();
        com.harold.corpsedecay.world.GhostShipFeature.Ship ship = null;
        for (int i = 0; i < kinds.length; i++) {
            var kind = kinds[i];
            int cz = 40 + i * 34;
            TestSea.basin(level, cx, sea, cz, 26, 15, 8);
            BlockPos centre = new BlockPos(cx, sea, cz);
            boolean fits = com.harold.corpsedecay.world.GhostShipFeature.fits(level, centre, net.minecraft.core.Direction.EAST, kind);
            var s = com.harold.corpsedecay.world.GhostShipFeature.build(level, centre, net.minecraft.core.Direction.EAST, kind,
                    net.minecraft.util.RandomSource.create(5 + i));
            int deck = sea + 2;
            int sail = 0, ice = 0, standing = 0;
            for (BlockPos p : BlockPos.betweenClosed(cx - 18, deck + 3, cz - 7, cx + 22, deck + 26, cz + 7)) {
                if (level.getBlockState(p).is(net.minecraft.world.level.block.Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.WHITE))) sail++;
            }
            for (BlockPos p : BlockPos.betweenClosed(cx - 22, sea, cz - 12, cx + 22, sea, cz + 12)) {
                if (level.getBlockState(p).is(net.minecraft.world.level.block.Blocks.ICE)) ice++;
            }
            boolean frozen = true;
            for (CorpseEntity c : s.crew()) {
                frozen &= c.kind() == CorpseKind.REMAINS && c.material() == CorpseEntity.ICE_MUMMY;
                if (c.orientation().transform(new Vector3f(0, 1, 0)).y > 0.8F && !c.figurePose().isEmpty()) standing++;
            }
            var book = s.journal().getItem();
            var content = book.get(net.minecraft.core.component.DataComponents.WRITTEN_BOOK_CONTENT);
            boolean log = s.journal().isInvisible() && book.is(Items.WRITTEN_BOOK) && content != null && content.pages().size() >= 9
                    && content.title().raw().contains(s.name()) && content.pages().get(0).raw().getString().contains(kind.name().toLowerCase())
                    && s.journal().survives();
            String what = kind.name().toLowerCase();
            LOG.info("SELFTEST {}: {} hull, {} sail, {} ice, {} crew ({} standing)", what, s.hull(), sail, ice, s.crew().size(), standing);
            check(fits && s.hull() > 60 && sail > 20 && ice > 60, "a " + what + ", whole, under sail, locked in the ice");
            check(s.crew().size() >= 7 && frozen && standing >= 4, "her crew frozen at their posts (" + s.crew().size() + ", " + standing + " standing)");
            check(log, "the " + what + "'s log lies on the chart table");
            if (kind == com.harold.corpsedecay.world.GhostShipFeature.Kind.FRIGATE) {
                int guns = 0, ports = 0;
                for (BlockPos p : BlockPos.betweenClosed(cx - 18, deck - 1, cz - 7, cx + 18, deck + 1, cz + 7)) {
                    if (level.getBlockState(p).is(net.minecraft.world.level.block.Blocks.ANVIL)) guns++;
                    if (level.getBlockState(p).is(net.minecraft.world.level.block.Blocks.DYED_TERRACOTTA.pick(net.minecraft.world.item.DyeColor.BLACK))) ports++;
                }
                check(guns >= 4 && ports >= 10, "a frigate has guns on deck and her gunports (" + guns + " guns, " + ports + " ports)");
            }
            if (kind == com.harold.corpsedecay.world.GhostShipFeature.Kind.GALLEON) {
                check(level.getBlockState(new BlockPos(cx - 14, deck + 8, cz)).is(net.minecraft.world.level.block.Blocks.SPRUCE_PLANKS)
                        && level.getBlockState(new BlockPos(cx - 14, deck + 6, cz)).isAir(), "a galleon has a two-storey stern castle");
            }
            if (kind == com.harold.corpsedecay.world.GhostShipFeature.Kind.MERCHANTMAN) ship = s;
        }
        check(!com.harold.corpsedecay.world.GhostShipFeature.fits(level, new BlockPos(0, groundY, 0), net.minecraft.core.Direction.EAST,
                com.harold.corpsedecay.world.GhostShipFeature.Kind.SLOOP), "but not on dry land");
        CorpseEntity first = ship.crew().get(0);
        CompoundTag saved = new CompoundTag();
        saved = com.harold.corpsedecay.Nbt.saveEntity(first);
        CorpseEntity copy = com.harold.corpsedecay.ModRegistry.CORPSE.get().create(level, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);
        com.harold.corpsedecay.Nbt.loadEntity(copy, saved);
        check(copy.figurePose().equals(first.figurePose()) && copy.orientation().equals(first.orientation(), 1e-4F), "a frozen figure keeps its pose when saved");
        check(first.equipment(EquipmentSlot.HEAD).is(Items.LEATHER_HELMET), "the captain still has his hat on");
    }

    private static CorpseEntity squid, spider;
    private static int remainsLeft;
    private static int diggers;
    private static int extraRemains;

    /** Fossil blocks: every kind of skeleton set into rock, bone beds, trees, nests, trails, a dig site. */
    private static void fossilBlockTest(MinecraftServer server) {
        var placed = server.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.PLACED_FEATURE);
        for (String f : new String[] {"footprint_trail", "cave_footprint_trail", "petrified_tree", "fossil_nest",
                "dig_site", "amber", "amber_mosquito", "scallop_fossil", "shark_tooth_fossil", "crinoid_fossil"}) {
            check(placed.containsKey(net.minecraft.resources.Identifier.fromNamespaceAndPath("corpsedecay", f)), f + " placement is loaded");
        }
        var mods = server.registryAccess().lookupOrThrow(net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.BIOME_MODIFIERS);
        for (String m : new String[] {"footprint_trails", "petrified_trees", "fossil_nests", "dig_sites", "amber"}) {
            check(mods.containsKey(net.minecraft.resources.Identifier.fromNamespaceAndPath("corpsedecay", m)), m + " is added to biomes");
        }
        int y0 = groundY + 12;
        // a block of rock, deepslate at one end, to set every kind of skeleton into
        for (BlockPos p : BlockPos.betweenClosed(-44, y0, -44, -2, y0 + 9, -4)) {
            var rock = p.getX() < -30 ? net.minecraft.world.level.block.Blocks.DEEPSLATE : net.minecraft.world.level.block.Blocks.STONE;
            level.setBlock(p, rock.defaultBlockState(), 2);
        }
        int z = -6, allOk = 0, kinds = 0;
        for (String[] sk : com.harold.corpsedecay.block.FossilShapes.SKELETONS) {
            String[] rows = com.harold.corpsedecay.world.FossilBedFeature.named(sk[0]);
            int want = 0;
            for (String r : rows) want += r.substring(1).replace(" ", "").length();
            int got = com.harold.corpsedecay.world.FossilBedFeature.placeSkeleton(level, new BlockPos(-22, y0 + 5, z),
                    net.minecraft.util.RandomSource.create(1), rows, 0F, 0.75F, net.minecraft.core.Direction.EAST);
            kinds++;
            if (got == want) allOk++;
            else LOG.warn("SELFTEST skeleton {} placed {}/{}", sk[0], got, want);
            z -= 2;
        }
        check(allOk == kinds && kinds >= 15, "every kind of skeleton goes into the rock whole (" + allOk + "/" + kinds + ")");
        int stone = 0, deep = 0, skulls = 0;
        boolean facing = true;
        for (BlockPos p : BlockPos.betweenClosed(-44, y0, -44, -2, y0 + 9, -4)) {
            var st = level.getBlockState(p);
            var key = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(st.getBlock());
            if (key == null || !key.getNamespace().equals("corpsedecay")) continue;
            if (key.getPath().startsWith("stone_")) stone++;
            if (key.getPath().startsWith("deepslate_")) deep++;
            if (key.getPath().endsWith("skull_fossil")) {
                skulls++;
                facing &= st.getValue(com.harold.corpsedecay.block.FossilBlocks.Pointing.FACING) == net.minecraft.core.Direction.EAST;
            }
        }
        check(stone > 0 && deep > 0, "fossils take on the rock they're in (" + stone + " stone, " + deep + " deepslate)");
        check(skulls == kinds && facing, "one skull to each skeleton, pointing the way the head does (" + skulls + ")");
        // varied lengths still make whole animals
        net.minecraft.util.RandomSource vr = net.minecraft.util.RandomSource.create(7);
        boolean varied = false, sound = true;
        for (int i = 0; i < 200; i++) {
            String[] base = com.harold.corpsedecay.world.FossilBedFeature.pick(vr);
            String[] v = com.harold.corpsedecay.world.FossilBedFeature.vary(base, vr);
            if (v[0].length() != base[0].length()) varied = true;
            int sk = 0;
            for (String r : v) for (char ch : r.substring(1).toCharArray()) if ("KHCBG".indexOf(ch) >= 0) sk++;
            sound &= sk == 1;
        }
        check(varied && sound, "skeletons come in different lengths and keep their heads");
        int notInRock = com.harold.corpsedecay.world.FossilBedFeature.placeSkeleton(level, new BlockPos(0, groundY + 40, 0),
                net.minecraft.util.RandomSource.create(1), com.harold.corpsedecay.world.FossilBedFeature.named("tyrant"), 0F, 0.75F);
        check(notInRock == 0, "no fossil skeleton is left hanging in the air");
        // a bone bed, a petrified tree and a nest in a fresh block of stone
        for (BlockPos p : BlockPos.betweenClosed(-44, y0 + 12, -44, -2, y0 + 22, -4)) level.setBlock(p, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 2);
        int bed = com.harold.corpsedecay.world.FossilBedFeature.boneBed(level, new BlockPos(-35, y0 + 17, -12), net.minecraft.util.RandomSource.create(3));
        check(bed > 5, "a bone bed is a jumble of loose bones (" + bed + ")");
        int tree = com.harold.corpsedecay.world.PetrifiedTreeFeature.grow(level, new BlockPos(-25, y0 + 17, -12), net.minecraft.util.RandomSource.create(4), false);
        check(tree >= 4 && level.getBlockState(new BlockPos(-25, y0 + 17, -12)).is(com.harold.corpsedecay.block.FossilBlocks.PETRIFIED_LOG.get()),
                "a petrified trunk lies in the rock (" + tree + ")");
        int eggs = com.harold.corpsedecay.world.FossilNestFeature.nest(level, new BlockPos(-12, y0 + 15, -25), net.minecraft.util.RandomSource.create(5));
        int eggBlocks = 0;
        for (BlockPos p : BlockPos.betweenClosed(-13, y0 + 16, -26, -11, y0 + 16, -24)) {
            if (level.getBlockState(p).is(com.harold.corpsedecay.block.FossilBlocks.FOSSIL_EGG.get())) eggBlocks++;
        }
        check(eggs > 0 && eggBlocks > 0, "a buried nest holds stone eggs (" + eggs + " eggs)");
        // footprints across a bare rock floor
        for (BlockPos p : BlockPos.betweenClosed(56, groundY - 1, -30, 80, groundY - 1, -20)) level.setBlock(p, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 2);
        int prints = com.harold.corpsedecay.world.FootprintTrailFeature.trail(level, new BlockPos(58, groundY - 1, -25), net.minecraft.util.RandomSource.create(6),
                net.minecraft.core.Direction.EAST, 8);
        check(prints >= 6, "a trail of footprints crosses the rock (" + prints + ")");
        // a dig site
        BlockPos digAt = new BlockPos(30, groundY, -40);
        boolean dug = com.harold.corpsedecay.world.DigSiteFeature.dig(level, digAt, net.minecraft.util.RandomSource.create(8), net.minecraft.core.Direction.EAST, false);
        int chests = 0, suspicious = 0, ladders = 0, wallBones = 0;
        for (BlockPos p : BlockPos.betweenClosed(20, groundY - 8, -44, 40, groundY + 3, -32)) {
            var st = level.getBlockState(p);
            if (st.is(net.minecraft.world.level.block.Blocks.CHEST)) chests++;
            if (st.is(net.minecraft.world.level.block.Blocks.SUSPICIOUS_GRAVEL) || st.is(net.minecraft.world.level.block.Blocks.SUSPICIOUS_SAND)) suspicious++;
            if (st.is(net.minecraft.world.level.block.Blocks.LADDER)) ladders++;
            var key = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(st.getBlock());
            if (key != null && key.getNamespace().equals("corpsedecay") && key.getPath().endsWith("_fossil")) wallBones++;
        }
        diggers = corpses(new AABB(20, groundY - 8, -44, 40, groundY + 3, -32)).size();
        check(dug && chests == 1 && ladders > 0 && wallBones > 3, "a dig site: pit, ladder, chest and a skeleton in the wall ("
                + chests + " chest, " + ladders + " ladder, " + wallBones + " bones, " + suspicious + " suspicious)");
        // mining
        var block = com.harold.corpsedecay.block.FossilBlocks.get(com.harold.corpsedecay.block.FossilBlocks.Host.TERRACOTTA, "shark_tooth");
        BlockPos at = new BlockPos(-10, y0 + 30, -5);
        level.setBlock(at, block.defaultBlockState(), 2);
        var drops = net.minecraft.world.level.block.Block.getDrops(block.defaultBlockState(), level, at, null, null,
                new net.minecraft.world.item.ItemStack(Items.IRON_PICKAXE));
        check(drops.size() == 1 && drops.get(0).is(block.asItem()), "mining a fossil block gives the fossil (" + drops + ")");
        check(block.defaultBlockState().is(net.minecraft.tags.BlockTags.MINEABLE_WITH_PICKAXE), "fossil blocks are mined with a pickaxe");
        var three = com.harold.corpsedecay.block.FossilBlocks.FOSSIL_EGG.get().defaultBlockState().setValue(com.harold.corpsedecay.block.FossilEggBlock.EGGS, 3);
        var eggDrops = net.minecraft.world.level.block.Block.getDrops(three, level, at, null, null, new net.minecraft.world.item.ItemStack(Items.IRON_PICKAXE));
        check(eggDrops.size() == 1 && eggDrops.get(0).getCount() == 3, "a clutch of three eggs gives three eggs (" + eggDrops + ")");
        check(com.harold.corpsedecay.block.FossilBlocks.pieces().size() >= 30, "lots of kinds of fossil (" + com.harold.corpsedecay.block.FossilBlocks.pieces().size() + ")");
        cambrianAndNeolithicTest(server, y0);
    }

    /** Every rock formation, laid into a block of stone up in the air, and a tar pit. */
    private static void formationTest(MinecraftServer server) {
        var placed = server.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.PLACED_FEATURE);
        var mods = server.registryAccess().lookupOrThrow(net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.BIOME_MODIFIERS);
        var all = com.harold.corpsedecay.world.FormationFeature.Formation.values();
        int good = 0;
        for (int i = 0; i < all.length; i++) {
            var f = all[i];
            check(placed.containsKey(net.minecraft.resources.Identifier.fromNamespaceAndPath("corpsedecay", f.id()))
                    && mods.containsKey(net.minecraft.resources.Identifier.fromNamespaceAndPath("corpsedecay", "formation_" + f.id())), f.id() + " generates in its biomes");
            int cx = -32 + (i % 3) * 30, cz = -32 + ((i / 3) % 3) * 30, cy = groundY + 70 + (i / 9) * 22;
            for (BlockPos p : BlockPos.betweenClosed(cx - 12, cy - 9, cz - 12, cx + 12, cy + 9, cz + 12)) {
                level.setBlock(p, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 2);
            }
            var r = com.harold.corpsedecay.world.FormationFeature.lay(level, new BlockPos(cx, cy, cz), net.minecraft.util.RandomSource.create(20 + i), f, 10, 5, 10);
            int stoneLeft = 0;
            for (BlockPos p : BlockPos.betweenClosed(cx - 3, cy - 2, cz - 3, cx + 3, cy + 2, cz + 3)) {
                if (level.getBlockState(p).is(net.minecraft.world.level.block.Blocks.STONE)) stoneLeft++;
            }
            boolean ok = r.rock() > 1500 && r.fossils() >= 3 && stoneLeft < 10;
            LOG.info("SELFTEST formation {}: {} rock, {} fossils, {} stone left in the middle", f.id(), r.rock(), r.fossils(), stoneLeft);
            if (ok) good++;
        }
        check(good == all.length, "every formation lays down its layers and fossils (" + good + "/" + all.length + ")");
        check(com.harold.corpsedecay.block.FossilBlocks.has(com.harold.corpsedecay.block.FossilBlocks.Host.SHALE, "opabinia")
                && !com.harold.corpsedecay.block.FossilBlocks.has(com.harold.corpsedecay.block.FossilBlocks.Host.CHALK, "opabinia")
                && com.harold.corpsedecay.block.FossilBlocks.has(com.harold.corpsedecay.block.FossilBlocks.Host.PERMAFROST, "tusk"),
                "each rock holds the fossils of its time");
        var flint = net.minecraft.world.level.block.Block.getDrops(com.harold.corpsedecay.block.FossilBlocks.CHALK_FLINT.get().defaultBlockState(),
                level, new BlockPos(0, groundY + 100, 0), null, null, new net.minecraft.world.item.ItemStack(Items.IRON_PICKAXE));
        check(!flint.isEmpty() && flint.get(0).is(Items.FLINT), "chalk gives up its flint (" + flint + ")");
        var coal = net.minecraft.world.level.block.Block.getDrops(com.harold.corpsedecay.block.FossilBlocks.COAL_SEAM.get().defaultBlockState(),
                level, new BlockPos(0, groundY + 100, 0), null, null, new net.minecraft.world.item.ItemStack(Items.IRON_PICKAXE));
        check(!coal.isEmpty() && coal.get(0).is(Items.COAL), "coal seams give coal (" + coal + ")");
        check(new net.minecraft.world.item.ItemStack(com.harold.corpsedecay.block.FossilBlocks.LIGNITE.get())
                        .has(net.minecraft.core.component.DataComponents.COOKING_FUEL),
                "lignite burns");
        int animals = com.harold.corpsedecay.world.TarPitFeature.pit(level, new BlockPos(-20, groundY, 0), net.minecraft.util.RandomSource.create(30));
        check(animals > 0 && level.getBlockState(new BlockPos(-20, groundY - 1, 0)).is(com.harold.corpsedecay.block.FossilBlocks.TAR.get()),
                "a tar pit with animals caught in it (" + animals + ")");
        extraRemains += animals;
    }

    /** The Cambrian beds deep down, and the Stone Age sites. */
    private static void cambrianAndNeolithicTest(MinecraftServer server, int y0) {
        var placed = server.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.PLACED_FEATURE);
        for (String f : new String[] {"cambrian_bed", "opabinia_fossil", "hallucigenia_fossil", "painted_cave", "stone_circle", "dolmen", "barrow", "bone_hut"}) {
            check(placed.containsKey(net.minecraft.resources.Identifier.fromNamespaceAndPath("corpsedecay", f)), f + " placement is loaded");
        }
        var mods = server.registryAccess().lookupOrThrow(net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.BIOME_MODIFIERS);
        for (String m : new String[] {"cambrian_fossils", "painted_caves", "neolithic_sites", "bone_huts"}) {
            check(mods.containsKey(net.minecraft.resources.Identifier.fromNamespaceAndPath("corpsedecay", m)), m + " is added to biomes");
        }
        // a Cambrian bed, and an anomalocaris, in a fresh block of deepslate
        for (BlockPos p : BlockPos.betweenClosed(-44, y0 + 32, -44, -2, y0 + 38, -4)) level.setBlock(p, net.minecraft.world.level.block.Blocks.DEEPSLATE.defaultBlockState(), 2);
        int bed = com.harold.corpsedecay.world.CambrianBedFeature.bed(level, new BlockPos(-30, y0 + 35, -20), net.minecraft.util.RandomSource.create(9));
        check(bed > 6, "a Cambrian bed is crowded with sea creatures (" + bed + ")");
        BlockPos head = new BlockPos(-10, y0 + 35, -30);
        int anomalo = com.harold.corpsedecay.world.CambrianBedFeature.anomalocaris(level, head, net.minecraft.util.RandomSource.create(2));
        var hs = level.getBlockState(head);
        boolean whole = anomalo == 2 && hs.getBlock() == com.harold.corpsedecay.block.FossilBlocks.get(com.harold.corpsedecay.block.FossilBlocks.Host.DEEPSLATE, "anomalocaris_head")
                && level.getBlockState(head.relative(hs.getValue(com.harold.corpsedecay.block.FossilBlocks.Pointing.FACING).getOpposite())).getBlock()
                == com.harold.corpsedecay.block.FossilBlocks.get(com.harold.corpsedecay.block.FossilBlocks.Host.DEEPSLATE, "anomalocaris_tail");
        check(whole, "an anomalocaris lies whole, its tail behind its head");
        // a painted cave: a hollow sealed in stone
        for (BlockPos p : BlockPos.betweenClosed(-44, y0 + 42, -44, -30, y0 + 50, -30)) level.setBlock(p, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 2);
        for (BlockPos p : BlockPos.betweenClosed(-40, y0 + 44, -40, -34, y0 + 47, -34)) level.setBlock(p, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
        int paintings = com.harold.corpsedecay.world.NeolithicFeature.paintedCave(level, new BlockPos(-37, y0 + 45, -37), net.minecraft.util.RandomSource.create(10));
        check(paintings >= 3, "a cave wall gets painted (" + paintings + ")");
        // the sites on the surface
        net.minecraft.util.RandomSource nr = net.minecraft.util.RandomSource.create(11);
        boolean circle = com.harold.corpsedecay.world.NeolithicFeature.stoneCircle(level, new BlockPos(-34, groundY, 36), nr, true);
        int standing = 0;
        for (BlockPos p : BlockPos.betweenClosed(-44, groundY, 26, -24, groundY + 4, 46)) {
            var st = level.getBlockState(p);
            if (st.is(net.minecraft.world.level.block.Blocks.STONE) || st.is(net.minecraft.world.level.block.Blocks.ANDESITE) || st.is(net.minecraft.world.level.block.Blocks.COBBLESTONE)
                    || st.is(net.minecraft.world.level.block.Blocks.MOSSY_COBBLESTONE) || st.is(net.minecraft.world.level.block.Blocks.TUFF)) standing++;
        }
        check(circle && standing >= 12, "a ring of standing stones (" + standing + " stone blocks)");
        boolean barrow = com.harold.corpsedecay.world.NeolithicFeature.barrow(level, new BlockPos(-12, groundY, 40), nr, net.minecraft.core.Direction.EAST);
        int chests = 0, pots = 0, grass = 0;
        for (BlockPos p : BlockPos.betweenClosed(-20, groundY - 3, 34, -4, groundY + 5, 46)) {
            var st = level.getBlockState(p);
            if (st.is(net.minecraft.world.level.block.Blocks.CHEST)) chests++;
            if (st.is(net.minecraft.world.level.block.Blocks.DECORATED_POT)) pots++;
            if (st.is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK) && p.getY() > groundY) grass++;
        }
        check(barrow && chests == 1 && pots == 2 && grass > 20, "a barrow: a grassy mound over a chamber with grave goods ("
                + chests + " chest, " + pots + " pots, " + grass + " grass)");
        boolean hut = com.harold.corpsedecay.world.NeolithicFeature.boneHut(level, new BlockPos(-12, groundY, 22), nr, net.minecraft.core.Direction.NORTH);
        int bones = 0;
        boolean hearth = level.getBlockState(new BlockPos(-12, groundY, 22)).is(net.minecraft.world.level.block.Blocks.CAMPFIRE);
        for (BlockPos p : BlockPos.betweenClosed(-16, groundY, 18, -8, groundY + 3, 26)) {
            if (level.getBlockState(p).is(net.minecraft.world.level.block.Blocks.BONE_BLOCK)) bones++;
        }
        check(hut && hearth && bones > 15, "a mammoth-bone hut round a hearth (" + bones + " bones)");
        boolean dolmen = com.harold.corpsedecay.world.NeolithicFeature.dolmen(level, new BlockPos(-26, groundY, 14), nr);
        check(dolmen && !level.getBlockState(new BlockPos(-26, groundY + 2, 14)).isAir(), "a dolmen's capstone stands on its stones");
        for (CorpseEntity c : corpses(new AABB(-48, groundY - 10, -48, 0, groundY + 20, 48))) {
            if (c.kind() == CorpseKind.REMAINS) extraRemains++;
        }
        // things of the time
        check(new net.minecraft.world.item.ItemStack(com.harold.corpsedecay.block.FossilBlocks.FLINT_HAND_AXE.get())
                .has(net.minecraft.core.component.DataComponents.TOOL), "a flint hand axe is an axe");
        var recipes = server.getRecipeManager();
        for (String r : new String[] {"flint_hand_axe", "bone_flute", "red_dye_from_ochre"}) {
            check(recipes.byKey(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.RECIPE,
                    net.minecraft.resources.Identifier.fromNamespaceAndPath("corpsedecay", r))).isPresent(), r + " can be crafted");
        }
        formationTest(server);
        check(com.harold.corpsedecay.block.FossilBlocks.pieces(com.harold.corpsedecay.block.FossilBlocks.CAMBRIAN).size() == 10
                && com.harold.corpsedecay.block.FossilBlocks.pieces(com.harold.corpsedecay.block.FossilBlocks.PAINTING).size() == 7,
                "ten Cambrian fossils and seven cave paintings");
    }

    /** 0.9: drops kept in the body, pinned by an arrow, dragged, led, tied, hung, bagged. */
    private static void handlingTest(MinecraftServer server, Runnable then) {
        int bx = 70, bz = 70;
        FakePlayer p = FakePlayerFactory.getMinecraft(level);
        // drops stay in the body
        Mob chicken = spawn(net.minecraft.world.entity.EntityTypes.CHICKEN, bx, bz);
        p.snapTo(bx, groundY, bz - 2);
        chicken.hurt(level.damageSources().playerAttack(p), 1000F);
        // pinned to a wall: a stone wall at z = bz + 13, a zombie just in front, shot from the front
        for (int y = 0; y < 4; y++) for (int dx = -2; dx <= 2; dx++) level.setBlockAndUpdate(new BlockPos(bx + dx, groundY + y, bz + 13), Blocks.STONE.defaultBlockState());
        net.minecraft.world.entity.monster.zombie.Zombie pinned = spawn(net.minecraft.world.entity.EntityTypes.ZOMBIE, bx, bz + 12.15);
        pinned.setBaby(false); // a baby is too short for the arrow
        pinned.setNoAi(true);
        pinned.setHealth(1F);
        Arrow arrow = new Arrow(level, bx + 0.5, groundY + 1.3, bz + 8, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW), null);
        arrow.shoot(0, 0, 1, 3F, 0F);
        arrow.setBaseDamage(20);
        level.addFreshEntity(arrow);
        later(server, 30, () -> {
            List<CorpseEntity> near = corpses(new AABB(bx - 8, groundY - 3, bz - 8, bx + 8, groundY + 6, bz + 20));
            CorpseEntity chickenBody = byType(near, "minecraft:chicken");
            boolean kept = chickenBody != null && chickenBody.stored().stream().anyMatch(st -> st.is(Items.CHICKEN));
            check(kept, "a chicken's raw chicken stays inside its body");
            check(level.getEntitiesOfClass(ItemEntity.class, new AABB(bx - 3, groundY - 2, bz - 3, bx + 3, groundY + 3, bz + 3),
                    it -> it.getItem().is(Items.CHICKEN)).isEmpty(), "nothing spills on the ground");
            CorpseEntity pin = byType(near, "minecraft:zombie");
            check(pin != null && pin.state() == CorpseEntity.PINNED, "a zombie shot against a wall is pinned to it ("
                    + (pin == null ? "no body" : "state " + pin.state()) + ")");
            if (pin != null) {
                org.joml.Vector3f up = pin.orientation().transform(new org.joml.Vector3f(0, 1, 0));
                check(up.y > 0.9F && pin.getZ() > bz + 12 && pin.getY() > groundY + 0.8, "the pinned body hangs upright against the wall");
                pin.hurt(level.damageSources().playerAttack(p), 2F);
                check(pin.state() == CorpseEntity.FREE && !pin.settled(), "hitting it pulls it off the wall and it falls");
            }
            // dragging by hand: the body follows the player
            Mob z2 = spawn(net.minecraft.world.entity.EntityTypes.ZOMBIE, bx + 6, bz);
            z2.hurt(level.damageSources().generic(), 1000F);
            later(server, 60, () -> {
                CorpseEntity body = nearest(corpses(new AABB(bx + 2, groundY - 3, bz - 4, bx + 10, groundY + 4, bz + 4)), bx + 6, bz);
                check(body != null, "a body to drag");
                if (body == null) {
                    then.run();
                    return;
                }
                p.snapTo(bx + 6, groundY, bz - 1);
                body.startDrag(p, false);
                check(body.holder() == p.getId() && !body.settled(), "sneak + right click grabs the body");
                Vec3 start = body.position();
                for (int i = 0; i < 40; i++) {
                    p.snapTo(bx + 6, groundY, bz - 1 - i * 0.15);
                    body.tick();
                }
                double moved = start.distanceTo(body.position());
                check(moved > 3.0, String.format("the body is dragged along (%.1f blocks)", moved));
                body.stopDrag(false);
                check(body.holder() == -1, "letting go");
                // on a lead, then tied to a fence that has room below it: it hangs
                BlockPos post = new BlockPos(bx + 10, groundY + 3, bz - 6);
                level.setBlockAndUpdate(post.east(), Blocks.STONE.defaultBlockState());
                level.setBlockAndUpdate(post, Blocks.OAK_FENCE.defaultBlockState());
                body.startDrag(p, true);
                check(body.roped(), "a lead ties onto the body");
                p.snapTo(bx + 9, groundY, bz - 4);
                for (int i = 0; i < 20; i++) body.tick();
                check(body.tieTo(post, p) && body.state() == CorpseEntity.HANGING, "tied to a high fence, the body hangs from it");
                check(body.getY() < post.getY() && Math.abs(body.getX() - (post.getX() + 0.5)) < 0.1 && body.figurePose().contains("right_arm"),
                        "it hangs under the knot by its wrists");
                // a fence on the ground: tied standing against the post
                Mob z3 = spawn(net.minecraft.world.entity.EntityTypes.ZOMBIE, bx + 14, bz);
                z3.hurt(level.damageSources().generic(), 1000F);
                BlockPos low = new BlockPos(bx + 14, groundY, bz - 3);
                level.setBlockAndUpdate(low, Blocks.OAK_FENCE.defaultBlockState());
                later(server, 60, () -> {
                    CorpseEntity b3 = nearest(corpses(new AABB(bx + 11, groundY - 3, bz - 4, bx + 17, groundY + 4, bz + 4)), bx + 14, bz);
                    if (b3 != null) {
                        p.snapTo(bx + 14, groundY, bz);
                        b3.startDrag(p, true);
                        check(b3.tieTo(low, p) && b3.state() == CorpseEntity.TIED, "tied to a fence post on the ground");
                        org.joml.Vector3f up = b3.orientation().transform(new org.joml.Vector3f(0, 1, 0));
                        check(up.y > 0.9F && Math.abs(b3.getY() - b3.bodyHeight() / 2 - groundY) < 0.2, "it stands tied against the post");
                    } else check(false, "a body to tie to a post");
                    // break the high fence: the hanging body falls and its lead drops
                    level.setBlockAndUpdate(post, Blocks.AIR.defaultBlockState());
                    later(server, 25, () -> {
                        check(body.state() == CorpseEntity.FREE, "when the fence goes, the body comes down");
                        check(!level.getEntitiesOfClass(ItemEntity.class, body.getBoundingBox().inflate(4), it -> it.getItem().is(Items.LEAD)).isEmpty(),
                                "and its lead drops");
                        // body bag
                        ItemStack bag = new ItemStack(com.harold.corpsedecay.ModRegistry.BODY_BAG.get());
                        long died = body.deathTime();
                        check(com.harold.corpsedecay.item.BodyBagItem.bag(bag, body, p) && body.isRemoved()
                                && com.harold.corpsedecay.item.BodyBagItem.bodies(bag).size() == 1, "a body goes into the body bag");
                        later(server, 40, () -> {
                            p.setItemInHand(InteractionHand.MAIN_HAND, bag);
                            BlockPos ground = new BlockPos(bx + 4, groundY - 1, bz + 4);
                            bag.useOn(new net.minecraft.world.item.context.UseOnContext(p, InteractionHand.MAIN_HAND,
                                    new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(ground).add(0, 0.5, 0), net.minecraft.core.Direction.UP, ground, false)));
                            CorpseEntity out = nearest(corpses(new AABB(bx, groundY - 2, bz, bx + 8, groundY + 5, bz + 8)), bx + 4, bz + 4);
                            check(out != null && out.mobType().equals("minecraft:zombie") && com.harold.corpsedecay.item.BodyBagItem.bodies(bag).isEmpty(),
                                    "it can be laid down again");
                            check(out != null && out.deathTime() >= died + 39, "it didn't rot while in the bag");
                            then.run();
                        });
                    });
                });
            });
        });
    }

    private static void limitTest(MinecraftServer server) {
        int max = com.harold.corpsedecay.Config.MAX_CORPSES.get();
        for (int i = 0; i < max + 8; i++) {
            Mob chicken = spawn(net.minecraft.world.entity.EntityTypes.CHICKEN, 30 + (i % 10) * 2, 30 + (i / 10) * 2);
            chicken.hurt(level.damageSources().generic(), 1000F);
        }
        later(server, 3, () -> {
            int count = corpses(new AABB(-100, groundY - 10, -100, 100, groundY + 20, 100)).size();
            int fossilsLeft = 0;
            for (CorpseEntity c : corpses(new AABB(-100, groundY - 10, -100, 100, groundY + 20, 100))) {
                if (c.kind() == CorpseKind.REMAINS) fossilsLeft++;
            }
            check(count - fossilsLeft <= max, "no more than " + max + " corpses at once (" + (count - fossilsLeft) + ")");
            check(fossilsLeft == remainsLeft, "remains don't count towards the limit and never crumble (" + fossilsLeft + " left of " + remainsLeft + ")");
            for (CorpseEntity c : corpses(new AABB(-100, groundY - 10, -100, 100, groundY + 20, 100))) c.discard();
            finish(server);
        });
    }

    private static final List<Object[]> SCHEDULED = new ArrayList<>();

    private static void later(MinecraftServer server, int ticks, Runnable r) {
        final int at = tick + ticks;
        SCHEDULED.add(new Object[] {at, r});
    }

    @SubscribeEvent
    public static void onTickScheduled(net.neoforged.neoforge.event.tick.ServerTickEvent.Post e) {
        for (Object[] s : new ArrayList<>(SCHEDULED)) {
            if ((int) s[0] <= tick) {
                SCHEDULED.remove(s);
                try {
                    ((Runnable) s[1]).run();
                } catch (Throwable t) {
                    LOG.error("SELFTEST crashed", t);
                    failures++;
                    finish(ServerLifecycleHooks.getCurrentServer());
                }
            }
        }
    }

    private static void finish(MinecraftServer server) {
        if (done) return;
        done = true;
        LOG.info("SELFTEST {} passed, {} failed", passes, failures);
        LOG.info(failures == 0 ? "SELFTEST PASS" : "SELFTEST FAILED");
        server.halt(false);
    }

    private static List<CorpseEntity> corpses(AABB box) {
        return level.getEntitiesOfClass(CorpseEntity.class, box, c -> !c.isRemoved());
    }

    private static CorpseEntity nearest(List<CorpseEntity> list, double x, double z) {
        CorpseEntity best = null;
        double bd = Double.MAX_VALUE;
        for (CorpseEntity c : list) {
            double d = (c.getX() - x) * (c.getX() - x) + (c.getZ() - z) * (c.getZ() - z);
            if (d < bd) {
                bd = d;
                best = c;
            }
        }
        return best;
    }

    private static CorpseEntity byType(List<CorpseEntity> list, String type) {
        for (CorpseEntity c : list) if (c.mobType().equals(type)) return c;
        return null;
    }

    private static CorpseKind kindOf(List<CorpseEntity> list, String type) {
        CorpseEntity c = byType(list, type);
        return c == null ? null : c.kind();
    }

    private static List<ItemEntity> items(Item item) {
        return level.getEntitiesOfClass(ItemEntity.class, new AABB(-20, groundY - 5, -20, 20, groundY + 10, 20),
                i -> i.getItem().is(item));
    }

    @SuppressWarnings("unused")
    private static boolean alive(LivingEntity e) {
        return e != null && e.isAlive();
    }
}
