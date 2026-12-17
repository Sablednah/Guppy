package com.sablednah.guppy.neoforge;

import com.sablednah.guppy.watch.Compat;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * The self-test's own Watch of Flowing Time, registered only when the self-test was asked for: an item
 * that, from a player's inventory, gives {@link #furnace} two extra ticks a tick. There is no ProjectE on
 * Fabric to try the item route with, and nothing else would show whether {@code ItemStackMixin} applied.
 */
final class SelfTestWatch extends Item {

    static Item item;
    static BlockPos furnace;

    private SelfTestWatch(Properties properties) {
        super(properties);
    }

    static void register() {
        item = Registry.register(BuiltInRegistries.ITEM, Compat.id("selftest_watch"), new SelfTestWatch(new Properties()));
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity holder, int slot, boolean selected) {
        if (furnace != null && level instanceof ServerLevel server) SelfTest.extraTicks(server, furnace, 2);
    }
}
