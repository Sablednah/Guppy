package com.sablednah.guppy.neoforge;

import com.sablednah.guppy.watch.Compat;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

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
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Compat.id("selftest_watch"));
        item = Registry.register(BuiltInRegistries.ITEM, key, new SelfTestWatch(new Properties().setId(key)));
    }

    @Override
    public void inventoryTick(ItemStack stack, ServerLevel level, Entity holder, EquipmentSlot slot) {
        if (furnace != null) SelfTest.extraTicks(level, furnace, 2);
    }
}
