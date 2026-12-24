package com.harold.groundzero.client;

import java.nio.file.Path;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.AddressMode;
import com.mojang.renderpearl.api.textures.FilterMode;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.renderer.texture.TextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * A texture painted in memory (the decay stages, the bones). Since 26.4 textures are loaded
 * through providers; this one hands the texture manager a copy of the picture it holds.
 */
public final class ImageTexture implements TextureProvider<TextureContents, TextureResources> {
    private final NativeImage image;
    private final boolean smooth;

    private ImageTexture(NativeImage image, boolean smooth) {
        this.image = image;
        this.smooth = smooth;
    }

    /** As {@link #register(Identifier, NativeImage)}, filtered smoothly (for soft things like smoke). */
    public static void registerSmooth(Identifier id, NativeImage image) {
        Minecraft.getInstance().getTextureManager().registerProvider(id, new ImageTexture(image, true));
    }

    /** Registers {@code image} (which this takes ownership of) under {@code id}. */
    public static void register(Identifier id, NativeImage image) {
        Minecraft.getInstance().getTextureManager().registerProvider(id, new ImageTexture(image, false));
    }

    @Override
    public TextureContents prepareState(ResourceManager resourceManager, Identifier identifier) {
        NativeImage copy = new NativeImage(image.getWidth(), image.getHeight(), true);
        copy.copyFrom(image);
        return new TextureContents(copy, null);
    }

    @Override
    public TextureContents missingState() {
        return TextureContents.createMissing();
    }

    @Override
    public TextureResources createTexture(TextureContents state, Identifier identifier) {
        var sampler = RenderSystem.getSamplerCache().getSampler(AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE,
                smooth ? FilterMode.LINEAR : FilterMode.NEAREST, smooth ? FilterMode.LINEAR : FilterMode.NEAREST, false);
        return TextureResources.from2dImage(identifier::toString, state.image(), sampler);
    }

    @Override
    public void dumpContents(Identifier identifier, Path outputDirectory, TextureResources texture) {
        texture.dumpContents(identifier, outputDirectory);
    }

    @Override
    public void releaseTexture(TextureResources texture) {
        texture.close();
    }
}
