package com.sablednah.guppy.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.sablednah.guppy.watch.TickWatch;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Vanilla's random-tick pass, and which entity is ticking (so a Time in a Bottle or a Temporal
 * Pouch is named by its own entity). See {@link TickWatch}.
 */
@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {

    /**
     * FABRIC LINES: the whole of {@code tickChunk} is the pass, not the {@code randomTick} call inside it as
     * on NeoForge. Lithium, which most Fabric servers run, replaces that loop with its own, and a hook on
     * the call then never fires. {@link TickWatch#randomTick} notes that the pass was seen.
     */
    @WrapMethod(method = "tickChunk")
    private void guppy$vanillaRandomPass(LevelChunk chunk, int randomTickSpeed, Operation<Void> original) {
        TickWatch.vanillaRandomDepth++;
        try {
            original.call(chunk, randomTickSpeed);
        } finally {
            TickWatch.vanillaRandomDepth--;
        }
    }

    @WrapOperation(method = "tickNonPassenger",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;tick()V"))
    private void guppy$entityTick(Entity entity, Operation<Void> original) {
        Entity previous = TickWatch.tickingEntity;
        TickWatch.tickingEntity = entity;
        try {
            original.call(entity);
        } finally {
            TickWatch.tickingEntity = previous;
        }
    }

    @WrapOperation(method = "tickPassenger",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;rideTick()V"))
    private void guppy$passengerTick(Entity entity, Operation<Void> original) {
        Entity previous = TickWatch.tickingEntity;
        TickWatch.tickingEntity = entity;
        try {
            original.call(entity);
        } finally {
            TickWatch.tickingEntity = previous;
        }
    }
}
