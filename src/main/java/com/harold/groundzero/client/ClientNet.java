package com.harold.groundzero.client;

import com.harold.groundzero.net.Net;

import net.minecraft.client.Minecraft;

/** Client ends of the mod's packets. */
public final class ClientNet {
    private ClientNet() {
    }

    public static void blast(Net.BlastMsg m) {
        ClientBlasts.add(m);
    }

    public static void panel(Net.PanelMsg m) {
        Minecraft.getInstance().gui.setScreen(new ArmingScreen(m));
    }
}
