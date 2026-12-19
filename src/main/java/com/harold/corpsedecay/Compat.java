package com.harold.corpsedecay;

import java.util.Optional;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;

/** Small bridges for things 26.4 dropped or moved. */
public final class Compat {
    private Compat() {
    }

    /** 26.x took grass, podzol, mycelium, mud and moss out of the dirt tag: count them as soil again. */
    public static boolean isDirt(net.minecraft.world.level.block.state.BlockState s) {
        return s.is(net.minecraft.tags.BlockTags.DIRT) || s.is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK)
                || s.is(net.minecraft.world.level.block.Blocks.PODZOL) || s.is(net.minecraft.world.level.block.Blocks.MYCELIUM)
                || s.is(net.minecraft.world.level.block.Blocks.MUD) || s.is(net.minecraft.world.level.block.Blocks.MOSS_BLOCK)
                || s.is(net.minecraft.world.level.block.Blocks.MUDDY_MANGROVE_ROOTS);
    }

    /**
     * Whether open sky shows above {@code pos}. Sky light isn't worked out yet while features
     * generate, so this looks up the column for a roof rather than asking the light engine.
     */
    public static boolean openSky(net.minecraft.world.level.LevelReader level, net.minecraft.core.BlockPos pos) {
        int top = Math.min(level.getMaxY(), pos.getY() + 96);
        net.minecraft.core.BlockPos.MutableBlockPos p = pos.mutable();
        for (int y = pos.getY(); y <= top; y++) {
            p.setY(y);
            var st = level.getBlockState(p);
            if (st.getLightDampening() > 0 && !st.liquid()) return false;
        }
        return true;
    }

    /**
     * A vanilla sound by name. Block sounds live in data-driven sound sets since 26.4, so the
     * constants are gone; the sound events themselves still exist.
     */
    public static SoundEvent sound(String id) {
        return SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace(id));
    }

    /** What {@code EntityType.byString} used to do. */
    public static Optional<EntityType<?>> entityType(String id) {
        Identifier key = Identifier.tryParse(id);
        return key == null ? Optional.empty() : BuiltInRegistries.ENTITY_TYPE.getOptional(key);
    }
}
