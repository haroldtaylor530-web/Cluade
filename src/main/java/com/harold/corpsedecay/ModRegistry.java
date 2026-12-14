package com.harold.corpsedecay;

import com.harold.corpsedecay.corpse.CorpseEntity;

import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.levelgen.feature.Feature;
import com.mojang.serialization.MapCodec;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import com.harold.corpsedecay.world.FossilBedFeature;
import com.harold.corpsedecay.world.RemainsFeature;

public final class ModRegistry {
    private static final DeferredRegister.Entities ENTITIES = DeferredRegister.createEntities(CorpseDecay.MODID);
    private static final DeferredRegister<MapCodec<? extends Feature>> FEATURES = DeferredRegister.create(Registries.FEATURE_TYPE, CorpseDecay.MODID);

    /** Registers a world feature type: its codec hands back this one instance. */
    private static <F extends com.harold.corpsedecay.world.ModFeature> F feature(String name, F f) {
        FEATURES.register(name, f::codec);
        return f;
    }
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(CorpseDecay.MODID);
    public static final DeferredItem<com.harold.corpsedecay.item.BodyBagItem> BODY_BAG = ITEMS.registerItem("body_bag",
            com.harold.corpsedecay.item.BodyBagItem::new, p -> p.stacksTo(1));
    private static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(Registries.PARTICLE_TYPE, CorpseDecay.MODID);

    private static final DeferredRegister<net.minecraft.network.syncher.EntityDataSerializer<?>> SERIALIZERS =
            DeferredRegister.create(net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.ENTITY_DATA_SERIALIZERS, CorpseDecay.MODID);
    /** Synced NBT for bodies (vanilla dropped its own compound-tag serializer). */
    public static final DeferredHolder<net.minecraft.network.syncher.EntityDataSerializer<?>, net.minecraft.network.syncher.EntityDataSerializer<net.minecraft.nbt.CompoundTag>> COMPOUND_TAG =
            SERIALIZERS.register("compound_tag", () -> net.minecraft.network.syncher.EntityDataSerializer.forValueType(net.minecraft.network.codec.ByteBufCodecs.COMPOUND_TAG));

    public static final DeferredHolder<EntityType<?>, EntityType<CorpseEntity>> CORPSE = ENTITIES.registerEntityType("corpse",
            CorpseEntity::new, MobCategory.MISC, b -> b
                    .sized(0.6F, 0.6F)
                    .clientTrackingRange(8)
                    .updateInterval(1));

    public static final DeferredHolder<EntityType<?>, EntityType<com.harold.corpsedecay.corpse.WhaleRemainsEntity>> WHALE =
            ENTITIES.registerEntityType("whale_remains", com.harold.corpsedecay.corpse.WhaleRemainsEntity::new, MobCategory.MISC, b -> b
                    .sized(1F, 1F)
                    .clientTrackingRange(10)
                    .updateInterval(40));

    static {
        for (RemainsFeature.Where w : RemainsFeature.Where.values()) {
            feature(w.name().toLowerCase(java.util.Locale.ROOT) + "_remains", new RemainsFeature(w));
        }
    }
    public static final FossilBedFeature FOSSIL_BED = feature("fossil_bed", new FossilBedFeature());
    public static final com.harold.corpsedecay.world.FootprintTrailFeature FOOTPRINT_TRAIL = feature("footprint_trail", new com.harold.corpsedecay.world.FootprintTrailFeature(false));
    public static final com.harold.corpsedecay.world.FootprintTrailFeature CAVE_FOOTPRINT_TRAIL = feature("cave_footprint_trail", new com.harold.corpsedecay.world.FootprintTrailFeature(true));
    public static final com.harold.corpsedecay.world.PetrifiedTreeFeature PETRIFIED_TREE = feature("petrified_tree", new com.harold.corpsedecay.world.PetrifiedTreeFeature());
    public static final com.harold.corpsedecay.world.FossilNestFeature FOSSIL_NEST = feature("fossil_nest", new com.harold.corpsedecay.world.FossilNestFeature());
    public static final com.harold.corpsedecay.world.CambrianBedFeature CAMBRIAN_BED = feature("cambrian_bed", new com.harold.corpsedecay.world.CambrianBedFeature());
    static {
        for (com.harold.corpsedecay.world.NeolithicFeature.Kind k : com.harold.corpsedecay.world.NeolithicFeature.Kind.values()) {
            feature(k.name().toLowerCase(java.util.Locale.ROOT), new com.harold.corpsedecay.world.NeolithicFeature(k));
        }
    }
    static {
        for (com.harold.corpsedecay.world.FormationFeature.Formation f : com.harold.corpsedecay.world.FormationFeature.Formation.values()) {
            feature(f.id(), new com.harold.corpsedecay.world.FormationFeature(f));
        }
    }
    public static final com.harold.corpsedecay.world.TarPitFeature TAR_PIT = feature("tar_pit", new com.harold.corpsedecay.world.TarPitFeature());
    public static final com.harold.corpsedecay.world.DigSiteFeature DIG_SITE = feature("dig_site", new com.harold.corpsedecay.world.DigSiteFeature());

    public static final com.harold.corpsedecay.world.MummyFeature BOG_BODY = feature("bog_body", new com.harold.corpsedecay.world.MummyFeature(com.harold.corpsedecay.world.MummyFeature.Where.BOG));
    public static final com.harold.corpsedecay.world.MummyFeature ICE_MUMMY = feature("ice_mummy", new com.harold.corpsedecay.world.MummyFeature(com.harold.corpsedecay.world.MummyFeature.Where.ICE));
    public static final com.harold.corpsedecay.world.WhaleFeature WHALE_FALL = feature("whale_fall", new com.harold.corpsedecay.world.WhaleFeature(com.harold.corpsedecay.world.WhaleFeature.Where.SEA));
    public static final com.harold.corpsedecay.world.WhaleFeature DESERT_WHALES = feature("desert_whales", new com.harold.corpsedecay.world.WhaleFeature(com.harold.corpsedecay.world.WhaleFeature.Where.DESERT));

    public static final com.harold.corpsedecay.world.PirateFeature PIRATE_CREW = feature("pirate_crew", new com.harold.corpsedecay.world.PirateFeature());

    public static final com.harold.corpsedecay.world.GhostShipFeature GHOST_SHIP = feature("ghost_ship", new com.harold.corpsedecay.world.GhostShipFeature());

    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FLY = PARTICLES.register("fly", () -> new SimpleParticleType(false));

    private ModRegistry() {
    }

    static void register(IEventBus bus) {
        SERIALIZERS.register(bus);
        ENTITIES.register(bus);
        ITEMS.register(bus);
        bus.addListener((net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent e) -> {
            if (e.getTabKey() == net.minecraft.world.item.CreativeModeTabs.TOOLS_AND_UTILITIES) e.accept(BODY_BAG);
        });
        PARTICLES.register(bus);
        FEATURES.register(bus);
        com.harold.corpsedecay.block.FossilBlocks.register(bus);
    }
}
