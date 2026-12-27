package com.harold.groundzero.client;

import com.harold.groundzero.ModContent;

import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.IEventBus;

public final class ClientSetup {
    private ClientSetup() {
    }

    public static void init(IEventBus modBus) {
        net.minecraftforge.fml.ModLoadingContext.get().registerExtensionPoint(net.minecraftforge.client.ConfigScreenHandler.ConfigScreenFactory.class,
                () -> new net.minecraftforge.client.ConfigScreenHandler.ConfigScreenFactory((mc, parent) -> new com.harold.groundzero.client.config.GroundZeroConfigScreen(parent)));
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> {
            e.registerEntityRenderer(ModContent.BOMB.get(), BombRenderer::new);
            e.registerEntityRenderer(ModContent.FLASH_SHADOW.get(), ShadowRenderer::new);
        });
        modBus.addListener((RegisterGuiOverlaysEvent e) -> e.registerAboveAll("flash", (gui, g, partial, w, h) -> ClientBlasts.hud(g, partial)));
        MinecraftForge.EVENT_BUS.addListener((TickEvent.ClientTickEvent e) -> {
            if (e.phase == TickEvent.Phase.END) {
                ClientBlasts.tick();
                ClientRadiation.tick();
            }
        });
        MinecraftForge.EVENT_BUS.addListener(CloudRenderer::submit);
        MinecraftForge.EVENT_BUS.addListener((ViewportEvent.ComputeCameraAngles e) -> {
            float s = ClientBlasts.shake((float) e.getPartialTick());
            if (s <= 0.01F) return;
            double t = System.nanoTime() / 1e9;
            e.setPitch(e.getPitch() + (float) (Math.sin(t * 37) * s * 0.6));
            e.setYaw(e.getYaw() + (float) (Math.sin(t * 29 + 1) * s * 0.5));
            e.setRoll(e.getRoll() + (float) (Math.sin(t * 23 + 2) * s * 0.3));
        });
        MinecraftForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> ClientBlasts.clear());
        if (Boolean.getBoolean("groundzero.clienttest")) MinecraftForge.EVENT_BUS.register(ClientShots.class);
    }
}
