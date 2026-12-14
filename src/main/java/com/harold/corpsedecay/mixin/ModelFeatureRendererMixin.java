package com.harold.corpsedecay.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.harold.corpsedecay.client.RenderContext;

import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;

/**
 * Vanilla queues models and draws them later, posing each just before it's drawn. A corpse's
 * context rides on its stand-in mob's render state, so it's switched on for exactly the models
 * drawn for that body (its own and every layer on it: armour, clothes, fur).
 */
@Mixin(ModelFeatureRenderer.class)
public abstract class ModelFeatureRendererMixin {
    @Inject(method = "prepareModel", at = @At("HEAD"))
    private void corpsedecay$begin(ModelFeatureRenderer.Submit<?> submit, CallbackInfo ci) {
        if (submit.state() instanceof EntityRenderState s) {
            RenderContext ctx = s.getRenderData(RenderContext.KEY);
            if (ctx != null) ctx.begin();
        }
    }

    @Inject(method = "prepareModel", at = @At("RETURN"))
    private void corpsedecay$end(ModelFeatureRenderer.Submit<?> submit, CallbackInfo ci) {
        if (RenderContext.current != null) RenderContext.current.end();
    }
}
