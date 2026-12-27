package com.harold.groundzero.blast;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

import com.harold.groundzero.ModContent;
import com.harold.groundzero.block.LayerBlock;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** What one blast does to one chunk: the flash, then the shock, then the ash. */
public final class ChunkEffects {
    private ChunkEffects() {
    }

    /** set without neighbour updates (so nothing cascades), but sent to clients and relit */
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    /** how deep into a column the flash is followed (walls, overhangs, things under trees) */
    private static final int SCAN = 24;

    // ---- the flash ------------------------------------------------------------------------------------
    /** Scorches everything in the chunk that can see the fireball. Returns blocks changed. */
    public static int thermal(ServerLevel level, LevelChunk chunk, Blast b) {
        int changed = 0, fires = 0;
        int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        Vec3 burst = b.burst();
        // at Trinity the green glass covered the desert out to about 350 m, further than the fireball itself
        // reached: sand drawn up into it rained back down molten
        double fusedR = b.r.fireball() > b.height() ? Math.sqrt(b.r.fireball() * b.r.fireball() - b.height() * b.height()) * 1.45 : -1;
        // water the fireball touches boils away; the sea rushes back into the hole afterwards
        double vapR = b.r.fireball() * 0.15;
        double wetR = b.r.fireball() > b.height() ? Math.sqrt(b.r.fireball() * b.r.fireball() - b.height() * b.height()) : -1;
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                int x = x0 + lx, z = z0 + lz;
                double gr = b.groundRange(x + 0.5, z + 0.5);
                if (gr < vapR) {
                    // right under the burst, anything built (the shot tower, a building) is vaporised;
                    // at Trinity only stumps of the tower's concrete footings were left
                    int top0 = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, lx, lz);
                    for (int y = top0; y >= (int) Math.floor(b.groundY); y--) {
                        BlockState s0 = chunk.getBlockState(p.set(x, y, z));
                        if (s0.isAir() || Materials.terrain(s0) || !s0.getFluidState().isEmpty()) continue;
                        if (b.slant(x + 0.5, y + 0.5, z + 0.5) > vapR) continue;
                        level.setBlock(p, Blocks.AIR.defaultBlockState(), FLAGS);
                        changed++;
                    }
                }
                if (gr < wetR) changed += evaporate(level, chunk, b, x, z, gr, wetR, p);
                if (gr > b.r.burns() * 1.05) continue;
                // the horizontal face pointing at the burst
                double dx = b.x - (x + 0.5), dz = b.z - (z + 0.5);
                Direction side = Math.abs(dx) > Math.abs(dz) ? (dx > 0 ? Direction.EAST : Direction.WEST) : (dz > 0 ? Direction.SOUTH : Direction.NORTH);
                int top = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, lx, lz);
                boolean covered = false;
                int terrainRun = 0;
                for (int y = top; y > top - SCAN && y > level.getMinBuildHeight(); y--) {
                    BlockState s = chunk.getBlockState(p.set(x, y, z));
                    if (s.isAir()) continue;
                    BlockPos sidePos = p.relative(side);
                    BlockState sideState = level.getBlockState(sidePos);
                    boolean sideOpen = !Sight.blocks(sideState, sidePos.getX(), sidePos.getY(), sidePos.getZ());
                    if (!covered || sideOpen) {
                        // the face to test: the top if nothing is over it, else the side facing the burst
                        Vec3 face = !covered ? new Vec3(x + 0.5, y + 1.02, z + 0.5)
                                : new Vec3(x + 0.5 + side.getStepX() * 0.52, y + 0.5, z + 0.5 + side.getStepZ() * 0.52);
                        Vec3 toBurst = burst.subtract(face);
                        double slant = toBurst.length();
                        double cos = !covered ? Math.max(toBurst.y / slant, 0.0) : Math.abs(side.getAxis() == Direction.Axis.X ? toBurst.x : toBurst.z) / slant;
                        cos = Math.max(cos, 0.25); // rough surfaces catch heat at any angle
                        // under the fireball's footprint the ground was engulfed, and molten sand rained
                        // back over it: no shadow, no grazing angle
                        boolean engulfed = gr < fusedR && !covered;
                        if (engulfed) cos = 1;
                        double q = Physics.fluence(b.kt, slant) * cos;
                        if (q >= 4 && (engulfed || Sight.clear(level, face, burst))) {
                            BlockState n = Materials.heat(s, q, gr < fusedR, (int) (Mth.getSeed(x, y, z) ^ b.id));
                            if (n != null && n.is(ModContent.TRINITITE_LAYER.get())) {
                                // the crust lies on the sand rather than replacing it
                                BlockPos up = p.above();
                                if (!covered && level.getBlockState(up).isAir()) {
                                    level.setBlock(up, n, FLAGS);
                                    changed++;
                                }
                            } else if (n != null && n != s) {
                                if (n.is(Blocks.FIRE)) {
                                    if (fires < 6) {
                                        fires++;
                                        level.setBlock(p, n, FLAGS);
                                        changed++;
                                    } else {
                                        level.setBlock(p, Blocks.AIR.defaultBlockState(), FLAGS);
                                    }
                                } else {
                                    level.setBlock(p, n, FLAGS);
                                    changed++;
                                }
                            }
                        }
                    }
                    if (s.canOcclude() || !s.getFluidState().isEmpty()) {
                        covered = true;
                        if (Materials.terrain(s) && !sideOpen) {
                            if (++terrainRun >= 3) break;
                        } else {
                            terrainRun = 0;
                        }
                    }
                }
            }
        }
        return changed;
    }

    /** Boils off the water, ice and snow in one column where the fireball sat on it. */
    private static int evaporate(ServerLevel level, LevelChunk chunk, Blast b, int x, int z, double gr, double wetR, BlockPos.MutableBlockPos p) {
        int top = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15);
        // the depth boiled away: several metres under the middle of a big fireball, little at its edge
        double depth = 2 + (Physics.craterDepth(b.r.crater()) + b.r.fireball() * 0.05) * (1 - (gr / wetR) * (gr / wetR));
        int n = 0;
        for (int y = top; y > top - depth - 1 && y > level.getMinBuildHeight(); y--) {
            BlockState s = chunk.getBlockState(p.set(x, y, z));
            if (s.isAir()) continue;
            if (b.slant(x + 0.5, y + 0.5, z + 0.5) > b.r.fireball()) break;
            if (s.getFluidState().is(net.minecraft.tags.FluidTags.WATER)) {
                if (s.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED)) {
                    level.setBlock(p, s.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED, false), FLAGS);
                } else {
                    level.setBlock(p, Blocks.AIR.defaultBlockState(), FLAGS);
                }
                n++;
            } else if (s.is(net.minecraft.tags.BlockTags.ICE) || s.is(net.minecraft.tags.BlockTags.SNOW) || s.is(Blocks.SNOW)) {
                level.setBlock(p, Blocks.AIR.defaultBlockState(), FLAGS);
                n++;
            } else {
                break;
            }
        }
        if (n > 0 && (x & 3) == 0 && (z & 3) == 0) {
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD, x + 0.5, top + 1, z + 0.5, 3, 1.5, 1, 1.5, 0.05);
        }
        return n;
    }

    // ---- the shock -----------------------------------------------------------------------------------
    /** Digs the crater, knocks down what the overpressure can break, lays trees over. */
    public static int blast(ServerLevel level, LevelChunk chunk, Blast b, RandomSource rand) {
        int changed = 0;
        int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        LongOpenHashSet treesDone = new LongOpenHashSet();
        double rc = b.r.crater();
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                int x = x0 + lx, z = z0 + lz;
                double gr = b.groundRange(x + 0.5, z + 0.5);
                if (rc > 0 && gr < rc * 1.6) {
                    changed += crater(level, chunk, b, x, z, gr, rand);
                    continue;
                }
                int top = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, lx, lz);
                double psi = Physics.overpressure(b.kt, b.slant(x + 0.5, top, z + 0.5));
                if (psi < 0.5) continue;
                // away from ground zero
                double wx = (x + 0.5 - b.x) / Math.max(gr, 1), wz = (z + 0.5 - b.z) / Math.max(gr, 1);
                int removed = 0, groundY = Integer.MIN_VALUE;
                for (int y = top; y > level.getMinBuildHeight(); y--) {
                    BlockState s = chunk.getBlockState(p.set(x, y, z));
                    if (s.isAir()) continue;
                    if (Materials.terrain(s) || !s.getFluidState().isEmpty()) {
                        groundY = y;
                        break;
                    }
                    if (s.is(BlockTags.LOGS)) {
                        if (psi >= 1) changed += Trees.hit(level, p.immutable(), psi, wx, wz, rand, treesDone);
                        continue;
                    }
                    if (s.is(BlockTags.LEAVES)) {
                        if (psi >= 4 || (psi >= 1 && rand.nextFloat() < (psi - 1) * 0.3)) {
                            level.setBlock(p, Blocks.AIR.defaultBlockState(), FLAGS);
                            changed++;
                        }
                        continue;
                    }
                    double need = Materials.strength(s) * (0.8 + rand.nextFloat() * 0.5);
                    if (psi >= need) {
                        if (s.canOcclude()) removed++;
                        level.setBlock(p, Blocks.AIR.defaultBlockState(), FLAGS);
                        changed++;
                    } else if (s.canOcclude() || (s.getBlock() instanceof net.minecraft.world.level.block.TrapDoorBlock
                            && !s.getValue(net.minecraft.world.level.block.TrapDoorBlock.OPEN))) {
                        // a solid roof (or a shut hatch) that held: what is under it (a room, a bunker) is sheltered
                        break;
                    }
                }
                // what came down lies about as rubble
                if (removed > 0 && groundY != Integer.MIN_VALUE) {
                    int layers = Math.min(8 * 3, Math.round(removed * (0.6F + rand.nextFloat() * 0.6F)));
                    changed += pile(level, p.set(x, groundY + 1, z), ModContent.RUBBLE.get(), layers);
                }
            }
        }
        return changed;
    }

    /** Lays {@code layers} layers of ash or rubble on top of whatever is at {@code at} or above. */
    static int pile(ServerLevel level, BlockPos.MutableBlockPos at, LayerBlock block, int layers) {
        int placed = 0;
        int guard = 0;
        while (layers > 0 && guard++ < 6) {
            BlockState here = level.getBlockState(at);
            // the glass crust stays: debris is not laid over it in place of it
            if (here.is(ModContent.TRINITITE_LAYER.get()) && block != ModContent.TRINITITE_LAYER.get()) return placed;
            if (here.is(block)) {
                int have = here.getValue(LayerBlock.LAYERS);
                if (have >= 8) {
                    at.move(0, 1, 0);
                    continue;
                }
                int add = Math.min(8 - have, layers);
                level.setBlock(at, block.add(here, add), FLAGS);
                layers -= add;
                placed++;
                if (have + add >= 8) at.move(0, 1, 0);
            } else if (here.isAir() || (here.canBeReplaced() && here.getFluidState().isEmpty())) {
                BlockState below = level.getBlockState(at.below());
                if (!below.isFaceSturdy(level, at.below(), Direction.UP) && !below.is(block)) return placed;
                int add = Math.min(8, layers);
                level.setBlock(at, block.add(Blocks.AIR.defaultBlockState(), add), FLAGS);
                layers -= add;
                placed++;
                if (add >= 8) at.move(0, 1, 0);
            } else {
                return placed;
            }
        }
        return placed;
    }

    /** The bowl the fireball digs when it touches the ground, with its raised lip. */
    private static int crater(ServerLevel level, LevelChunk chunk, Blast b, int x, int z, double gr, RandomSource rand) {
        double rc = b.r.crater(), depth = Physics.craterDepth(rc);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int top = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15);
        int changed = 0;
        // a little ragged, not a perfect bowl
        double wobble = (Mth.getSeed(x, 0, z) & 255) / 255.0 * 0.06 - 0.03;
        double f = gr / rc + wobble;
        if (f < 1) {
            int floor = (int) Math.floor(b.groundY - depth * (1 - f * f));
            floor = Math.max(floor, level.getMinBuildHeight() + 1);
            for (int y = top; y > floor; y--) {
                p.set(x, y, z);
                if (!level.getBlockState(p).isAir()) {
                    level.setBlock(p, Blocks.AIR.defaultBlockState(), FLAGS);
                    changed++;
                }
            }
            // what the floor is lined with depends on the ground: sand fuses to trinitite where the
            // fireball sat; soil and rock are left as baked earth and broken rock
            p.set(x, floor, z);
            BlockState was = level.getBlockState(p);
            // only line ground that is there (the bowl never hangs in the air)
            if (!was.is(Blocks.BEDROCK) && !was.isAir()) {
                BlockState lining;
                if (Materials.isSand(was) || Materials.isSand(level.getBlockState(p.above()))) {
                    // at Trinity the whole crater was glazed green: line the floor and the step below
                    // it, so the sides of the steps show glass too, not raw sand
                    lining = ModContent.TRINITITE.get().defaultBlockState();
                    BlockPos under = p.below();
                    if (Materials.isSand(level.getBlockState(under))) {
                        level.setBlock(under, lining, FLAGS);
                        changed++;
                    }
                } else if (was.is(BlockTags.BASE_STONE_OVERWORLD)) {
                    lining = f < 0.55 ? ModContent.SCORCHED_STONE.get().defaultBlockState()
                            : (rand.nextFloat() < 0.5F ? Blocks.COBBLESTONE.defaultBlockState() : Blocks.GRAVEL.defaultBlockState());
                } else {
                    lining = f < 0.55 ? ModContent.SCORCHED_EARTH.get().defaultBlockState()
                            : (rand.nextFloat() < 0.6F ? Blocks.COARSE_DIRT.defaultBlockState() : Blocks.GRAVEL.defaultBlockState());
                }
                level.setBlock(p, lining, FLAGS);
                changed++;
            }
        } else {
            // the lip: thrown-out earth, a low smooth mound highest at the rim and thinning outwards.
            // Its surface is one smooth height (not per-column noise on top of bumpy ground), finished with
            // partial layers so it slopes instead of standing up in pillars, and it fades into the natural
            // ground at the outer edge
            double t = Math.max(0, Math.min(1, (f - 1) / 0.6));
            double lipH = depth * 0.12 * Math.pow(1 - t, 1.5);
            // everything standing here is swept away down to the natural ground: buildings however tall
            // (stone and terracotta in a wall are not ground), and hills well above the burst point
            int ground = Integer.MIN_VALUE;
            boolean sandy = false;
            int lowest = Math.max(level.getMinBuildHeight() + 1, (int) Math.floor(b.groundY) - 40);
            for (int y = top; y >= lowest; y--) {
                BlockState s = level.getBlockState(p.set(x, y, z));
                if (s.isAir()) continue;
                if (!s.getFluidState().isEmpty() || (Materials.terrain(s) && y <= b.groundY + 12 && grounded(level, p, y))) {
                    ground = y;
                    sandy = Materials.isSand(s);
                    break;
                }
                level.setBlock(p, Blocks.AIR.defaultBlockState(), FLAGS);
                changed++;
            }
            if (ground == Integer.MIN_VALUE) return changed;
            if (!level.getBlockState(p.set(x, ground, z)).getFluidState().isEmpty()) return changed;
            // the smooth surface: near the rim it is the mound over the burst ground, further out it blends
            // into this column's own ground (smoothstep), so there is no step where the lip ends
            double w = t * t * (3 - 2 * t);
            double surface = (1 - w) * (b.groundY + 1 + lipH) + w * (ground + 1);
            // the lip is a blanket of thrown-out earth over the ground that is there, never a wall: where
            // the land falls away from ground zero (a slope, a valley) it follows the ground down, only
            // ever as thick as the throw-out is
            surface = Math.min(surface, ground + 1 + lipH + 0.5);
            int base = (int) Math.floor(surface);
            int layers = Math.max(1, Math.min(8, (int) Math.round((surface - base) * 8)));
            // knock bumps down to the surface (the blast scoured them); hollows get no more than the blanket
            if (ground > base && ground - base <= 8) {
                for (int y = ground; y > base; y--) {
                    BlockState s = level.getBlockState(p.set(x, y, z));
                    if (!s.isAir() && s.getFluidState().isEmpty()) {
                        level.setBlock(p, Blocks.AIR.defaultBlockState(), FLAGS);
                        changed++;
                    }
                }
                ground = base;
            }
            if (ground > base) return changed;
            BlockState fill = (sandy ? Blocks.SAND : Blocks.COARSE_DIRT).defaultBlockState();
            for (int y = ground + 1; y <= base; y++) {
                level.setBlock(p.set(x, y, z), fill, FLAGS);
                changed++;
            }
            BlockState cap = sandy ? ModContent.TRINITITE_LAYER.get().defaultBlockState().setValue(LayerBlock.LAYERS, layers)
                    : ModContent.RUBBLE.get().defaultBlockState().setValue(LayerBlock.LAYERS, layers);
            level.setBlock(p.set(x, base + 1, z), cap, FLAGS);
            changed++;
        }
        return changed;
    }

    /**
     * Whether a terrain block is really the ground and not part of a building made of the same stuff (a
     * village's terracotta or sandstone walls): the ground has more ground under it, a wall stands on a
     * floor or a foundation.
     */
    private static boolean grounded(ServerLevel level, BlockPos.MutableBlockPos p, int y) {
        int x = p.getX(), z = p.getZ();
        BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
        for (int dy = 1; dy <= 3; dy++) {
            BlockState s = level.getBlockState(q.set(x, y - dy, z));
            if (!Materials.terrain(s) && s.getFluidState().isEmpty()) {
                p.set(x, y, z);
                return false;
            }
        }
        p.set(x, y, z);
        return true;
    }

    // ---- the ash ------------------------------------------------------------------------------------
    /** One fall of ash and soot over the burnt area; called a few times so it builds up. */
    public static int ash(ServerLevel level, LevelChunk chunk, Blast b, RandomSource rand, int pass) {
        int changed = 0;
        int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                int x = x0 + lx, z = z0 + lz;
                double gr = b.groundRange(x + 0.5, z + 0.5);
                if (gr < b.r.crater()) continue;
                double q = Physics.fluence(b.kt, b.slant(x, b.groundY, z));
                if (q < 15) continue;
                // heavier close in, patchy further out
                double expect = Math.min(3, q / 40.0) / 3.0;
                if (rand.nextDouble() > expect + 0.1) continue;
                int top = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, lx, lz);
                p.set(x, top, z);
                BlockState s = level.getBlockState(p);
                if (!s.getFluidState().isEmpty()) continue;
                // ash is what burned: thick where there were plants and buildings, only a light
                // wind-blown dusting over bare sand and rock, which have nothing to burn
                if (!s.is(ModContent.ASH.get()) && (Materials.isSand(s) || s.is(ModContent.TRINITITE_LAYER.get()) || s.is(ModContent.TRINITITE.get())
                        || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(Blocks.GRAVEL)) && rand.nextFloat() > 0.06F) continue;
                if (!s.is(ModContent.ASH.get())) p.move(0, 1, 0);
                changed += pile(level, p, ModContent.ASH.get(), 1 + (q > 60 && rand.nextFloat() < 0.5F ? 1 : 0));
            }
        }
        return changed;
    }

    /** Trees in the shock: stripped, bent away from the burst, or laid flat. */
    static final class Trees {
        private Trees() {
        }

        static int hit(ServerLevel level, BlockPos log, double psi, double wx, double wz, RandomSource rand, LongOpenHashSet done) {
            if (done.contains(log.asLong())) return 0;
            // walk down to the base of the trunk
            BlockPos.MutableBlockPos base = log.mutable();
            while (level.getBlockState(base.below()).is(BlockTags.LOGS) && base.getY() > level.getMinBuildHeight()) base.move(0, -1, 0);
            if (!Materials.terrain(level.getBlockState(base.below()))) {
                // a log in a building, or a branch: it is just wood
                if (psi >= 6) {
                    level.setBlock(log, Blocks.AIR.defaultBlockState(), FLAGS);
                    done.add(log.asLong());
                    return 1;
                }
                return 0;
            }
            // gather the tree
            List<BlockPos> logs = new ArrayList<>(), leaves = new ArrayList<>();
            ArrayDeque<BlockPos> todo = new ArrayDeque<>();
            LongOpenHashSet seen = new LongOpenHashSet();
            BlockPos root = base.immutable();
            todo.add(root);
            seen.add(root.asLong());
            while (!todo.isEmpty() && logs.size() + leaves.size() < 900) {
                BlockPos at = todo.poll();
                BlockState s = level.getBlockState(at);
                boolean isLog = s.is(BlockTags.LOGS);
                if (isLog) logs.add(at);
                else leaves.add(at);
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dy = -1; dy <= 1; dy++) {
                        for (int dz = -1; dz <= 1; dz++) {
                            if (dx == 0 && dy == 0 && dz == 0) continue;
                            if (!isLog && Math.abs(dx) + Math.abs(dy) + Math.abs(dz) > 1) continue;
                            BlockPos n = at.offset(dx, dy, dz);
                            if (n.getY() < root.getY() || Math.abs(n.getX() - root.getX()) > 9 || Math.abs(n.getZ() - root.getZ()) > 9
                                    || n.getY() - root.getY() > 40) continue;
                            if (!seen.add(n.asLong())) continue;
                            BlockState ns = level.getBlockState(n);
                            if (ns.is(BlockTags.LOGS) || (ns.is(BlockTags.LEAVES) && (!isLog || true))) todo.add(n);
                        }
                    }
                }
            }
            for (BlockPos l : logs) done.add(l.asLong());
            int changed = 0;
            if (psi < 2) {
                // only the leaves are torn off
                for (BlockPos l : leaves) {
                    if (rand.nextFloat() < (psi - 1) * 0.5) {
                        level.setBlock(l, Blocks.AIR.defaultBlockState(), FLAGS);
                        changed++;
                    }
                }
                return changed;
            }
            // remember what each block was, then clear the tree
            List<BlockState> logStates = new ArrayList<>(), leafStates = new ArrayList<>();
            for (BlockPos l : logs) logStates.add(level.getBlockState(l));
            for (BlockPos l : leaves) leafStates.add(level.getBlockState(l));
            for (BlockPos l : leaves) level.setBlock(l, Blocks.AIR.defaultBlockState(), FLAGS);
            for (BlockPos l : logs) level.setBlock(l, Blocks.AIR.defaultBlockState(), FLAGS);
            changed += logs.size() + leaves.size();
            int height = 0;
            for (BlockPos l : logs) height = Math.max(height, l.getY() - root.getY() + 1);
            if (psi >= 4) {
                // blown down: the trunk lies along the blast, pointing away from ground zero
                Direction.Axis axis = Math.abs(wx) > Math.abs(wz) ? Direction.Axis.X : Direction.Axis.Z;
                BlockState trunk = logStates.isEmpty() ? Blocks.OAK_LOG.defaultBlockState() : logStates.get(0);
                if (trunk.hasProperty(RotatedPillarBlock.AXIS)) trunk = trunk.setValue(RotatedPillarBlock.AXIS, axis);
                int trunkLen = 0;
                for (BlockPos l : logs) if (l.getX() == root.getX() && l.getZ() == root.getZ()) trunkLen++;
                double fx = wx, fz = wz;
                for (int i = 0; i < trunkLen; i++) {
                    int px = root.getX() + (int) Math.round(fx * (i + 1)), pz = root.getZ() + (int) Math.round(fz * (i + 1));
                    BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos(px, root.getY() + 1, pz);
                    // follow the ground
                    for (int k = 0; k < 6 && !level.getBlockState(at).isAir() && !level.getBlockState(at).canBeReplaced(); k++) at.move(0, 1, 0);
                    for (int k = 0; k < 6 && (level.getBlockState(at.below()).isAir() || level.getBlockState(at.below()).canBeReplaced()); k++) at.move(0, -1, 0);
                    if (level.getBlockState(at).isAir() || level.getBlockState(at).canBeReplaced()) {
                        level.setBlock(at, trunk, FLAGS);
                        changed++;
                    }
                }
                // a stump is often left
                if (psi < 12 && rand.nextFloat() < 0.6F) level.setBlock(root, logStates.isEmpty() ? trunk : logStates.get(0), FLAGS);
                return changed;
            }
            // bent: the higher up, the further it is pushed over
            double lean = (psi - 2) / 2.0; // 0 at 2 psi, 1 at 4 psi
            for (int i = 0; i < logs.size(); i++) {
                BlockPos l = logs.get(i);
                int k = l.getY() - root.getY();
                double off = lean * k * k / Math.max(height, 1) * 0.9;
                BlockPos to = l.offset((int) Math.round(wx * off), 0, (int) Math.round(wz * off));
                if (level.getBlockState(to).isAir() || level.getBlockState(to).canBeReplaced()) level.setBlock(to, logStates.get(i), FLAGS);
                // keep the trunk joined up where it shifted sideways
                if (k > 0 && (to.getX() != l.getX() || to.getZ() != l.getZ())) {
                    BlockPos fill = to.below();
                    if (level.getBlockState(fill).isAir()) level.setBlock(fill, logStates.get(i), FLAGS);
                }
            }
            for (int i = 0; i < leaves.size(); i++) {
                if (rand.nextFloat() < lean * 0.7) continue; // stripped
                BlockPos l = leaves.get(i);
                int k = l.getY() - root.getY();
                double off = lean * k * k / Math.max(height, 1) * 0.9 + lean;
                BlockPos to = l.offset((int) Math.round(wx * off), 0, (int) Math.round(wz * off));
                BlockState leaf = leafStates.get(i);
                // bent trees keep their leaves rather than having them decay off
                if (leaf.hasProperty(net.minecraft.world.level.block.LeavesBlock.PERSISTENT)) leaf = leaf.setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true);
                if (level.getBlockState(to).isAir()) level.setBlock(to, leaf, FLAGS);
            }
            return changed;
        }
    }
}
