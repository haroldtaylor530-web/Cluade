package com.harold.corpsedecay;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;

@Mod(CorpseDecay.MODID)
public class CorpseDecay {
    public static final String MODID = "corpsedecay";

    public CorpseDecay(IEventBus modBus, ModContainer container) {
        ModRegistry.register(modBus);
        container.registerConfig(ModConfig.Type.LOCAL, Config.SPEC, MODID + "-common.toml");
        NeoForge.EVENT_BUS.register(DeathHandler.class);
        NeoForge.EVENT_BUS.register(com.harold.corpsedecay.world.LateCrews.class);
        if (Boolean.getBoolean("corpsedecay.selftest")) {
            NeoForge.EVENT_BUS.register(com.harold.corpsedecay.test.SelfTest.class);
        }
        if (Boolean.getBoolean("corpsedecay.gentest")) {
            NeoForge.EVENT_BUS.register(com.harold.corpsedecay.test.GenTest.class);
        }
        if (FMLEnvironment.getDist() == Dist.CLIENT) {
            com.harold.corpsedecay.client.ClientSetup.init(modBus, container);
        }
    }
}
