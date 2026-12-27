package com.harold.groundzero.client;

import com.harold.groundzero.GroundZero;
import com.harold.groundzero.ModContent;

import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterHudLayersEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.registries.DependentDeferredRegister;
import net.neoforged.neoforge.common.NeoForge;

public final class ClientSetup {
    private ClientSetup() {
    }

    private static final DependentDeferredRegister.EntityRenderers RENDERERS = DependentDeferredRegister.createEntityRenderers(GroundZero.MODID);

    static {
        RENDERERS.registerRenderer(ModContent.BOMB, BombRenderer::new);
        RENDERERS.registerRenderer(ModContent.FLASH_SHADOW, ShadowRenderer::new);
    }

    public static void init(IEventBus modBus, ModContainer container) {
        container.registerExtensionPoint(net.neoforged.neoforge.client.gui.IConfigScreenFactory.class,
                (net.neoforged.neoforge.client.gui.IConfigScreenFactory) (mod, parent) -> new com.harold.groundzero.client.config.GroundZeroConfigScreen(parent));
        RENDERERS.register(modBus);
        modBus.addListener((RegisterHudLayersEvent e) -> e.registerAboveAll(GroundZero.id("flash"), ClientBlasts::hud));
        modBus.addListener((AddClientReloadListenersEvent e) -> e.addListener(GroundZero.id("weapon_models"),
                (ResourceManagerReloadListener) rm -> WeaponModels.clear()));
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> {
            ClientBlasts.tick();
            ClientRadiation.tick();
        });
        NeoForge.EVENT_BUS.addListener(CloudRenderer::submit);
        NeoForge.EVENT_BUS.addListener((ViewportEvent.ComputeCameraAngles e) -> {
            float s = ClientBlasts.shake((float) e.getPartialTick());
            if (s <= 0.01F) return;
            double t = System.nanoTime() / 1e9;
            e.setPitch(e.getPitch() + (float) (Math.sin(t * 37) * s * 0.6));
            e.setYaw(e.getYaw() + (float) (Math.sin(t * 29 + 1) * s * 0.5));
            e.setRoll(e.getRoll() + (float) (Math.sin(t * 23 + 2) * s * 0.3));
        });
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> ClientBlasts.clear());
        if (Boolean.getBoolean("groundzero.clienttest")) NeoForge.EVENT_BUS.register(ClientShots.class);
    }
}
