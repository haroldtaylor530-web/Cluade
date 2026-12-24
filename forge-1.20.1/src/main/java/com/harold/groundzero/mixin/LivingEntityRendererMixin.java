package com.harold.groundzero.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.harold.groundzero.client.ShadowRenderer;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;

/** Flash shadows are drawn translucent (the tint is applied by ShadowRenderer). */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin<T extends LivingEntity> {
    @Inject(method = "getRenderType", at = @At("HEAD"), cancellable = true)
    private void groundzero$shadowType(T entity, boolean bodyVisible, boolean translucent, boolean glowing, CallbackInfoReturnable<RenderType> cir) {
        if (ShadowRenderer.drawing) {
            cir.setReturnValue(RenderType.entityTranslucent(((LivingEntityRenderer<T, ?>) (Object) this).getTextureLocation(entity)));
        }
    }

    @Inject(method = "shouldShowName", at = @At("HEAD"), cancellable = true)
    private void groundzero$noName(T entity, CallbackInfoReturnable<Boolean> cir) {
        if (ShadowRenderer.drawing) cir.setReturnValue(false);
    }
}
