package com.sablednah.guppy.mixin.fabric;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.mojang.brigadier.ParseResults;
import com.sablednah.guppy.neoforge.GuppyEvents;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;

/** FABRIC LINES ONLY: NeoForge's {@code CommandEvent}. Every typed command passes through here. */
@Mixin(Commands.class)
abstract class CommandsMixin {

    // Returns the command's result on this line (void from 1.20.3), so the callback is the Returnable kind.
    @Inject(method = "performCommand", at = @At("HEAD"))
    private void guppy$command(ParseResults<CommandSourceStack> parsed, String command,
            CallbackInfoReturnable<Integer> cir) {
        GuppyEvents.onCommand(parsed);
    }
}
