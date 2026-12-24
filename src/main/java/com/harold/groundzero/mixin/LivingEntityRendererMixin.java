package com.harold.groundzero.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.harold.groundzero.client.ShadowRenderer;

import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;

/** Flash shadows: the model drawn translucent and nearly black, without armour or held items. */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
    @Inject(method = "getRenderType", at = @At("HEAD"), cancellable = true)
    private void groundzero$shadowType(LivingEntityRenderState state, boolean bodyVisible, boolean translucent, boolean glowing,
                                       CallbackInfoReturnable<RenderType> cir) {
        if (state.getRenderData(ShadowRenderer.KEY) != null) {
            cir.setReturnValue(RenderTypes.entityTranslucent(((LivingEntityRenderer<?, ?, ?>) (Object) this).getTextureLocation(cast(state))));
        }
    }

    @Inject(method = "getModelTint", at = @At("HEAD"), cancellable = true)
    private void groundzero$shadowTint(LivingEntityRenderState state, CallbackInfoReturnable<Integer> cir) {
        if (state.getRenderData(ShadowRenderer.KEY) != null) cir.setReturnValue(0xC8141210);
    }

    @Inject(method = "shouldRenderLayers", at = @At("HEAD"), cancellable = true)
    private void groundzero$noLayers(LivingEntityRenderState state, CallbackInfoReturnable<Boolean> cir) {
        if (state.getRenderData(ShadowRenderer.KEY) != null) cir.setReturnValue(false);
    }

    @SuppressWarnings("unchecked")
    private static <S extends LivingEntityRenderState> S cast(LivingEntityRenderState s) {
        return (S) s;
    }
}
