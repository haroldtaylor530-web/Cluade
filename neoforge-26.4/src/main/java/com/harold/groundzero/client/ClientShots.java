package com.harold.groundzero.client;

import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;

import com.harold.groundzero.blast.BlastManager;
import com.harold.groundzero.entity.BombEntity;
import com.harold.groundzero.weapon.Fuze;
import com.harold.groundzero.weapon.Weapon;
import com.mojang.logging.LogUtils;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;

/**
 * CI only (-Dgroundzero.clienttest=true): builds a town, a forest and people around ground zero,
 * sets off Little Boy 580 m up as at Hiroshima, and photographs every effect: the flash, the
 * fireball, the cloud as it climbs, the shock arriving, scorched ground, flash shadows, wrecked
 * houses, flattened and bent trees and the ash. Then a ground burst for the crater.
 */
public final class ClientShots {
    private static final Logger LOG = LogUtils.getLogger();
    private static int ticks = -1;
    private static boolean planned;
    private static final List<Step> steps = new ArrayList<>();
    /** ground height at each place, filled in as they are built */
    private static final java.util.Map<String, Integer> ground = new java.util.HashMap<>();

    private record Step(int at, Runnable run) {
    }

    private ClientShots() {
    }

    @SubscribeEvent
    public static void onTick(net.neoforged.neoforge.client.event.ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.getSingleplayerServer() == null) return;
        ticks++;
        if (!planned) {
            planned = true;
            plan();
        }
        for (Step s : new ArrayList<>(steps)) {
            if (s.at <= ticks) {
                steps.remove(s);
                try {
                    s.run.run();
                } catch (Throwable t) {
                    LOG.error("CLIENTTEST step failed", t);
                }
            }
        }
    }

    private static void at(int t, Runnable r) {
        steps.add(new Step(t, r));
    }

    private static void server(Runnable r) {
        Minecraft.getInstance().getSingleplayerServer().execute(r);
    }

    private static ServerLevel level() {
        return Minecraft.getInstance().getSingleplayerServer().overworld();
    }

    private static ServerPlayer player() {
        return Minecraft.getInstance().getSingleplayerServer().getPlayerList().getPlayers().get(0);
    }

    private static void camera(double x, double y, double z, float yaw, float pitch) {
        server(() -> {
            ServerPlayer p = player();
            p.setGameMode(GameType.SPECTATOR);
            p.teleportTo(level(), x, y, z, java.util.Set.of(), yaw, pitch, true);
        });
    }

    private static void lookAt(double x, double y, double z, double tx, double ty, double tz) {
        double dx = tx - x, dy = ty - y, dz = tz - z;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        camera(x, y, z, yaw, pitch);
    }

    private static void shot(String name) {
        Minecraft mc = Minecraft.getInstance();
        int n = 0;
        for (var e : mc.level.entitiesForRendering()) if (e instanceof com.harold.groundzero.entity.FlashShadowEntity) n++;
        LOG.info("CLIENTTEST {} flash shadows visible to the client: {}", name, n);
        Screenshot.grab(mc.gameDirectory, name + ".png", mc.gameRenderer.mainRenderTarget(), 1, c -> LOG.info("CLIENTTEST screenshot {}", name));
    }

    private static int g(String place) {
        return ground.getOrDefault(place, 64);
    }

    private static int groundAt(int x, int z) {
        return level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
    }

    private static void cmd(String c) {
        var s = level().getServer();
        s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withSuppressedOutput(), c);
    }

    private static void set(int x, int y, int z, BlockState s) {
        level().setBlockAndUpdate(new BlockPos(x, y, z), s);
    }

    private static Mob mob(EntityType<? extends Mob> type, double x, double y, double z, float yaw) {
        Mob m = type.create(level(), EntitySpawnReason.TRIGGERED);
        m.snapTo(x, y, z, yaw, 0);
        m.setYHeadRot(yaw);
        m.yBodyRot = yaw;
        m.setNoAi(true);
        m.setPersistenceRequired();
        level().addFreshEntity(m);
        return m;
    }

    // ---- the plan ----------------------------------------------------------------------------------------
    private static void plan() {
        if (Boolean.getBoolean("groundzero.trinityshots")) {
            trinityPlan();
            return;
        }
        int t = 40;
        at(t, () -> server(() -> {
            ServerLevel level = level();
            GameRules rules = level.getGameRules();
            rules.set(GameRules.SPAWN_MOBS, false, level.getServer());
            rules.set(GameRules.ADVANCE_TIME, false, level.getServer());
            rules.set(GameRules.ADVANCE_WEATHER, false, level.getServer());
            cmd("time set noon");
            level.getServer().setWeatherParameters(6000, 0, false, false);
        }));
        t += 10;
        // 1: the arsenal, well away from everything
        final int mx = 30000, mz = 0;
        at(t, () -> camera(mx, 200, mz - 10, 0, 30));
        t += 80;
        at(t, () -> server(() -> {
            int gy = groundAt(mx, mz);
            ground.put("museum", gy);
            for (int x = mx - 4; x <= mx + 46; x++) for (int z = mz - 4; z <= mz + 6; z++) {
                set(x, gy, z, Blocks.SMOOTH_STONE.defaultBlockState());
                for (int y = gy + 1; y < gy + 12; y++) set(x, y, z, Blocks.AIR.defaultBlockState());
            }
            double x = mx;
            for (Weapon w : Weapon.LIST) {
                BombEntity b = BombEntity.create(level(), w, Fuze.factory(w));
                b.snapTo(x + Math.max(w.diameter(), 0.4) / 2, gy + 1, mz + 1 + (w.kind() == Weapon.Kind.DEVICE ? 0 : w.length() / 2), 0, 0);
                level().addFreshEntity(b);
                x += (w.kind() == Weapon.Kind.DEVICE ? w.diameter() : w.diameter()) + 1.4;
            }
        }));
        t += 60;
        at(t, () -> lookAt(mx + 14, g("museum") + 9, mz - 11, mx + 14, g("museum") + 1, mz + 3));
        t += 60;
        at(t, () -> shot("01_arsenal"));
        at(t + 2, () -> lookAt(mx - 2, g("museum") + 3, mz - 3, mx + 4, g("museum") + 0.8, mz + 2.5));
        t += 50;
        at(t, () -> shot("02_little_boy_fat_man"));
        at(t + 2, () -> lookAt(mx + 4, g("museum") + 4.5, mz - 5, mx + 11, g("museum") + 1, mz + 4));
        t += 50;
        at(t, () -> shot("03_mk17_tsar_bomba"));
        at(t + 2, () -> lookAt(mx + 19, g("museum") + 2.5, mz - 3, mx + 23, g("museum") + 0.5, mz + 1.5));
        t += 50;
        at(t, () -> shot("04_modern_and_tactical"));
        // a B83 coming down on its parachute
        at(t + 2, () -> server(() -> {
            BombEntity b = BombEntity.create(level(), Weapon.B83, new Fuze(Fuze.Mode.LAYDOWN, 1200, 0, 600, false, false));
            b.snapTo(mx + 20, g("museum") + 120, mz + 30, 0, 0);
            b.release(new Vec3(0.5, 0, 0));
            level().addFreshEntity(b);
        }));
        at(t + 120, () -> server(() -> {
            for (var e : level().getEntitiesOfClass(BombEntity.class, new net.minecraft.world.phys.AABB(mx - 20, -64, mz, mx + 200, 400, mz + 80))) {
                lookAt(e.getX() - 14, e.getY() + 4, e.getZ() - 14, e.getX(), e.getY() + 6, e.getZ());
            }
        }));
        t += 150;
        at(t, () -> shot("05_b83_parachute"));
        t += 5;

        // 2: build the town, the trees and the people around ground zero
        String[] places = {"gz", "steps", "h500", "h900", "wall", "h1800", "t900", "t1500", "t2100", "t2600"};
        int[] px = {0, 260, 500, 900, 1250, 1800, 900, 1500, 2100, 2600};
        int[] pz = {0, 0, 0, 0, 0, 0, 40, 40, 40, 40};
        for (int i = 0; i < places.length; i++) {
            final String name = places[i];
            final int x = px[i], z = pz[i];
            at(t, () -> camera(x, 200, z - 30, 0, 60));
            t += 70;
            at(t, () -> server(() -> {
                int gy = groundAt(x, z);
                ground.put(name, gy);
                build(name, x, gy, z);
            }));
            t += 10;
        }
        // 3: the burst, watched from 3 km out
        final int vx = -3000;
        at(t, () -> lookAt(vx, g("gz") + 40, 0, 0, g("gz") + 400, 0));
        t += 100;
        final int[] boom = new int[1];
        at(t, () -> {
            boom[0] = ticks;
            server(() -> BlastManager.detonate(level(), new Vec3(0.5, g("gz") + 580, 0.5), 15, Weapon.LITTLE_BOY));
        });
        at(t + 3, () -> shot("10_flash"));
        at(t + 30, () -> shot("11_fireball"));
        at(t + 160, () -> shot("12_fireball_rising"));
        // the shock reaches 3 km after about 8 s
        at(t + 168, () -> shot("13_shock_arrives"));
        at(t + 175, () -> lookAt(-10000, g("gz") + 60, 0, 0, g("gz") + 3000, 0));
        at(t + 400, () -> shot("14_cloud_20s"));
        at(t + 1200, () -> shot("15_cloud_60s"));
        at(t + 1210, () -> lookAt(-14000, g("gz") + 80, -2000, 0, g("gz") + 4500, 0));
        at(t + 1250, () -> shot("16_cloud_wide"));
        t += 1270;
        // 4: back in to see the damage (the chunks are worked through as they load)
        t = visit(t, "17_ground_zero_from_above", 0, 150, -170, 0, 0);
        // a player brushes the ash off the steps, uncovering the shadows
        at(t + 100, () -> server(() -> {
            int gy = g("steps");
            for (int x = 250; x <= 270; x++) for (int z = -8; z <= 8; z++) for (int y = gy; y <= gy + 6; y++) {
                BlockPos p = new BlockPos(x, y, z);
                if (level().getBlockState(p).is(com.harold.groundzero.ModContent.ASH.get())) level().setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
            }
        }));
        t = visit(t, "20_steps_shadows", 262, 6, -6, 262, 0);
        t = visit(t, "21_steps_shadows_close", 261, 3, -2.5, 261, 0);
        t = visit(t, "22_wall_shadows", 1243, 3, -5, 1253, 0);
        t = visit(t, "23_houses_500m", 485, 8, -14, 500, 0);
        t = visit(t, "24_houses_900m", 885, 8, -14, 900, 0);
        t = visit(t, "25_houses_1800m", 1785, 6, -14, 1800, 0);
        t = visit(t, "26_trees_900m_flattened", 890, 12, 22, 900, 40);
        t = visit(t, "27_trees_1500m_bent", 1488, 10, 24, 1500, 40);
        t = visit(t, "28_trees_2100m", 2088, 10, 24, 2100, 40);
        t = visit(t, "29_trees_2600m_stripped", 2588, 10, 24, 2600, 40);
        t = visit(t, "30_scorched_ground_and_ash", 650, 4, 6, 660, 14);
        // 5: a ground burst for the crater: a 15 kt W9 shell on contact
        final int cx = 0, cz = 20000;
        at(t, () -> camera(cx, 250, cz - 40, 0, 70));
        t += 80;
        at(t, () -> server(() -> {
            ground.put("crater", groundAt(cx, cz));
            // a patch of desert sand inside the fireball's footprint, to fuse into trinitite
            int gy = g("crater");
            for (int x = cx + 137; x <= cx + 152; x++) for (int z = cz - 12; z <= cz + 12; z++) {
                for (int y = gy - 3; y < gy; y++) set(x, y, z, Blocks.SAND.defaultBlockState());
            }
            BlastManager.detonate(level(), new Vec3(cx + 0.5, g("crater") + 1, cz + 0.5), 15, Weapon.W9);
        }));
        // wait for the cloud to lift off the crater
        t += 1600;
        at(t, () -> lookAt(cx - 130, g("crater") + 90, cz - 130, cx, g("crater") - 10, cz));
        t += 200;
        at(t, () -> shot("40_crater"));
        at(t + 2, () -> lookAt(cx - 95, g("crater") + 12, cz, cx, g("crater") - 15, cz));
        t += 120;
        at(t, () -> shot("41_crater_rim"));
        at(t + 2, () -> server(() -> {
            // brush off the ash to see the crust
            for (int x = cx + 130; x <= cx + 160; x++) for (int z = cz - 14; z <= cz + 14; z++) for (int y = g("crater") - 4; y <= g("crater") + 4; y++) {
                BlockPos p = new BlockPos(x, y, z);
                if (level().getBlockState(p).is(com.harold.groundzero.ModContent.ASH.get())) level().setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
            }
            lookAt(cx + 156, g("crater") + 3, cz - 8, cx + 144, g("crater") - 1, cz);
        }));
        t += 120;
        at(t, () -> shot("42_trinitite_on_sand"));
        at(t + 5, () -> {
            LOG.info("CLIENTTEST DONE");
            Minecraft.getInstance().stop();
        });
    }

    private static int visit(int t, String name, double x, double up, double dz, double tx, double tz) {
        final String place = nearest(tx);
        at(t, () -> lookAt(x, g(place) + up, tz + dz, tx, g(place) + 1, tz));
        at(t + 160, () -> shot(name));
        return t + 165;
    }

    private static String nearest(double x) {
        if (x < 130) return "gz";
        if (x < 380) return "steps";
        if (x < 700) return "h500";
        if (x < 1100) return "h900";
        if (x < 1500) return "wall";
        if (x < 2000) return "h1800";
        return "t2100";
    }

    // ---- the scene -----------------------------------------------------------------------------------
    private static void build(String name, int x, int gy, int z) {
        switch (name) {
            case "steps" -> {
                // stone steps like the Sumitomo Bank's, with people sitting and standing on them
                for (int dx = -6; dx <= 6; dx++) for (int dz = -5; dz <= 5; dz++) {
                    set(x + dx, gy, z + dz, Blocks.STONE.defaultBlockState());
                    for (int y = gy + 1; y < gy + 6; y++) set(x + dx, y, z + dz, Blocks.AIR.defaultBlockState());
                }
                for (int s = 0; s < 3; s++) for (int dz = -5; dz <= 5; dz++) for (int dx = 3 + s; dx <= 6; dx++) set(x + dx, gy + 1 + s, z + dz, Blocks.STONE.defaultBlockState());
                mob(EntityTypes.VILLAGER, x + 1.5, gy + 1, z - 2.5, -90);
                mob(EntityTypes.ZOMBIE, x + 1.5, gy + 1, z + 0.5, -90);
                mob(EntityTypes.SKELETON, x - 1.5, gy + 1, z + 2.5, 0);
                mob(EntityTypes.COW, x - 2.5, gy + 1, z - 2.5, 30);
            }
            case "wall" -> {
                // a plank wall with people standing in front of it, and a log post
                for (int dz = -6; dz <= 6; dz++) {
                    for (int y = gy + 1; y <= gy + 6; y++) set(x + 3, y, z + dz, Blocks.OAK_PLANKS.defaultBlockState());
                    for (int dx = -4; dx <= 2; dx++) set(x + dx, gy, z + dz, Blocks.STONE.defaultBlockState());
                }
                for (int y = gy + 1; y <= gy + 3; y++) set(x + 1, y, z + 4, Blocks.OAK_LOG.defaultBlockState());
                mob(EntityTypes.VILLAGER, x + 1.6, gy + 1, z - 3.5, -90);
                mob(EntityTypes.ZOMBIE, x + 1.6, gy + 1, z - 0.5, -90);
                mob(EntityTypes.HORSE, x + 1.0, gy + 1, z + 2, 0);
            }
            case "h500", "h900", "h1800" -> {
                house(x - 8, gy, z - 4, false);
                house(x + 4, gy, z - 4, true);
            }
            case "t900", "t1500", "t2100", "t2600" -> {
                for (int i = 0; i < 6; i++) {
                    int tx = x - 12 + i * 5, tz = z + (i % 2) * 4;
                    int ty = groundAt(tx, tz);
                    for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) set(tx + dx, ty - 1, tz + dz, Blocks.GRASS_BLOCK.defaultBlockState());
                    cmd(String.format("place feature minecraft:%s %d %d %d", i % 3 == 2 ? "birch" : i % 3 == 1 ? "fancy_oak" : "oak", tx, ty, tz));
                }
            }
            default -> {
            }
        }
    }

    /** A small house: wooden or stone-brick walls, log corners, glass windows, a plank roof. */
    private static void house(int x0, int gy, int z0, boolean stone) {
        BlockState wall = stone ? Blocks.STONE_BRICKS.defaultBlockState() : Blocks.OAK_PLANKS.defaultBlockState();
        for (int dx = 0; dx < 8; dx++) for (int dz = 0; dz < 8; dz++) {
            set(x0 + dx, gy, z0 + dz, Blocks.COBBLESTONE.defaultBlockState());
            for (int y = 1; y <= 6; y++) {
                boolean edge = dx == 0 || dx == 7 || dz == 0 || dz == 7;
                boolean corner = (dx == 0 || dx == 7) && (dz == 0 || dz == 7);
                BlockState s = Blocks.AIR.defaultBlockState();
                if (y <= 4 && edge) {
                    s = corner ? Blocks.SPRUCE_LOG.defaultBlockState() : (y == 2 || y == 3) && (dx == 3 || dx == 4 || dz == 3 || dz == 4) ? Blocks.GLASS_PANE.defaultBlockState() : wall;
                }
                if (y == 5) s = Blocks.SPRUCE_PLANKS.defaultBlockState();
                set(x0 + dx, gy + y, z0 + dz, s);
            }
        }
    }

    /** CI: a tour of the Trinity site map, by daylight so it can be seen. */
    private static void trinityPlan() {
        at(40, () -> cmd("time set 1000"));
        String[] names = {"t1_tower", "t2_shed_gadget", "t3_tower_base", "t4_jumbo", "t5_bunker_w800", "t6_hundred_ton", "t7_terrain_east", "t8_road_south", "t9_ranch", "t10_ranch_clean_room", "t11_overview"};
        // eye x, eye height above the target's ground, eye z, target x, target height, target z
        double[][] views = {
                {-30, 18, 40, 0, 15, 0},
                {0.5, 33, 6, 0.5, 31, 0.5},
                {20, 6, 25, 0, 3, 0},
                {-700 + 18, 10, -210 + 22, -700, 7, -210},
                {-731 - 14, 6, 10, -731, 2, 0},
                {280 + 25, 12, 675 + 25, 280, 0, 675},
                {150, 25, 300, 900, 10, 300},
                {0, 12, 400, 0, 0, 1600},
                {500 - 15, 8, 3218 + 22, 515, 3, 3218},
                {500 + 17.5, 1.6, 3218 + 3.5, 500 + 18.5, 1.7, 3218},
                {-500, 150, 1200, 0, 0, 0}};
        int t = 80;
        for (int i = 0; i < names.length; i++) {
            final double[] v = views[i];
            final String n = names[i];
            at(t, () -> server(() -> {
                int gy = groundAt((int) Math.floor(v[3]), (int) Math.floor(v[5]));
                lookAt(v[0], gy + v[1], v[2], v[3], gy + v[4], v[5]);
            }));
            at(t + 240, () -> shot(n));
            t += 280;
        }
        at(t + 40, () -> {
            LOG.info("CLIENTTEST DONE");
            Minecraft.getInstance().stop();
        });
    }
}
