package com.barefootbird.birdaddon.mixin;

import com.barefootbird.birdaddon.core.events.BlockUpdateEvent;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import com.barefootbird.birdaddon.core.events.EventBus;

@Mixin(LevelChunk.class)
final class LevelChunkMixin {

    @WrapOperation(method = "setBlockState", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/LevelChunkSection;setBlockState(IIILnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState birdaddon$onBlockChange(LevelChunkSection section, int x, int y, int z, BlockState state, Operation<BlockState> original, @Local(argsOnly = true, name = "pos") BlockPos pos) {
        BlockState old = original.call(section, x, y, z, state);
        if (old != state && EventBus.hasListeners(BlockUpdateEvent.class)) new BlockUpdateEvent(pos, old, state).postAndCatch();
        return old;
    }
}
