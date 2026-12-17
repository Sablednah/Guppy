package com.sablednah.guppy.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.sablednah.guppy.watch.GuppyTicker;

import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;

/**
 * The side door: a Torcherino asks the <em>block</em> for its ticker ({@code EntityBlock.getTicker}), not
 * the block state, so it never meets {@link BlockStateBaseMixin}. That method is every block's own, but
 * nearly all of them answer it through this helper, vanilla's and mods' alike.
 */
@Mixin(BaseEntityBlock.class)
abstract class BaseEntityBlockMixin {

    @Inject(method = "createTickerHelper", at = @At("RETURN"), cancellable = true)
    private static <E extends BlockEntity, A extends BlockEntity> void guppy$watchTicker(BlockEntityType<A> type,
            BlockEntityType<E> expected, BlockEntityTicker<? super E> given,
            CallbackInfoReturnable<BlockEntityTicker<A>> cir) {
        BlockEntityTicker<A> ticker = cir.getReturnValue();
        if (ticker != null) cir.setReturnValue(GuppyTicker.wrap(ticker));
    }
}
