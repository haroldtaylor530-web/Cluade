package com.harold.groundzero;

import com.harold.groundzero.blast.BlastManager;
import com.harold.groundzero.net.Net;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;

@Mod(GroundZero.MODID)
public final class GroundZero {
    public static final String MODID = "groundzero";

    public static ResourceLocation id(String path) {
        return new ResourceLocation(MODID, path);
    }

    public GroundZero() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, Config.SPEC, "groundzero-common.toml");
        ModContent.register(modBus);
        Net.register();
        MinecraftForge.EVENT_BUS.addListener((TickEvent.LevelTickEvent e) -> {
            if (e.phase == TickEvent.Phase.END && e.level instanceof ServerLevel sl) {
                BlastManager.tick(sl);
                com.harold.groundzero.power.PlantManager.tick(sl);
                com.harold.groundzero.rad.RadiationManager.tick(sl);
            }
        });
        MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.event.entity.EntityJoinLevelEvent e) -> {
            if (!e.getLevel().isClientSide && e.getEntity() instanceof net.minecraft.world.entity.LivingEntity le) com.harold.groundzero.rad.RadiationManager.joined(le);
        });
        MinecraftForge.EVENT_BUS.addListener((ChunkEvent.Load e) -> {
            // only finished chunks: ones still being generated for their neighbours cannot be edited yet
            if (e.getLevel() instanceof ServerLevel sl && e.getChunk() instanceof net.minecraft.world.level.chunk.LevelChunk) BlastManager.chunkLoaded(sl, e.getChunk().getPos());
        });
        MinecraftForge.EVENT_BUS.addListener((ChunkEvent.Unload e) -> {
            if (e.getLevel() instanceof ServerLevel sl) BlastManager.chunkUnloaded(sl, e.getChunk().getPos());
        });
        MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> Net.catchUp(e.getEntity()));
        MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> Net.catchUp(e.getEntity()));
        if (Boolean.getBoolean("groundzero.trinity")) {
            // CI: build the Trinity site map, save it, then stop
            MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.event.server.ServerStartedEvent e) -> {
                TrinityBuilder.build(e.getServer());
                e.getServer().saveEverything(false, true, true);
                e.getServer().halt(false);
            });
        }
        if (Boolean.getBoolean("groundzero.genworld")) {
            // CI: make a world for the screenshot run, then stop
            MinecraftForge.EVENT_BUS.addListener((ServerStartedEvent e) -> {
                org.slf4j.LoggerFactory.getLogger("groundzero").info("GENWORLD DONE");
                e.getServer().halt(false);
            });
        }
        if (FMLEnvironment.dist == Dist.CLIENT) com.harold.groundzero.client.ClientSetup.init(modBus);
    }
}
