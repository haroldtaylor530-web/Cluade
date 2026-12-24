package com.harold.groundzero.client;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

/** Textures painted in memory (weapon paint, smoke puffs). */
public final class ImageTexture {
    private ImageTexture() {
    }

    public static void register(ResourceLocation id, NativeImage image) {
        Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(image));
    }

    /** Filtered smoothly, for soft things like smoke. */
    public static void registerSmooth(ResourceLocation id, NativeImage image) {
        DynamicTexture t = new DynamicTexture(image);
        t.setFilter(true, false);
        Minecraft.getInstance().getTextureManager().register(id, t);
    }

    /** Writes an ARGB colour (as 26.4 does) into a 1.20.1 image, which stores ABGR. */
    public static void argb(NativeImage img, int x, int y, int argb) {
        int a = argb >>> 24, r = (argb >> 16) & 255, g = (argb >> 8) & 255, b = argb & 255;
        img.setPixelRGBA(x, y, (a << 24) | (b << 16) | (g << 8) | r);
    }
}
