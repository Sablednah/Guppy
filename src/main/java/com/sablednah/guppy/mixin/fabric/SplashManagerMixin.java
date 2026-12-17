package com.sablednah.guppy.mixin.fabric;

import java.util.ArrayList;
import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.sablednah.guppy.watch.Sessions;

import net.minecraft.client.resources.SplashManager;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;

/**
 * FABRIC LINES ONLY: the title-screen splash. NeoForge merges every mod's {@code texts/splashes.txt};
 * Fabric reads vanilla's alone, so the line is added to the list vanilla loads. The list is copied
 * rather than added to, because a failed read returns an immutable empty one.
 */
@Mixin(SplashManager.class)
abstract class SplashManagerMixin {

    @Inject(method = "prepare(Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)Ljava/util/List;",
            at = @At("RETURN"), cancellable = true)
    private void guppy$addSplash(ResourceManager manager, ProfilerFiller profiler, CallbackInfoReturnable<List<Component>> cir) {
        List<Component> splashes = new ArrayList<>(cir.getReturnValue());
        // Vanilla's own lines carry the splash yellow; borrow whatever style the first one has.
        Style style = splashes.isEmpty() ? Style.EMPTY : splashes.get(0).getStyle();
        splashes.add(Component.literal("Patience of a Guppy").setStyle(style));
        cir.setReturnValue(splashes);
        if (Boolean.getBoolean("guppy.selftest")) {
            Sessions.LOG.info("Self-test (client): splash added, {} in the list", splashes.size());
        }
    }
}
