package com.barefootbird.birdaddon.mixin;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LivingEntity.class)
public interface LivingEntityAccessor {
    @Accessor("DATA_HEALTH_ID")
    static EntityDataAccessor<Float> birdaddon$getHealthId() {
        throw new AssertionError();
    }

    /** Bit 1 is set while the entity is using an item, such as drawing a bow. */
    @Accessor("DATA_LIVING_ENTITY_FLAGS")
    static EntityDataAccessor<Byte> birdaddon$getLivingFlagsId() {
        throw new AssertionError();
    }
}
