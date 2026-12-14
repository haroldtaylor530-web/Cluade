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
