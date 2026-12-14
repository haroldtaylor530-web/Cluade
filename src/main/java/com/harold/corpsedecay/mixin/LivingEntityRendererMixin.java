package com.harold.corpsedecay.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.harold.corpsedecay.client.RenderContext;

import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;

@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
    /** A corpse's body is drawn with the texture for its stage of decay. */
    @Inject(method = "getRenderType", at = @At("HEAD"), cancellable = true)
    private void corpsedecay$decayTexture(LivingEntityRenderState state, boolean bodyVisible, boolean translucent, boolean glowing,
                                          CallbackInfoReturnable<RenderType> cir) {
        RenderContext ctx = state.getRenderData(RenderContext.KEY);
        if (ctx != null && ctx.renderType() != null) cir.setReturnValue(ctx.renderType());
    }
}
