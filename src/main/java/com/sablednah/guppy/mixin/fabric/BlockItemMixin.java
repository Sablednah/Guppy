package com.sablednah.guppy.mixin.fabric;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.sablednah.guppy.neoforge.GuppyEvents;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * FABRIC LINES ONLY: NeoForge's {@code EntityPlaceEvent}, for which Fabric API has no callback. This call
 * is made once a player's block is really down, and says where, so a Torcherino can be put to whoever
 * placed it.
 */
@Mixin(BlockItem.class)
abstract class BlockItemMixin {

    @WrapOperation(method = "place", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/Block;setPlacedBy(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;)V"))
    private void guppy$placed(Block block, Level level, BlockPos pos, BlockState state, LivingEntity placer,
            ItemStack stack, Operation<Void> original) {
        if (placer instanceof ServerPlayer player) GuppyEvents.onPlace(player, level, pos, state);
        original.call(block, level, pos, state, placer, stack);
    }
}
