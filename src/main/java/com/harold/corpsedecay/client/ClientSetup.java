package com.harold.corpsedecay.client;

import com.harold.corpsedecay.CorpseDecay;
import com.harold.corpsedecay.ModRegistry;
import com.harold.corpsedecay.corpse.CorpseEntity;
import com.harold.corpsedecay.client.config.CorpseConfigScreen;

import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.registries.DependentDeferredRegister;
import net.neoforged.neoforge.common.NeoForge;

public final class ClientSetup {
    /** Bumped on every resource reload so corpses rebuild against the new renderers. */
    public static int epoch;

    private static final DependentDeferredRegister.EntityRenderers RENDERERS = DependentDeferredRegister.createEntityRenderers(CorpseDecay.MODID);
    private static final DependentDeferredRegister.ParticleProviders PARTICLES = DependentDeferredRegister.createParticleProviders(CorpseDecay.MODID);

    static {
        // 26.4 registers renderers and particle providers in client registries, under the same
        // names as the entity and particle types they draw
        RENDERERS.registerRenderer(ModRegistry.CORPSE, CorpseRenderer::new);
        RENDERERS.registerRenderer(ModRegistry.WHALE, WhaleRenderer::new);
        PARTICLES.registerSpriteRegistration(ModRegistry.FLY, FlyParticle.Provider::new);
    }

    private ClientSetup() {
    }

    public static void init(IEventBus modBus, ModContainer container) {
        RENDERERS.register(modBus);
        PARTICLES.register(modBus);
        modBus.addListener(ClientSetup::reload);
        modBus.addListener(ClientSetup::setup);
        container.registerExtensionPoint(IConfigScreenFactory.class, (IConfigScreenFactory) (mod, parent) -> new CorpseConfigScreen(parent));
        if (Boolean.getBoolean("corpsedecay.clienttest")) {
            NeoForge.EVENT_BUS.register(ClientSelfTest.class);
        }
    }

    private static void setup(FMLClientSetupEvent e) {
        // set here, not at construction: touching CorpseEntity needs the mod's registries filled
        CorpseEntity.clientTick = CorpseClient::tick;
        com.harold.corpsedecay.Nbt.clientRegistries = () -> {
            var level = net.minecraft.client.Minecraft.getInstance().level;
            return level == null ? null : level.registryAccess();
        };
    }

    private static void reload(AddClientReloadListenersEvent e) {
        e.addListener(Identifier.fromNamespaceAndPath(CorpseDecay.MODID, "corpse_models"), (ResourceManagerReloadListener) rm -> {
            ModelInfo.clearCache();
            DecayTextures.clear();
            epoch++;
        });
    }
}
