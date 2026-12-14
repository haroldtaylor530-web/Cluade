package com.harold.corpsedecay.client;

import com.harold.corpsedecay.ModRegistry;
import com.harold.corpsedecay.corpse.CorpseEntity;

import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import com.harold.corpsedecay.client.config.CorpseConfigScreen;

import net.minecraftforge.client.ConfigScreenHandler;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModLoadingContext;

public final class ClientSetup {
    /** Bumped on every resource reload so corpses rebuild against the new renderers. */
    public static int epoch;

    private ClientSetup() {
    }

    public static void init(IEventBus modBus) {
        modBus.addListener(ClientSetup::renderers);
        modBus.addListener(ClientSetup::particles);
        modBus.addListener(ClientSetup::reload);
        CorpseEntity.clientTick = CorpseClient::tick;
        ModLoadingContext.get().registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
                () -> new ConfigScreenHandler.ConfigScreenFactory((mc, parent) -> new CorpseConfigScreen(parent)));
        if (Boolean.getBoolean("corpsedecay.clienttest")) {
            NeoForge.EVENT_BUS.register(ClientSelfTest.class);
        }
    }

    private static void renderers(EntityRenderersEvent.RegisterRenderers e) {
        e.registerEntityRenderer(ModRegistry.CORPSE.get(), CorpseRenderer::new);
        e.registerEntityRenderer(ModRegistry.WHALE.get(), WhaleRenderer::new);
    }

    private static void particles(RegisterParticleProvidersEvent e) {
        e.registerSpriteSet(ModRegistry.FLY.get(), FlyParticle.Provider::new);
    }

    private static void reload(RegisterClientReloadListenersEvent e) {
        e.registerReloadListener((ResourceManagerReloadListener) rm -> {
            ModelInfo.clearCache();
            DecayTextures.clear();
            epoch++;
        });
    }
}
