package com.harold.groundzero;

import com.harold.groundzero.blast.BlastManager;
import com.harold.groundzero.net.Net;

import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

@Mod(GroundZero.MODID)
public final class GroundZero {
    public static final String MODID = "groundzero";

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MODID, path);
    }

    public GroundZero(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.LOCAL, Config.SPEC, "groundzero-common.toml");
        ModContent.register(modBus);
        modBus.addListener(Net::register);
        NeoForge.EVENT_BUS.addListener((LevelTickEvent.Post e) -> {
            if (e.getLevel() instanceof ServerLevel sl) {
                BlastManager.tick(sl);
                com.harold.groundzero.power.PlantManager.tick(sl);
                com.harold.groundzero.rad.RadiationManager.tick(sl);
            }
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.EntityJoinLevelEvent e) -> {
            if (!e.getLevel().isClientSide() && e.getEntity() instanceof net.minecraft.world.entity.LivingEntity le) com.harold.groundzero.rad.RadiationManager.joined(le);
        });
        NeoForge.EVENT_BUS.addListener((ChunkEvent.Load e) -> {
            // only finished chunks: ones still being generated for their neighbours cannot be edited yet
            if (e.getLevel() instanceof ServerLevel sl && e.getChunk() instanceof net.minecraft.world.level.chunk.LevelChunk) BlastManager.chunkLoaded(sl, e.getChunk().getPos());
        });
        NeoForge.EVENT_BUS.addListener((ChunkEvent.Unload e) -> {
            if (e.getLevel() instanceof ServerLevel sl) BlastManager.chunkUnloaded(sl, e.getChunk().getPos());
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> Net.catchUp(e.getEntity()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> Net.catchUp(e.getEntity()));
        if (Boolean.getBoolean("groundzero.trinity")) {
            // CI: build the Trinity site map, save it, then stop
            NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStartedEvent e) -> {
                TrinityBuilder.build(e.getServer());
                e.getServer().saveEverything(false, true, true);
                e.getServer().halt(false);
            });
        }
        if (Boolean.getBoolean("groundzero.genworld")) {
            // CI: make a world for the screenshot run, then stop
            NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStartedEvent e) -> {
                org.slf4j.LoggerFactory.getLogger("groundzero").info("GENWORLD DONE");
                e.getServer().halt(false);
            });
        }
        if (FMLEnvironment.getDist() == Dist.CLIENT) com.harold.groundzero.client.ClientSetup.init(modBus, container);
    }
}
