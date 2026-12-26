package com.harold.groundzero.client;

import com.harold.groundzero.ModContent;
import com.harold.groundzero.blast.Radiation;
import com.harold.groundzero.item.MeterItem;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;

/**
 * What the meters in your hand show. The server sends the dose rate where you stand and your total
 * dose once a second; each instrument then responds the way the real one did.
 */
public final class ClientRadiation {
    private ClientRadiation() {
    }

    private static double svh = Radiation.BACKGROUND, dose;
    private static long last = -1000;
    /** the Geiger needle, mR/h, with the meter's damping */
    private static double needle;
    private static final RandomSource RAND = RandomSource.create();

    public static void meter(double rate, double total) {
        svh = rate;
        dose = total;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) last = mc.level.getGameTime();
    }

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.isPaused()) return;
        MeterItem.Kind k = MeterItem.held(mc.player);
        if (k == null) {
            needle = 0;
            return;
        }
        // nothing heard from the server for a while: only the background
        double rate = mc.level.getGameTime() - last > 60 ? Radiation.BACKGROUND : svh;
        Component text = switch (k) {
            case GEIGER -> geiger(mc, rate);
            case SURVEY -> survey(rate);
            case DOSIMETER -> dosimeter();
        };
        mc.gui.setOverlayMessage(text, false);
    }

    private static Component geiger(Minecraft mc, double rate) {
        double cps = Radiation.geigerCps(rate);
        // the clicks: each count is a click, until they run together into a buzz
        int clicks = poisson(cps / 20);
        int play = Math.min(clicks, 6);
        for (int i = 0; i < play; i++) {
            mc.player.playSound(ModContent.GEIGER_CLICK.get(), 0.5F, 0.9F + RAND.nextFloat() * 0.2F);
        }
        double reading = Radiation.geigerReading(cps);
        needle += (reading - needle) * 0.15;
        String shown;
        ChatFormatting colour = ChatFormatting.GREEN;
        if (needle >= 50) {
            shown = "50+ mR/h  (off scale)";
            colour = ChatFormatting.RED;
        } else {
            double x = needle;
            String range = x < 0.5 ? "x0.1" : x < 5 ? "x1" : x < 50 ? "x10" : "x100";
            shown = String.format("%.2f mR/h  [%s]", x, range);
            if (x > 5) colour = ChatFormatting.YELLOW;
        }
        return Component.literal("CD V-700  " + shown + "   " + Math.round(cps * 60) + " CPM").withStyle(colour);
    }

    private static Component survey(double rate) {
        double rh = rate / Radiation.SV_PER_R;
        // an ion chamber does not jam, but cannot see below its lowest scale
        String range;
        double full;
        if (rh < 0.5) {
            range = "x0.1";
            full = 0.5;
        } else if (rh < 5) {
            range = "x1";
            full = 5;
        } else if (rh < 50) {
            range = "x10";
            full = 50;
        } else {
            range = "x100";
            full = 500;
        }
        double shown = Math.min(rh, full);
        if (shown < 0.02) shown = 0;
        ChatFormatting colour = rh >= 50 ? ChatFormatting.RED : rh >= 1 ? ChatFormatting.YELLOW : ChatFormatting.GREEN;
        String s = rh > 500 ? "500+ R/h  (off scale)" : String.format("%.2f R/h  [%s]", shown, range);
        return Component.literal("CD V-715  " + s).withStyle(colour);
    }

    private static Component dosimeter() {
        double r = dose / Radiation.SV_PER_R;
        ChatFormatting colour = r >= 100 ? ChatFormatting.RED : r >= 25 ? ChatFormatting.YELLOW : ChatFormatting.GREEN;
        String s = r > 200 ? "200+ R  (off scale)" : String.format("%.0f R", Math.floor(r / 5) * 5);
        return Component.literal("CD V-742  " + s).withStyle(colour);
    }

    private static int poisson(double mean) {
        if (mean > 30) return (int) Math.max(0, Math.round(mean + Math.sqrt(mean) * RAND.nextGaussian()));
        double l = Math.exp(-mean), p = 1;
        int k = 0;
        do {
            k++;
            p *= RAND.nextDouble();
        } while (p > l);
        return k - 1;
    }
}
