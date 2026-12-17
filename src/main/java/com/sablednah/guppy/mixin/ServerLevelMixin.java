package com.sablednah.guppy.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.sablednah.guppy.watch.TickWatch;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Vanilla's random-tick pass, and which entity is ticking (so a Time in a Bottle or a Temporal
 * Pouch is named by its own entity). See {@link TickWatch}. Plain {@code @Redirect}s and
 * {@code @Inject}s on this line.
 */
@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {

    /**
     * The whole of {@code tickChunk} is the pass, not the {@code randomTick} call inside it. Lithium's ports
     * replace that loop with their own, and a hook on the call then never fires. {@link TickWatch#randomTick}
     * notes that the pass was seen. Two injections because this line has no {@code @WrapMethod}; should
     * another mod cancel the method in between, the end of the server tick puts the count right.
     */
    @Inject(method = "tickChunk", at = @At("HEAD"))
    private void guppy$randomPassStart(LevelChunk chunk, int randomTickSpeed, CallbackInfo ci) {
        TickWatch.vanillaRandomDepth++;
    }

    @Inject(method = "tickChunk", at = @At("RETURN"))
    private void guppy$randomPassEnd(LevelChunk chunk, int randomTickSpeed, CallbackInfo ci) {
        TickWatch.vanillaRandomDepth--;
    }

    @Redirect(method = "tickNonPassenger",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;tick()V"))
    private void guppy$entityTick(Entity entity) {
        Entity previous = TickWatch.tickingEntity;
        TickWatch.tickingEntity = entity;
        try {
            entity.tick();
        } finally {
            TickWatch.tickingEntity = previous;
        }
    }

    @Redirect(method = "tickPassenger",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;rideTick()V"))
    private void guppy$passengerTick(Entity entity) {
        Entity previous = TickWatch.tickingEntity;
        TickWatch.tickingEntity = entity;
        try {
            entity.rideTick();
        } finally {
            TickWatch.tickingEntity = previous;
        }
    }
}
