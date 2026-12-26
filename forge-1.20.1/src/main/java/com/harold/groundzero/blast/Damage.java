package com.harold.groundzero.blast;

import com.harold.groundzero.GroundZero;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.phys.Vec3;

/** The ways a nuclear burst kills. The damage types are data (data/groundzero/damage_type). */
public final class Damage {
    private Damage() {
    }

    /** inside the fireball: nothing is left, not even a body */
    public static final ResourceKey<DamageType> VAPORIZED = key("vaporized");
    /** the heat flash: burns, sets alight, chars */
    public static final ResourceKey<DamageType> FLASH = key("thermal_flash");
    /** the shock and the wind behind it, throwing things about */
    public static final ResourceKey<DamageType> BLAST_WAVE = key("blast_wave");
    /** overpressure close in */
    public static final ResourceKey<DamageType> OVERPRESSURE = key("overpressure");

    /** acute radiation syndrome; the body is left (Corpse Decay keeps it) */
    public static final ResourceKey<DamageType> RADIATION = key("radiation");

    private static ResourceKey<DamageType> key(String name) {
        return ResourceKey.create(Registries.DAMAGE_TYPE, GroundZero.id(name));
    }

    public static DamageSource source(ServerLevel level, ResourceKey<DamageType> key, Vec3 burst) {
        return new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(key), burst);
    }
}
