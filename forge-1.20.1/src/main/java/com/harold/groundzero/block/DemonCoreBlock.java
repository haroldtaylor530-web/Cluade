package com.harold.groundzero.block;

import com.harold.groundzero.ModContent;
import com.harold.groundzero.blast.Radiation;
import com.harold.groundzero.rad.RadiationManager;
import com.harold.groundzero.rad.Shield;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The demon core on Slotin's bench: plutonium in a beryllium reflector, the top half propped open
 * by a screwdriver. Let it slip and the core goes prompt critical: a blue flash and a burst of
 * neutrons and gamma rays (21 Sv to Slotin over it). Left closed it stays critical and keeps
 * irradiating the room; lift the top half off to stop it, as Slotin did.
 */
public class DemonCoreBlock extends Block {
    private static final VoxelShape SHAPE = Block.box(5.9, 0, 1, 10.1, 4.3, 11.6);
    /** how far the radiation is worth following, blocks */
    private static final double REACH = 24;
    private final boolean active;

    public DemonCoreBlock(Properties p, boolean active) {
        super(p);
        this.active = active;
    }

    @SuppressWarnings("deprecation")
    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPE;
    }

    private static Vec3 core(BlockPos pos) {
        return new Vec3(pos.getX() + 0.5, pos.getY() + 0.12, pos.getZ() + 0.59);
    }

    @Override
    @SuppressWarnings("deprecation")
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(level instanceof ServerLevel sl)) return InteractionResult.SUCCESS;
        if (active) {
            // knock the top hemisphere off: the chain reaction stops
            sl.setBlock(pos, ModContent.DEMON_CORE.get().defaultBlockState(), 3);
            sl.playSound(null, pos, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.25F, 1.6F);
            return InteractionResult.SUCCESS;
        }
        // the screwdriver slips
        sl.setBlock(pos, ModContent.ACTIVE_DEMON_CORE.get().defaultBlockState(), 3);
        sl.playSound(null, pos, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.3F, 2F);
        Vec3 c = core(pos);
        // the blue flash of the ionised air
        sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, c.x, c.y + 0.2, c.z, 40, 0.3, 0.3, 0.3, 0.02);
        sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y + 0.2, c.z, 60, 0.6, 0.5, 0.6, 0.3);
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(REACH))) {
            Vec3 body = e.position().add(0, e.getBbHeight() * 0.6, 0);
            double r = body.distanceTo(c);
            if (r > REACH) continue;
            RadiationManager.addDose(sl, e, Radiation.excursion(r) * Shield.line(sl, body, c, true, REACH + 2, pos));
        }
        sl.scheduleTick(pos, ModContent.ACTIVE_DEMON_CORE.get(), 20);
        return InteractionResult.SUCCESS;
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        super.onPlace(state, level, pos, old, moved);
        if (active && !level.isClientSide) level.scheduleTick(pos, this, 20);
    }

    /** Still critical: the room keeps getting a heavy dose. */
    @Override
    @SuppressWarnings("deprecation")
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!active) return;
        Vec3 c = core(pos);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(REACH))) {
            Vec3 body = e.position().add(0, e.getBbHeight() * 0.6, 0);
            double r = body.distanceTo(c);
            if (r > REACH) continue;
            RadiationManager.addRate(e, Radiation.sustained(r) * Shield.line(level, body, c, true, REACH + 2, pos));
        }
        level.scheduleTick(pos, this, 20);
    }
}
