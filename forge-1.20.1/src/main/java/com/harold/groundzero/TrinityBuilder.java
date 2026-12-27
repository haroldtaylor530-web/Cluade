package com.harold.groundzero;

import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;

import com.harold.groundzero.entity.BombEntity;
import com.harold.groundzero.weapon.Fuze;
import com.harold.groundzero.weapon.Weapon;
import com.mojang.logging.LogUtils;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Builds the Trinity site as it stood before dawn on 16 July 1945, at real scale and distances,
 * on a flat desert world (CI: -Dgroundzero.trinity=true). Ground zero is at 0,0; north is -Z.
 *
 * <ul>
 * <li>The 100 ft steel tower (a surplus Forest Service fire tower) with the tin shed on top and the
 * Gadget inside it.</li>
 * <li>Jumbo, the 214 t steel vessel, hung in its own steel tower about 800 yd away.</li>
 * <li>Instrument bunkers at 600 yd NW, 800 yd N and W and 4000 yd N; the firing station at 900 yd W.</li>
 * <li>The site of the 100-ton TNT rehearsal shot (7 May 1945) at 800 yd SSE.</li>
 * <li>The observation bunkers N-10000, W-10000 and S-10000 (the control bunker) at 10,000 yd.</li>
 * <li>The George McDonald ranch house, 2 mi south, where the core was put together.</li>
 * <li>Base Camp, about 10 mi south, 4 mi past S-10000.</li>
 * <li>The dirt road and the telephone line between them.</li>
 * </ul>
 * Sources: Trinity Site NHL nomination (NPS); WSMR Trinity Site brochure; Bainbridge, LA-6300-H.
 */
public final class TrinityBuilder {
    private static final Logger LOG = LogUtils.getLogger();
    private static final int FLAGS = 2;
    private static final double YARD = 0.9144;

    private final ServerLevel level;
    private int g; // the ground: first air block above the desert

    private TrinityBuilder(ServerLevel level) {
        this.level = level;
    }

    public static void build(MinecraftServer server) {
        ServerLevel level = server.overworld();
        TrinityBuilder b = new TrinityBuilder(level);
        b.g = b.groundAt(0, 0);
        LOG.info("TRINITY building on the real ground, ground zero at y={}", b.g);
        b.at(0, 0, 12, 10);
        b.tower();
        b.at(-700, -210, 6, 7);
        b.jumbo(-700, -210);
        b.at(0, (int) Math.round(-800 * YARD), 6, 6);
        b.instrumentBunker(0, (int) Math.round(-800 * YARD), "N-800");
        b.at((int) Math.round(-800 * YARD), 0, 6, 6);
        b.instrumentBunker((int) Math.round(-800 * YARD), 0, "W-800");
        int nw = (int) Math.round(600 * YARD / Math.sqrt(2));
        b.at(-nw, -nw, 6, 6);
        b.instrumentBunker(-nw, -nw, "NW-600");
        b.at((int) Math.round(-900 * YARD), 12, 4, 4);
        b.firingStation((int) Math.round(-900 * YARD), 12);
        b.at(280, 675, 17, 18);
        b.hundredTon(280, 675);
        b.road(0, 24, 0, 3218);
        b.road(0, 3218, 500, 3218);
        b.at(522, 3218 - 8, 26, 30);
        b.ranchHouse(500, 3218);
        b.chamber();
        b.datapack(server);
        // the site only: a 4 km square, the edge of the surveyed ground
        run(server, "worldborder center 200 1256");
        run(server, "worldborder set 4000");
        // start in the chamber under the site, a little before 5:30 a.m.
        run(server, "setworldspawn 0 -60 0");
        run(server, "time set 23300");
        run(server, "weather clear");
        LOG.info("TRINITY DONE");
    }

    private static void run(MinecraftServer server, String cmd) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), cmd);
    }

    // ---- helpers ---------------------------------------------------------------------------------

    /** First free block above the real ground (the brush does not count). */
    private int groundAt(int x, int z) {
        return level.getChunk(x >> 4, z >> 4).getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x & 15, z & 15) + 1;
    }

    /**
     * Levels a pad for a structure at the ground height of its middle, as the builders graded
     * them, cutting into rises and filling hollows, and makes that the working ground.
     */
    private void at(int cx, int cz, int rx, int rz) {
        g = groundAt(cx, cz);
        for (int x = cx - rx; x <= cx + rx; x++) {
            for (int z = cz - rz; z <= cz + rz; z++) {
                int t = groundAt(x, z);
                for (int y = Math.min(t, g); y <= Math.max(t, g) + 1; y++) {
                    set(x, y, z, y < g ? Blocks.SAND.defaultBlockState() : Blocks.AIR.defaultBlockState());
                }
                if (level.getBlockState(new BlockPos(x, g, z)).is(Blocks.DEAD_BUSH)) set(x, g, z, Blocks.AIR.defaultBlockState());
            }
        }
    }

    private void set(int x, int y, int z, BlockState s) {
        level.setBlock(new BlockPos(x, y, z), s, FLAGS);
    }

    private void fill(int x1, int y1, int z1, int x2, int y2, int z2, BlockState s) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++)
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) set(x, y, z, s);
    }

    private static long hash(long x, long z, long salt) {
        long h = x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL ^ salt * 0x165667B19E3779F9L;
        h ^= h >>> 29;
        h *= 0xBF58476D1CE4E5B9L;
        return h ^ (h >>> 32);
    }

    private static double rnd(long x, long z, long salt) {
        return (hash(x, z, salt) >>> 11) * 0x1.0p-53;
    }

    /** A wall sign on the face of the block behind it, facing {@code facing}. */
    private void sign(int x, int y, int z, Direction facing, String... lines) {
        BlockPos p = new BlockPos(x, y, z);
        BlockPos behind = p.relative(facing.getOpposite());
        if (level.getBlockState(behind).isFaceSturdy(level, behind, facing)) {
            level.setBlock(p, Blocks.OAK_WALL_SIGN.defaultBlockState().setValue(WallSignBlock.FACING, facing), FLAGS);
        } else {
            // nothing to hang it on: a sign on a post
            int rot = switch (facing) {
                case WEST -> 4;
                case NORTH -> 8;
                case EAST -> 12;
                default -> 0;
            };
            level.setBlock(p, Blocks.OAK_SIGN.defaultBlockState().setValue(BlockStateProperties.ROTATION_16, rot), FLAGS);
        }
        if (level.getBlockEntity(p) instanceof SignBlockEntity be) {
            List<Component> msg = new ArrayList<>();
            for (int i = 0; i < 4; i++) msg.add(Component.literal(i < lines.length ? lines[i] : ""));
            writeSign(be, msg);
            be.setChanged();
        }
    }

    /** A sign that teleports (or runs any command) when right-clicked. */
    private void commandSign(int x, int y, int z, Direction facing, String command, String... lines) {
        sign(x, y, z, facing, lines);
        if (level.getBlockEntity(new BlockPos(x, y, z)) instanceof SignBlockEntity be) {
            List<Component> msg = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                net.minecraft.network.chat.MutableComponent c = Component.literal(i < lines.length ? lines[i] : "");
                if (i == 0) c = c.withStyle(st -> st.withClickEvent(click(command)).withBold(true));
                msg.add(c);
            }
            writeSign(be, msg);
            be.setWaxed(true);
            be.setChanged();
        }
    }

    private static net.minecraft.network.chat.ClickEvent click(String command) {
        return new net.minecraft.network.chat.ClickEvent(net.minecraft.network.chat.ClickEvent.Action.RUN_COMMAND, command);
    }

    private static void writeSign(SignBlockEntity be, List<Component> msg) {
        Component[] lines = msg.toArray(new Component[0]);
        be.setText(new net.minecraft.world.level.block.entity.SignText(lines, lines, DyeColor.BLACK, false), true);
    }

    /** Desert scrub soil round ground zero: pale sand with patches of crusted earth, and dry brush. */
    private void desert(int cx, int cz, int r) {
        BlockState sand = Blocks.SAND.defaultBlockState(), crust = Blocks.COARSE_DIRT.defaultBlockState();
        for (int x = cx - r; x <= cx + r; x++) {
            for (int z = cz - r; z <= cz + r; z++) {
                if ((x - cx) * (x - cx) + (z - cz) * (z - cz) > r * r) continue;
                // small irregular patches: two scales of noise added
                double n = rnd(Math.floorDiv(x, 3), Math.floorDiv(z, 3), 1) * 0.6 + rnd(Math.floorDiv(x + 1, 5), Math.floorDiv(z + 2, 5), 11) * 0.4;
                boolean patch = n > 0.72 || rnd(x, z, 2) < 0.05;
                if (patch) set(x, g - 1, z, crust);
                if (rnd(x, z, 4) < 0.012) set(x, g, z, Blocks.DEAD_BUSH.defaultBlockState());
            }
        }
    }

    // ---- the chamber under the site --------------------------------------------------------------

    /** A bedrock room deep under ground zero with signs that take you to each part of the site. */
    private void chamber() {
        int y0 = -61, x0 = -8, x1 = 8, z0 = -8, z1 = 8, h = 6;
        BlockState bedrock = Blocks.BEDROCK.defaultBlockState();
        fill(x0 - 1, y0 - 1, z0 - 1, x1 + 1, y0 + h + 1, z1 + 1, bedrock);
        fill(x0, y0, z0, x1, y0 + h, z1, Blocks.AIR.defaultBlockState());
        for (int x = x0 + 2; x <= x1 - 2; x += 4) for (int z = z0 + 2; z <= z1 - 2; z += 4) set(x, y0 + h + 1, z, Blocks.GLOWSTONE.defaultBlockState());
        fill(x0, y0 - 1, z0, x1, y0 - 1, z1, Blocks.POLISHED_DEEPSLATE.defaultBlockState());
        int gz = groundAt(0, 0);
        String[][] places = {
                {"Tower top", "beside the Gadget", "0.5 " + (gz + 31) + " 1.5 180 20"},
                {"Ground zero", "foot of the tower", "0.5 " + gz + " 9.5 180 -30"},
                {"The road", "160 m south", "0.5 " + groundAt(0, 160) + " 160.5 180 -5"},
                {"Jumbo", "800 yd west", "-700.5 " + groundAt(-700, -202) + " -201.5 180 -10"},
                {"W-800", "bunker", (int) Math.round(-800 * YARD) - 7 + ".5 " + groundAt((int) Math.round(-800 * YARD) - 7, 0) + " 0.5 -90 0"},
                {"N-800", "bunker", "0.5 " + groundAt(0, (int) Math.round(-800 * YARD) - 7) + " " + ((int) Math.round(-800 * YARD) - 7) + ".5 0 0"},
                {"NW-600", "bunker", "-395.5 " + groundAt(-395, -395) + " -395.5 -45 0"},
                {"100-ton test", "800 yd SSE", "280.5 " + groundAt(280, 695) + " 695.5 180 0"},
                {"Ranch house", "2 mi south", "497.5 " + groundAt(497, 3218) + " 3218.5 -90 0"},
                {"Grandstand", "3 km S, 120 m up", "0.5 " + (gz + 120) + " 3000.5 180 2"}};
        // around the walls, facing in
        for (int i = 0; i < places.length; i++) {
            String[] pl = places[i];
            String cmd = "tp @s " + pl[2];
            int side = i % 4, k = i / 4;
            int off = -4 + k * 4;
            switch (side) {
                case 0 -> commandSign(off, y0 + 1, z0, Direction.SOUTH, cmd, pl[0], pl[1], "", "right-click");
                case 1 -> commandSign(x1, y0 + 1, off, Direction.WEST, cmd, pl[0], pl[1], "", "right-click");
                case 2 -> commandSign(-off, y0 + 1, z1, Direction.NORTH, cmd, pl[0], pl[1], "", "right-click");
                default -> commandSign(x0, y0 + 1, -off, Direction.EAST, cmd, pl[0], pl[1], "", "right-click");
            }
        }
        sign(0, y0 + 2, z0, Direction.SOUTH, "TRINITY SITE", "16 July 1945", "Back here any time:", "/function trinity:chamber");
        sign(x1, y0 + 2, 0, Direction.WEST, "Arm the Gadget:", "Tower top, then", "right-click it", "(TIMER or lever)");
        commandSign(-4, y0 + 2, z1, Direction.NORTH, "time set 23300", "Before dawn", "5:28 a.m.", "", "right-click");
        commandSign(4, y0 + 2, z1, Direction.NORTH, "time set 1000", "Daylight", "", "", "right-click");
    }

    /** The data pack with /function trinity:chamber, written into the world. */
    private void datapack(MinecraftServer server) {
        try {
            java.nio.file.Path root = server.getWorldPath(net.minecraft.world.level.storage.LevelResource.DATAPACK_DIR).resolve("trinity");
            java.nio.file.Files.createDirectories(root);
            java.nio.file.Files.writeString(root.resolve("pack.mcmeta"), PACK_MCMETA);
            String fn = "tp @s 0.5 -60 0.5 0 0\n";
            for (String dir : new String[] {"function", "functions"}) {
                java.nio.file.Path f = root.resolve("data/trinity/" + dir + "/chamber.mcfunction");
                java.nio.file.Files.createDirectories(f.getParent());
                java.nio.file.Files.writeString(f, fn);
            }
        } catch (java.io.IOException e) {
            LOG.error("TRINITY could not write the data pack", e);
        }
    }

    private static final String PACK_MCMETA = "{\"pack\": {\"description\": \"Trinity site: /function trinity:chamber\", \"pack_format\": 15}}\n";

    // ---- ground zero -----------------------------------------------------------------------------

    /** The 100 ft tower, the tin shed on top with the Gadget, and the camp at its foot. */
    private void tower() {
        int top = g + 30;
        BlockState bars = Blocks.IRON_BARS.defaultBlockState();
        BlockState concrete = Blocks.SMOOTH_STONE.defaultBlockState();
        for (int y = g; y < top; y++) {
            int o = y - g < 15 ? 3 : 2;
            for (int sx = -1; sx <= 1; sx += 2) for (int sz = -1; sz <= 1; sz += 2) set(sx * o, y, sz * o, bars);
            // cross bracing every five metres, and where the legs step in
            if ((y - g) % 5 == 4 || y - g == 14 || y - g == 15) {
                for (int i = -o; i <= o; i++) {
                    set(i, y, -o, bars);
                    set(i, y, o, bars);
                    set(-o, y, i, bars);
                    set(o, y, i, bars);
                }
            }
        }
        // the concrete footings the legs stood on (the stumps are all that was left)
        for (int sx = -1; sx <= 1; sx += 2) for (int sz = -1; sz <= 1; sz += 2) {
            set(sx * 3, g - 1, sz * 3, concrete);
            set(sx * 3, g - 2, sz * 3, concrete);
        }
        // the ladder up the south side
        for (int y = g; y <= top; y++) {
            set(0, y, 3, Blocks.IRON_BLOCK.defaultBlockState());
            set(0, y, 4, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.SOUTH));
        }
        // the platform and the corrugated-iron shed, open on the south side
        fill(-2, top, -2, 2, top, 2, Blocks.SPRUCE_PLANKS.defaultBlockState());
        BlockState tin = Blocks.POLISHED_ANDESITE.defaultBlockState();
        for (int y = top + 1; y <= top + 3; y++) {
            for (int i = -2; i <= 2; i++) {
                set(i, y, -2, tin);
                set(-2, y, i, tin);
                set(2, y, i, tin);
            }
        }
        fill(-2, top + 4, -2, 2, top + 4, 2, Blocks.SMOOTH_STONE_SLAB.defaultBlockState());
        set(0, top + 1, 2, Blocks.AIR.defaultBlockState());
        // the Gadget, waiting for the firing circuit
        BombEntity gadget = BombEntity.create(level, Weapon.GADGET, Fuze.factory(Weapon.GADGET));
        gadget.moveTo(0.5, top + 1, 0.5, 180, 0);
        level.addFreshEntity(gadget);
        // the firing line comes up the tower to a switch beside it
        set(-1, top + 1, 0, Blocks.LEVER.defaultBlockState().setValue(BlockStateProperties.ATTACH_FACE, AttachFace.FLOOR)
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
        set(-1, top + 1, -1, Blocks.LANTERN.defaultBlockState());
        sign(1, top + 2, -1, Direction.SOUTH, "THE GADGET", "Right-click it:", "arm, or set TIMER", "Lever = firing line");
        // the tent at the foot where the last checks were made, and the winch that hoisted it
        for (int x = 7; x <= 11; x++) {
            for (int z = 5; z <= 9; z++) {
                int edge = Math.min(Math.min(x - 7, 11 - x), 2);
                set(x, g + edge, z, Blocks.WHITE_WOOL.defaultBlockState());
            }
        }
        fill(8, g, 5, 10, g + 1, 9, Blocks.AIR.defaultBlockState());
        fill(8, g, 6, 10, g + 1, 8, Blocks.AIR.defaultBlockState());
        set(9, g, 7, Blocks.CRAFTING_TABLE.defaultBlockState());
        set(-6, g, 4, Blocks.ANVIL.defaultBlockState());
        set(-6, g, 3, Blocks.CHAIN.defaultBlockState());
        sign(2, g, 6, Direction.SOUTH, "POINT ZERO", "100 ft tower", "16 July 1945", "5:29:45 a.m.");
    }

    /** Jumbo: 214 tons of steel, 25 ft long and 10 ft across, hung upright in a steel tower. */
    private void jumbo(int cx, int cz) {
        BlockState bars = Blocks.IRON_BARS.defaultBlockState();
        int h = 14;
        for (int y = g; y < g + h; y++) {
            for (int sx = -1; sx <= 1; sx += 2) for (int sz = -1; sz <= 1; sz += 2) set(cx + sx * 4, y, cz + sz * 4, bars);
            if ((y - g) % 4 == 3) {
                for (int i = -4; i <= 4; i++) {
                    set(cx + i, y, cz - 4, bars);
                    set(cx + i, y, cz + 4, bars);
                    set(cx - 4, y, cz + i, bars);
                    set(cx + 4, y, cz + i, bars);
                }
            }
        }
        fill(cx - 4, g + h, cz, cx + 4, g + h, cz, Blocks.IRON_BLOCK.defaultBlockState());
        // 14-inch steel walls: Jumbo came through the blast whole while its tower was flattened
        BlockState steel = Blocks.NETHERITE_BLOCK.defaultBlockState();
        int base = g + 2;
        for (int y = base; y < base + 8; y++) {
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
                double r = Math.sqrt(dx * dx + dz * dz);
                boolean end = y == base || y == base + 7;
                if (r <= (end ? 1.2 : 1.75)) set(cx + dx, y, cz + dz, steel);
            }
        }
        for (int y = base + 8; y < g + h; y++) set(cx, y, cz, Blocks.CHAIN.defaultBlockState());
        sign(cx, g + 1, cz + 5, Direction.SOUTH, "JUMBO", "214 tons of steel", "hung in a tower", "800 yd from zero");
    }

    /** Instrument bunker: a squat concrete pyramid on an earth pad, a camera slit facing zero. */
    private void instrumentBunker(int cx, int cz, String name) {
        fill(cx - 5, g - 1, cz - 5, cx + 5, g - 1, cz + 5, Blocks.COARSE_DIRT.defaultBlockState());
        fill(cx - 4, g, cz - 4, cx + 4, g, cz + 4, Blocks.COARSE_DIRT.defaultBlockState());
        BlockState c = Blocks.LIGHT_GRAY_CONCRETE.defaultBlockState();
        fill(cx - 3, g + 1, cz - 3, cx + 3, g + 1, cz + 3, c);
        fill(cx - 2, g + 2, cz - 2, cx + 2, g + 2, cz + 2, c);
        fill(cx - 1, g + 3, cz - 1, cx + 1, g + 3, cz + 1, c);
        // the slit toward ground zero
        int sx = Integer.signum(-cx), sz = Integer.signum(-cz);
        set(cx + sx * 3, g + 1, cz + sz * 3, Blocks.GLASS.defaultBlockState());
        Direction face = Math.abs(cx) > Math.abs(cz) ? (cx > 0 ? Direction.WEST : Direction.EAST) : (cz > 0 ? Direction.NORTH : Direction.SOUTH);
        Direction away = face.getOpposite();
        sign(cx + away.getStepX() * 5, g + 1, cz + away.getStepZ() * 5, away, name, "instrument", "bunker", "");
        set(cx + away.getStepX() * 6, g, cz + away.getStepZ() * 6, Blocks.OAK_FENCE.defaultBlockState());
        set(cx + away.getStepX() * 5, g, cz + away.getStepZ() * 5, Blocks.OAK_FENCE.defaultBlockState());
    }

    /** The firing station at 900 yd west, a small timber shack. */
    private void firingStation(int cx, int cz) {
        fill(cx - 2, g, cz - 2, cx + 2, g + 2, cz + 2, Blocks.SPRUCE_PLANKS.defaultBlockState());
        fill(cx - 1, g, cz - 1, cx + 1, g + 1, cz + 1, Blocks.AIR.defaultBlockState());
        set(cx - 2, g, cz, Blocks.AIR.defaultBlockState());
        set(cx - 2, g + 1, cz, Blocks.AIR.defaultBlockState());
        set(cx + 2, g + 1, cz, Blocks.GLASS_PANE.defaultBlockState());
        fill(cx - 2, g + 3, cz - 2, cx + 2, g + 3, cz + 2, Blocks.SPRUCE_SLAB.defaultBlockState());
        set(cx, g, cz, Blocks.LECTERN.defaultBlockState());
        sign(cx - 3, g + 1, cz - 1, Direction.WEST, "FIRING STATION", "900 yd west", "", "");
    }

    /** The 100-ton TNT rehearsal shot of 7 May 1945: a scorched scar and broken timbers. */
    private void hundredTon(int cx, int cz) {
        for (int x = cx - 16; x <= cx + 16; x++) {
            for (int z = cz - 16; z <= cz + 16; z++) {
                double r = Math.sqrt((x - cx) * (x - cx) + (z - cz) * (z - cz));
                if (r > 16) continue;
                if (r < 9) {
                    set(x, g - 1, z, Blocks.AIR.defaultBlockState());
                    set(x, g - 2, z, rnd(x, z, 5) < 0.5 ? Blocks.COARSE_DIRT.defaultBlockState() : Blocks.GRAVEL.defaultBlockState());
                    set(x, g, z, Blocks.AIR.defaultBlockState());
                } else {
                    set(x, g - 1, z, Blocks.COARSE_DIRT.defaultBlockState());
                    set(x, g, z, Blocks.AIR.defaultBlockState());
                }
                if (r > 6 && rnd(x, z, 6) < 0.03) set(x, g, z, Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState());
            }
        }
        sign(cx, g, cz + 17, Direction.SOUTH, "100-TON TEST", "108 t of TNT", "7 May 1945", "the rehearsal");
        set(cx, g - 1, cz + 17, Blocks.COARSE_DIRT.defaultBlockState());
        set(cx, g - 1, cz + 16, Blocks.OAK_PLANKS.defaultBlockState());
        set(cx, g, cz + 16, Blocks.OAK_PLANKS.defaultBlockState());
    }

    /** A dirt road with the telephone line beside it, from one point to another. */
    private void road(int x1, int z1, int x2, int z2) {
        int n = (int) Math.ceil(Math.hypot(x2 - x1, z2 - z1));
        int lastPole = -1000;
        for (int i = 0; i <= n; i++) {
            double t = n == 0 ? 0 : (double) i / n;
            int x = (int) Math.round(x1 + (x2 - x1) * t), z = (int) Math.round(z1 + (z2 - z1) * t);
            for (int w = -1; w <= 1; w++) {
                boolean alongZ = Math.abs(z2 - z1) >= Math.abs(x2 - x1);
                int rx = alongZ ? x + w : x, rz = alongZ ? z : z + w;
                int gy = groundAt(rx, rz);
                set(rx, gy - 1, rz, Blocks.DIRT_PATH.defaultBlockState());
                set(rx, gy, rz, Blocks.AIR.defaultBlockState());
            }
            if (i - lastPole >= 60) {
                lastPole = i;
                boolean alongZ = Math.abs(z2 - z1) >= Math.abs(x2 - x1);
                int px = alongZ ? x + 3 : x, pz = alongZ ? z : z + 3;
                int gy = groundAt(px, pz);
                for (int y = gy; y < gy + 6; y++) set(px, y, pz, Blocks.SPRUCE_FENCE.defaultBlockState());
            }
        }
    }

    /** An observation bunker: timber reinforced with concrete, buried under earth, slit facing zero. */
    private void controlBunker(int cx, int cz, String name, String code, boolean control) {
        int hw = control ? 6 : 4, hd = control ? 4 : 3;
        // the mound
        for (int x = cx - hw - 6; x <= cx + hw + 6; x++) {
            for (int z = cz - hd - 6; z <= cz + hd + 6; z++) {
                double ex = Math.max(0, Math.abs(x - cx) - hw), ez = Math.max(0, Math.abs(z - cz) - hd);
                int mh = (int) Math.round(5 - Math.hypot(ex, ez) * 0.85);
                for (int y = g; y < g + mh; y++) set(x, y, z, Blocks.COARSE_DIRT.defaultBlockState());
            }
        }
        // the room
        BlockState timber = Blocks.SPRUCE_PLANKS.defaultBlockState();
        BlockState concrete = Blocks.LIGHT_GRAY_CONCRETE.defaultBlockState();
        fill(cx - hw, g - 1, cz - hd, cx + hw, g + 3, cz + hd, concrete);
        fill(cx - hw + 1, g, cz - hd + 1, cx + hw - 1, g + 2, cz + hd - 1, Blocks.AIR.defaultBlockState());
        fill(cx - hw + 1, g - 1, cz - hd + 1, cx + hw - 1, g - 1, cz + hd - 1, timber);
        fill(cx - hw + 1, g + 3, cz - hd + 1, cx + hw - 1, g + 3, cz + hd - 1, Blocks.SPRUCE_LOG.defaultBlockState());
        // which wall faces ground zero
        Direction toZero = Math.abs(cx) > Math.abs(cz) ? (cx > 0 ? Direction.WEST : Direction.EAST) : (cz > 0 ? Direction.NORTH : Direction.SOUTH);
        Direction back = toZero.getOpposite();
        int fx = cx + toZero.getStepX() * (toZero.getAxis() == Direction.Axis.X ? hw : 0), fz = cz + toZero.getStepZ() * (toZero.getAxis() == Direction.Axis.Z ? hd : 0);
        // observation slit through the front wall and the mound
        for (int i = 0; i <= 8; i++) {
            for (int s = -1; s <= 1; s++) {
                int x = fx + toZero.getStepX() * i + (toZero.getAxis() == Direction.Axis.Z ? s : 0);
                int z = fz + toZero.getStepZ() * i + (toZero.getAxis() == Direction.Axis.X ? s : 0);
                set(x, g + 1, z, i == 0 ? Blocks.GLASS.defaultBlockState() : Blocks.AIR.defaultBlockState());
                if (i > 0) set(x, g + 2, z, Blocks.AIR.defaultBlockState());
            }
        }
        // the entrance at the back, through the mound
        int bx = cx + back.getStepX() * (back.getAxis() == Direction.Axis.X ? hw : 0), bz = cz + back.getStepZ() * (back.getAxis() == Direction.Axis.Z ? hd : 0);
        for (int i = 0; i <= 8; i++) {
            int x = bx + back.getStepX() * i, z = bz + back.getStepZ() * i;
            set(x, g, z, Blocks.AIR.defaultBlockState());
            set(x, g + 1, z, Blocks.AIR.defaultBlockState());
            set(x, g - 1, z, timber);
        }
        // inside: benches, a table, lights
        int ix = cx - toZero.getStepX(), iz = cz - toZero.getStepZ();
        set(ix, g, iz, Blocks.OAK_FENCE.defaultBlockState());
        set(ix, g + 1, iz, Blocks.SPRUCE_PRESSURE_PLATE.defaultBlockState());
        set(cx + 1, g + 2, cz, Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, true));
        set(cx - 1, g + 2, cz, Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, true));
        Direction side = toZero.getClockWise();
        set(cx + side.getStepX() * 2, g, cz + side.getStepZ() * 2,
                Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, toZero.getOpposite()).setValue(StairBlock.HALF, Half.BOTTOM));
        int sgx = cx - toZero.getStepX() * ((toZero.getAxis() == Direction.Axis.X ? hw : hd) - 1);
        int sgz = cz - toZero.getStepZ() * ((toZero.getAxis() == Direction.Axis.X ? hw : hd) - 1);
        if (control) {
            sign(sgx + side.getStepX() * 2, g + 1, sgz + side.getStepZ() * 2, toZero, name, "code: " + code, "CONTROL BUNKER", "Oppenheimer here");
            set(sgx - side.getStepX() * 2, g + 1, sgz - side.getStepZ() * 2, Blocks.OAK_PLANKS.defaultBlockState());
            sign(sgx - side.getStepX() * 2 + toZero.getStepX(), g + 1, sgz - side.getStepZ() * 2 + toZero.getStepZ(), toZero,
                    "Countdown from", "5:10 a.m.", "Fired by the", "automatic timer");
        } else {
            sign(sgx, g + 1, sgz, toZero, name, "code: " + code, "10,000 yd", "from zero");
        }
        // a marker on top of the mound
        sign(bx + back.getStepX() * 9, g, bz + back.getStepZ() * 9, back, name, "observation", "bunker", "");
        set(bx + back.getStepX() * 9, g - 1, bz + back.getStepZ() * 9, Blocks.COARSE_DIRT.defaultBlockState());
        set(bx + back.getStepX() * 10, g, bz + back.getStepZ() * 10, Blocks.SPRUCE_PLANKS.defaultBlockState());
    }

    /** The George McDonald ranch house: fieldstone, a stock tank and windmill; the core was assembled here. */
    private void ranchHouse(int cx, int cz) {
        int x1 = cx + 4, x2 = cx + 19, z1 = cz - 5, z2 = cz + 5;
        BlockState stone = Blocks.COBBLESTONE.defaultBlockState();
        BlockState plaster = Blocks.SMOOTH_SANDSTONE.defaultBlockState();
        fill(x1, g - 1, z1, x2, g - 1, z2, Blocks.SPRUCE_PLANKS.defaultBlockState());
        for (int y = g; y <= g + 3; y++) {
            for (int x = x1; x <= x2; x++) {
                set(x, y, z1, rnd(x, y, 7) < 0.3 ? Blocks.STONE.defaultBlockState() : stone);
                set(x, y, z2, rnd(x, y, 8) < 0.3 ? Blocks.STONE.defaultBlockState() : stone);
            }
            for (int z = z1; z <= z2; z++) {
                set(x1, y, z, rnd(z, y, 9) < 0.3 ? Blocks.STONE.defaultBlockState() : stone);
                set(x2, y, z, rnd(z, y, 10) < 0.3 ? Blocks.STONE.defaultBlockState() : stone);
            }
        }
        // the roof, low pitched
        for (int x = x1 - 1; x <= x2 + 1; x++) {
            for (int z = z1 - 1; z <= z2 + 1; z++) {
                int dz = Math.min(z - (z1 - 1), (z2 + 1) - z);
                set(x, g + 4 + dz / 3, z, dz % 3 == 2 || z == cz ? Blocks.SMOOTH_STONE_SLAB.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, SlabType.BOTTOM)
                        : Blocks.SMOOTH_STONE_SLAB.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, SlabType.TOP));
            }
        }
        // a partition; the master bedroom at the east end became the clean room
        for (int y = g; y <= g + 3; y++) for (int z = z1; z <= z2; z++) set(x2 - 6, y, z, plaster);
        set(x2 - 6, g, cz, Blocks.AIR.defaultBlockState());
        set(x2 - 6, g + 1, cz, Blocks.AIR.defaultBlockState());
        fill(x2 - 5, g - 1, z1 + 1, x2 - 1, g - 1, z2 - 1, Blocks.SMOOTH_QUARTZ.defaultBlockState());
        set(x2 - 3, g, cz, Blocks.OAK_FENCE.defaultBlockState());
        set(x2 - 3, g + 1, cz, Blocks.WHITE_CARPET.defaultBlockState());
        // the windows taped over with plastic sheets
        for (int x = x2 - 5; x <= x2 - 1; x += 2) {
            set(x, g + 1, z1, Blocks.WHITE_STAINED_GLASS.defaultBlockState());
            set(x, g + 1, z2, Blocks.WHITE_STAINED_GLASS.defaultBlockState());
        }
        for (int x = x1 + 2; x <= x2 - 8; x += 3) {
            set(x, g + 1, z1, Blocks.GLASS_PANE.defaultBlockState());
            set(x, g + 1, z2, Blocks.GLASS_PANE.defaultBlockState());
        }
        // the front door and porch facing west, toward the road
        set(x1, g, cz, Blocks.AIR.defaultBlockState());
        set(x1, g + 1, cz, Blocks.AIR.defaultBlockState());
        fill(x1 - 3, g - 1, z1 + 1, x1 - 1, g - 1, z2 - 1, Blocks.SPRUCE_PLANKS.defaultBlockState());
        for (int z = z1 + 1; z <= z2 - 1; z += 4) for (int y = g; y <= g + 2; y++) set(x1 - 3, y, z, Blocks.SPRUCE_FENCE.defaultBlockState());
        fill(x1 - 3, g + 3, z1 + 1, x1 - 1, g + 3, z2 - 1, Blocks.SPRUCE_SLAB.defaultBlockState());
        // the plutonium core on the bench
        BlockPos frame = new BlockPos(x2 - 1, g + 1, cz);
        set(x2 - 1, g, cz, Blocks.OAK_FENCE.defaultBlockState());
        net.minecraft.world.entity.decoration.ItemFrame f = new net.minecraft.world.entity.decoration.ItemFrame(level, frame.above(), Direction.WEST);
        f.setItem(new ItemStack(ModContent.PLUTONIUM_CORE.get()));
        level.addFreshEntity(f);
        sign(x2 - 2, g + 1, z1 + 1, Direction.SOUTH, "CLEAN ROOM", "Core assembled", "12-13 July 1945", "");
        sign(x1 - 4, g + 1, cz - 2, Direction.WEST, "McDONALD", "RANCH HOUSE", "2 mi south of", "ground zero");
        // the stock tank and its windmill
        int tx = cx + 26, tz = cz + 12;
        for (int x = tx - 5; x <= tx + 5; x++) {
            for (int z = tz - 5; z <= tz + 5; z++) {
                double r = Math.hypot(x - tx, z - tz);
                if (r > 4.6 && r <= 5.4) set(x, g, z, Blocks.STONE_BRICKS.defaultBlockState());
                else if (r <= 4.6) {
                    set(x, g - 1, z, Blocks.WATER.defaultBlockState());
                    set(x, g - 2, z, Blocks.STONE_BRICKS.defaultBlockState());
                }
            }
        }
        int wx = tx + 7, wz = tz;
        for (int y = g; y < g + 11; y++) {
            set(wx - 1, y, wz - 1, Blocks.SPRUCE_FENCE.defaultBlockState());
            set(wx + 1, y, wz + 1, Blocks.SPRUCE_FENCE.defaultBlockState());
            set(wx - 1, y, wz + 1, Blocks.SPRUCE_FENCE.defaultBlockState());
            set(wx + 1, y, wz - 1, Blocks.SPRUCE_FENCE.defaultBlockState());
        }
        fill(wx - 1, g + 11, wz - 1, wx + 1, g + 11, wz + 1, Blocks.SPRUCE_SLAB.defaultBlockState());
        for (int i = -2; i <= 2; i++) {
            set(wx - 2, g + 13 + i, wz, Blocks.SPRUCE_TRAPDOOR.defaultBlockState());
            set(wx - 2, g + 13, wz + i, Blocks.SPRUCE_TRAPDOOR.defaultBlockState());
        }
        set(wx - 1, g + 13, wz, Blocks.SPRUCE_FENCE.defaultBlockState());
        set(wx, g + 13, wz, Blocks.SPRUCE_FENCE.defaultBlockState());
        set(wx + 1, g + 13, wz, Blocks.IRON_TRAPDOOR.defaultBlockState());
        // a corral fence
        for (int x = cx + 4; x <= cx + 40; x++) {
            set(x, g, cz - 16, Blocks.OAK_FENCE.defaultBlockState());
            set(x, g, cz - 34, Blocks.OAK_FENCE.defaultBlockState());
        }
        for (int z = cz - 34; z <= cz - 16; z++) {
            set(cx + 4, g, z, Blocks.OAK_FENCE.defaultBlockState());
            set(cx + 40, g, z, Blocks.OAK_FENCE.defaultBlockState());
        }
    }

    /** Base Camp: barracks, a mess hall, the water tower and tents, on an old ranch. */
    private void baseCamp(int cx, int cz) {
        desert(cx, cz, 70);
        for (int i = 0; i < 4; i++) barracks(cx - 30 + i * 12, cz - 20, 6, 18);
        barracks(cx - 30, cz + 8, 10, 24);
        sign(cx - 25, g + 1, cz + 7, Direction.NORTH, "MESS HALL", "", "", "");
        // the water tower
        int wx = cx + 25, wz = cz + 10;
        for (int y = g; y < g + 9; y++) {
            for (int sx = -1; sx <= 1; sx += 2) for (int sz = -1; sz <= 1; sz += 2) set(wx + sx * 2, y, wz + sz * 2, Blocks.SPRUCE_FENCE.defaultBlockState());
        }
        for (int y = g + 9; y < g + 14; y++) {
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
                if (Math.abs(dx) == 2 && Math.abs(dz) == 2) continue;
                set(wx + dx, y, wz + dz, Blocks.SPRUCE_PLANKS.defaultBlockState());
            }
        }
        // tents
        for (int r = 0; r < 2; r++) {
            for (int c = 0; c < 6; c++) {
                int tx = cx - 30 + c * 8, tz = cz + 40 + r * 8;
                for (int dx = 0; dx < 5; dx++) for (int dz = 0; dz < 4; dz++) {
                    int edge = Math.min(Math.min(dx, 4 - dx), 1);
                    set(tx + dx, g + edge, tz + dz, Blocks.WHITE_WOOL.defaultBlockState());
                }
                set(tx + 2, g, tz, Blocks.AIR.defaultBlockState());
            }
        }
        // the flag pole
        for (int y = g; y < g + 12; y++) set(cx, y, cz, Blocks.IRON_BARS.defaultBlockState());
        sign(cx, g + 1, cz + 1, Direction.SOUTH, "BASE CAMP", "10 mi from zero", "about 125 men", "lived here");
    }

    private void barracks(int x0, int z0, int w, int l) {
        BlockState wall = Blocks.SPRUCE_PLANKS.defaultBlockState();
        fill(x0, g - 1, z0, x0 + w, g - 1, z0 + l, wall);
        for (int y = g; y <= g + 2; y++) {
            for (int x = x0; x <= x0 + w; x++) {
                set(x, y, z0, wall);
                set(x, y, z0 + l, wall);
            }
            for (int z = z0; z <= z0 + l; z++) {
                set(x0, y, z, z % 3 == 0 && y == g + 1 ? Blocks.GLASS_PANE.defaultBlockState() : wall);
                set(x0 + w, y, z, z % 3 == 0 && y == g + 1 ? Blocks.GLASS_PANE.defaultBlockState() : wall);
            }
        }
        // a gable roof of tar paper
        int half = w / 2 + 1;
        for (int i = 0; i <= half; i++) {
            for (int z = z0 - 1; z <= z0 + l + 1; z++) {
                set(x0 - 1 + i, g + 3 + i, z, Blocks.DARK_OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST));
                set(x0 + w + 1 - i, g + 3 + i, z, Blocks.DARK_OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.WEST));
            }
        }
        set(x0 + w / 2, g, z0, Blocks.AIR.defaultBlockState());
        set(x0 + w / 2, g + 1, z0, Blocks.AIR.defaultBlockState());
    }
}
