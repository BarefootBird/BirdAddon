package com.barefootbird.birdaddon.mixin;

import com.barefootbird.birdaddon.features.Highlight;
import com.barefootbird.birdaddon.features.HideCrowd;
import com.barefootbird.birdaddon.features.HideArmorStands;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import com.barefootbird.birdaddon.core.M4Gate;

@Mixin(EntityRenderer.class)
final class EntityRendererMixin {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private void birdaddon$onRender(Entity entity, Frustum culler, double camX, double camY, double camZ, float partialTicks, CallbackInfoReturnable<Boolean> cir) {
        if (!M4Gate.open) return;
        if (HideArmorStands.shouldHide(entity) || HideCrowd.shouldHide(entity)) cir.setReturnValue(false);
        if (Highlight.shouldHideEntity(entity)) cir.setReturnValue(false);
    }
}
