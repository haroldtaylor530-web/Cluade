package com.harold.corpsedecay.world;

import java.util.ArrayList;
import java.util.List;

import com.harold.corpsedecay.Config;
import com.harold.corpsedecay.corpse.CorpseEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.StructureTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;

/**
 * The crews of shipwrecks. Wherever a shipwreck was generated, some of the people aboard went down
 * with it: three to six of them lie on the decks and in the hold, old bones in the clothes of a
 * pirate crew (a captain in a dark coat and tricorn with a cutlass and a spyglass, hands in
 * bandanas, shirts, boots, boarding axes, bows, crossbows). Which spots they lie in is fixed by the
 * ship, so each chunk the ship covers adds only the ones that are in it.
 */
public class PirateFeature extends ModFeature {
    private static final boolean DEBUG = Boolean.getBoolean("corpsedecay.gentest");
    private static final org.slf4j.Logger LOG = com.mojang.logging.LogUtils.getLogger();

    /** every crewman carries this tag */
    public static final String CREW_TAG = "corpsedecay_crew";

    public PirateFeature() {
    }

    @Override
    public boolean place(ModFeature.Ctx ctx) {
        if (DEBUG) LOG.info("PIRATE feature runs in chunk {}", ChunkPos.containing(ctx.origin()));
        if (!Config.REMAINS.get()) return false;
        WorldGenLevel level = ctx.level();
        ChunkPos here = ChunkPos.containing(ctx.origin());
        ChunkAccess chunk = level.getChunk(here.x(), here.z());
        Registry<Structure> registry = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
        boolean any = false;
        for (var e : chunk.getAllReferences().entrySet()) {
            if (!isShipwreck(registry, e.getKey())) continue;
            for (long packed : e.getValue()) {
                ChunkPos sp = ChunkPos.unpack(packed);
                StructureStart start = level.getChunk(sp.x(), sp.z(), ChunkStatus.STRUCTURE_STARTS).getStartForStructure(e.getKey());
                if (start == null || start.getPieces().isEmpty()) continue;
                List<BoundingBox> boxes = new ArrayList<>();
                for (StructurePiece piece : start.getPieces()) boxes.add(piece.getBoundingBox());
                if (DEBUG) LOG.info("PIRATE chunk {} sees ship started in {} with {} pieces, box {}", here, sp, boxes.size(), boxes.get(0));
                RandomSource rand = RandomSource.create(level.getSeed() ^ (packed * 0x9E3779B97F4A7C15L) ^ 0x5EA10FL);
                any |= crewIn(level, boxes, here, rand) > 0;
            }
        }
        return any;
    }

    public static boolean isShipwreck(Registry<Structure> registry, Structure s) {
        return registry.wrapAsHolder(s).is(StructureTags.SHIPWRECK);
    }

    /**
     * The crew of a ship made of these boxes. Each of them has a spot fixed by {@code rand}; those
     * whose spot is in {@code only} (or all of them if {@code only} is null) are placed, on a plank
     * floor in their spot's chunk. Returns how many.
     */
    public static int crewIn(WorldGenLevel level, List<BoundingBox> boxes, ChunkPos only, RandomSource rand) {
        return crewIn(level, boxes, only, rand, false);
    }

    /** How far from the middle of another mod's wreck (whose bounds can take in a lot of land round it) to look for deck. */
    private static final int STRICT_REACH = 20;

    /**
     * {@code strict}: the boxes may be much bigger than the ship (another mod's wreck), so only look
     * near their middle, only on planks and slabs, and never under rock or earth (a mineshaft, a cave).
     */
    public static int crewIn(WorldGenLevel level, List<BoundingBox> boxes, ChunkPos only, RandomSource rand, boolean strict) {
        if (boxes.isEmpty()) return 0;
        int cx = 0, cz = 0;
        for (BoundingBox b : boxes) {
            cx += b.getCenter().getX();
            cz += b.getCenter().getZ();
        }
        cx /= boxes.size();
        cz /= boxes.size();
        int crew = 3 + rand.nextInt(4);
        int placed = 0;
        List<BlockPos> used = new ArrayList<>();
        for (int i = 0; i < crew; i++) {
            RandomSource mine = RandomSource.create(rand.nextLong());
            BoundingBox box = boxes.get(mine.nextInt(boxes.size()));
            int hx = box.minX() + mine.nextInt(box.getXSpan()), hz = box.minZ() + mine.nextInt(box.getZSpan());
            boolean captain = i == 0 && mine.nextFloat() < 0.75F;
            ChunkPos home = ChunkPos.containing(new BlockPos(hx, 0, hz));
            if (only != null && !home.equals(only)) continue;
            if (DEBUG) LOG.info("PIRATE member {} home {} in box {}", i, home, box);
            // somewhere on a plank floor in that chunk, starting at its spot
            int minX = Math.max(box.minX(), home.getMinBlockX()), maxX = Math.min(box.maxX(), home.getMaxBlockX());
            int minZ = Math.max(box.minZ(), home.getMinBlockZ()), maxZ = Math.min(box.maxZ(), home.getMaxBlockZ());
            if (strict) {
                minX = Math.max(box.minX(), cx - STRICT_REACH);
                maxX = Math.min(box.maxX(), cx + STRICT_REACH);
                minZ = Math.max(box.minZ(), cz - STRICT_REACH);
                maxZ = Math.min(box.maxZ(), cz + STRICT_REACH);
                if (minX > maxX || minZ > maxZ) continue;
            }
            for (int tries = 0; tries < (strict ? 200 : 80); tries++) {
                int x = tries == 0 && !strict ? hx : minX + mine.nextInt(maxX - minX + 1);
                int z = tries == 0 && !strict ? hz : minZ + mine.nextInt(maxZ - minZ + 1);
                if (strict && (x - cx) * (x - cx) + (z - cz) * (z - cz) > STRICT_REACH * STRICT_REACH) continue;
                BlockPos floor = strict ? strictFloorAt(level, x, z, box) : floorAt(level, x, z, box);
                if (floor == null) continue;
                boolean crowded = false;
                for (BlockPos u : used) crowded |= Math.abs(u.getX() - floor.getX()) + Math.abs(u.getZ() - floor.getZ()) <= 1 && Math.abs(u.getY() - floor.getY()) <= 1;
                if (crowded) continue;
                used.add(floor);
                if (DEBUG) LOG.info("PIRATE member {} at {}", i, floor);
                if (crewMember(level, floor, mine, captain) != null) placed++;
                break;
            }
        }
        return placed;
    }

    /**
     * Something a body can lie on aboard a ship: planks, a log lying on its side, the upper half of
     * a slab (other mods' wrecks are built of all sorts of wood).
     */
    static boolean isDeck(net.minecraft.world.level.block.state.BlockState s) {
        if (s.is(BlockTags.PLANKS)) return true;
        if (s.is(BlockTags.LOGS) && s.hasProperty(net.minecraft.world.level.block.RotatedPillarBlock.AXIS)) {
            return s.getValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS) != net.minecraft.core.Direction.Axis.Y;
        }
        if (s.is(BlockTags.WOODEN_SLABS) && s.hasProperty(net.minecraft.world.level.block.SlabBlock.TYPE)) {
            return s.getValue(net.minecraft.world.level.block.SlabBlock.TYPE) != net.minecraft.world.level.block.state.properties.SlabType.BOTTOM;
        }
        return false;
    }

    /** Like {@link #floorAt}, but planks and slabs only, and open to the sky or the sea above (not under rock). */
    private static BlockPos strictFloorAt(WorldGenLevel level, int x, int z, BoundingBox box) {
        for (int y = box.maxY(); y >= box.minY(); y--) {
            BlockPos p = new BlockPos(x, y, z);
            net.minecraft.world.level.block.state.BlockState s = level.getBlockState(p);
            if (!s.is(BlockTags.PLANKS) && !(isDeck(s) && s.is(BlockTags.WOODEN_SLABS))) continue;
            if (!level.getBlockState(p.above()).getCollisionShape(level, p.above()).isEmpty()) continue;
            if (underGround(level, p)) continue;
            return p;
        }
        return null;
    }

    /** Whether there's rock or earth over this spot (a mineshaft, a cave, a cellar) rather than sky, sea or the ship. */
    private static boolean underGround(WorldGenLevel level, BlockPos p) {
        // well below the sea floor or the land surface here: a cave or a mine, not the wreck
        int surface = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR, p.getX(), p.getZ());
        if (p.getY() < surface - 4) return true;
        for (int dy = 1; dy <= 16; dy++) {
            net.minecraft.world.level.block.state.BlockState s = level.getBlockState(p.above(dy));
            if (s.is(BlockTags.BASE_STONE_OVERWORLD) || com.harold.corpsedecay.Compat.isDirt(s) || s.is(BlockTags.SAND) || s.is(Blocks.GRAVEL)
                    || s.is(BlockTags.TERRACOTTA) || s.is(Blocks.COBBLESTONE) || s.is(Blocks.MOSSY_COBBLESTONE) || s.is(BlockTags.LEAVES)) {
                return true;
            }
        }
        return false;
    }

    /** The top of a plank floor in this column of the ship with room to lie on it, or null. */
    private static BlockPos floorAt(WorldGenLevel level, int x, int z, BoundingBox box) {
        for (int y = box.maxY(); y >= box.minY(); y--) {
            BlockPos p = new BlockPos(x, y, z);
            if (!isDeck(level.getBlockState(p))) continue;
            if (!level.getBlockState(p.above()).getCollisionShape(level, p.above()).isEmpty()) continue;
            return p;
        }
        return null;
    }

    // ---- the crew ------------------------------------------------------------------------------------

    /** A drowned sailor lying with their head on this deck block, in a pirate's clothes. */
    public static CorpseEntity crewMember(WorldGenLevel level, BlockPos floor, RandomSource rand, boolean captain) {
        boolean wet = !level.getFluidState(floor.above()).isEmpty();
        float r = rand.nextFloat();
        EntityType<?> mob = captain ? (rand.nextBoolean() ? net.minecraft.world.entity.EntityTypes.PILLAGER : net.minecraft.world.entity.EntityTypes.VINDICATOR)
                : r < 0.40F ? net.minecraft.world.entity.EntityTypes.PILLAGER : r < 0.55F ? net.minecraft.world.entity.EntityTypes.VINDICATOR : r < 0.80F ? net.minecraft.world.entity.EntityTypes.SKELETON
                : wet && r < 0.92F ? net.minecraft.world.entity.EntityTypes.DROWNED : net.minecraft.world.entity.EntityTypes.ZOMBIE;
        int material = !wet ? CorpseEntity.BLEACHED : rand.nextFloat() < 0.7F ? CorpseEntity.OLD : CorpseEntity.MOSSY;
        CorpseEntity body = RemainsFeature.placeBody(level.getLevel(), level, floor, mob, rand, material, 0.05 + rand.nextDouble() * 0.1);
        if (body == null) return null;
        body.addTag(CREW_TAG);
        if (captain) dressCaptain(body, rand);
        else dressSailor(body, rand);
        if (rand.nextFloat() < 0.12F) body.addOldArrow(rand);
        if (wet) {
            if (rand.nextFloat() < 0.35F) body.addGrowth(Blocks.SEA_PICKLE, 0.5F, rand);
            if (rand.nextFloat() < 0.2F) body.addGrowth(Blocks.DEAD_BRAIN_CORAL, 0.4F, rand);
        } else if (rand.nextFloat() < 0.4F) {
            body.addGrowth(Blocks.COBWEB, 0.8F, rand);
        }
        level.addFreshEntity(body);
        return body;
    }

    /** A tricorn, a long dark coat, breeches, boots, a cutlass, and a spyglass or a compass. */
    private static void dressCaptain(CorpseEntity body, RandomSource rand) {
        body.giveGear(EquipmentSlot.HEAD, dyed(Items.LEATHER_HELMET, 0x1B1B20, rand));
        body.giveGear(EquipmentSlot.CHEST, dyed(Items.LEATHER_CHESTPLATE, rand.nextBoolean() ? 0x20304F : 0x2B2B33, rand));
        body.giveGear(EquipmentSlot.LEGS, dyed(Items.LEATHER_LEGGINGS, 0xCFC6AE, rand));
        body.giveGear(EquipmentSlot.FEET, dyed(Items.LEATHER_BOOTS, 0x17130F, rand));
        body.giveGear(EquipmentSlot.MAINHAND, worn(new ItemStack(Items.IRON_SWORD), rand));
        if (rand.nextFloat() < 0.8F) body.giveGear(EquipmentSlot.OFFHAND, new ItemStack(rand.nextFloat() < 0.7F ? Items.SPYGLASS : Items.COMPASS));
    }

    private static final int[] BANDANAS = {0x44546E, 0xB8AE96, 0x5F4B32, 0x2B2B2B, 0x6E6A5A};
    private static final int[] SHIRTS = {0xCFC5AB, 0x8A8472, 0x3F4F66, 0xA39A80, 0x5E5648};

    /** A bandana, a shirt, maybe breeches and boots, and a cutlass, boarding axe, bow or crossbow. */
    private static void dressSailor(CorpseEntity body, RandomSource rand) {
        if (rand.nextFloat() < 0.55F) body.giveGear(EquipmentSlot.HEAD, dyed(Items.LEATHER_HELMET, BANDANAS[rand.nextInt(BANDANAS.length)], rand));
        if (rand.nextFloat() < 0.7F) body.giveGear(EquipmentSlot.CHEST, dyed(Items.LEATHER_CHESTPLATE, SHIRTS[rand.nextInt(SHIRTS.length)], rand));
        if (rand.nextFloat() < 0.5F) body.giveGear(EquipmentSlot.LEGS, dyed(Items.LEATHER_LEGGINGS, 0x4A3B2C, rand));
        if (rand.nextFloat() < 0.5F) body.giveGear(EquipmentSlot.FEET, dyed(Items.LEATHER_BOOTS, 0x2B2118, rand));
        float w = rand.nextFloat();
        Item weapon = w < 0.35F ? Items.IRON_SWORD : w < 0.5F ? Items.IRON_AXE : w < 0.7F ? Items.BOW : w < 0.85F ? Items.CROSSBOW : null;
        if (weapon != null) body.giveGear(EquipmentSlot.MAINHAND, worn(new ItemStack(weapon), rand));
        if (rand.nextFloat() < 0.1F) body.giveGear(EquipmentSlot.OFFHAND, new ItemStack(Items.COMPASS));
    }

    static ItemStack dyed(Item item, int colour, RandomSource rand) {
        ItemStack s = new ItemStack(item);
        int r = clamp(((colour >> 16) & 255) + rand.nextInt(13) - 6), g = clamp(((colour >> 8) & 255) + rand.nextInt(13) - 6),
                b = clamp((colour & 255) + rand.nextInt(13) - 6);
        s.set(net.minecraft.core.component.DataComponents.DYED_COLOR, new net.minecraft.world.item.component.DyedItemColor((r << 16) | (g << 8) | b));
        return worn(s, rand);
    }

    private static int clamp(int v) {
        return Math.max(0, Math.min(255, v));
    }

    private static ItemStack worn(ItemStack s, RandomSource rand) {
        if (s.isDamageableItem()) s.setDamageValue((int) (s.getMaxDamage() * (0.5F + rand.nextFloat() * 0.4F)));
        return s;
    }
}
