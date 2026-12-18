package com.barefootbird.birdaddon.mixin;

import com.barefootbird.birdaddon.features.impl.m4.RenderOptimizer;
import net.minecraft.client.particle.*;
import net.minecraft.core.particles.ParticleOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import com.barefootbird.birdaddon.core.M4Gate;

@Mixin(ParticleEngine.class)
final class ParticleEngineMixin {

    @Inject(method = "createParticle", at = @At("HEAD"), cancellable = true)
    private void birdaddon$onAdd(ParticleOptions particleOptions, double d, double e, double f, double g, double h, double i, CallbackInfoReturnable<Particle> cir) {
        if (M4Gate.open && RenderOptimizer.shouldHideParticle(particleOptions)) cir.setReturnValue(null);
    }
}
