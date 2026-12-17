package com.sablednah.guppy.neoforge;

import java.util.ArrayList;
import java.util.List;

import com.sablednah.guppy.watch.Sessions;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * The self-test's second half, run only when real accelerator mods are loaded ({@code -PliveMods}): their
 * own entities and blocks, doing what they do, against a furnace each. Nothing here is compiled
 * against them; everything is found by registry id, so a line without them simply skips it.
 *
 * <ul>
 *     <li>Any entity type whose id has "accelerat" in it (Time in a Bottle) is summoned on a furnace with
 *         every NBT key such a mod reads.</li>
 *     <li>A {@code torcherino:torcherino} is put beside a furnace, switched on through its own NBT.</li>
 * </ul>
 *
 * <p>FABRIC LINES: there is no ProjectE or Gadgets Against Grind here. The item route is played by
 * {@link SelfTestWatch} instead.</p>
 */
final class LiveMods {

    /** What we expect to see in a session's "what", one per accelerator found. */
    record Expectation(String label, String whatContains) {}

    private static final BlockPos TORCH = new BlockPos(20, 200, 4);

    private static final List<Expectation> EXPECTED = new ArrayList<>();

    private LiveMods() {}

    /** Sets everything up; returns false if there is nothing to test. */
    static boolean start(MinecraftServer server) {
        EXPECTED.clear();
        ServerLevel level = server.overworld();
        level.setChunkForced(1, 0, true);
        int x = 8;
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            String id = BuiltInRegistries.ENTITY_TYPE.getKey(type).toString();
            if (id.startsWith("minecraft:") || !id.contains("accelerat")) continue;
            BlockPos furnace = new BlockPos(x, 200, 10);
            x += 3;
            level.setBlock(furnace, Blocks.FURNACE.defaultBlockState(), 3);
            String nbt = "{timesAccelerated:2,ticksRemaining:400,timeRate:4,remainingTime:400,position:[I;"
                    + furnace.getX() + "," + furnace.getY() + "," + furnace.getZ() + "]}";
            String command = "summon " + id + " " + (furnace.getX() + 0.5) + " " + furnace.getY() + " "
                    + (furnace.getZ() + 0.5) + " " + nbt;
            Sessions.LOG.info("Self-test (live): /{}", command);
            int before = level.getEntitiesOfClass(Entity.class, new AABB(furnace)).size();
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command);
            if (level.getEntitiesOfClass(Entity.class, new AABB(furnace)).size() == before) {
                // GAG's is not summonable: make it the way its pouch does.
                if (!spawn(level, type, furnace)) {
                    Sessions.LOG.warn("Self-test (live): could not spawn {}", id);
                    continue;
                }
            }
            EXPECTED.add(new Expectation(id, "entity " + id));
        }

        for (Block block : BuiltInRegistries.BLOCK) {
            String id = BuiltInRegistries.BLOCK.getKey(block).toString();
            if (!id.equals("torcherino:torcherino")) continue;
            level.setBlock(TORCH.below(), Blocks.STONE.defaultBlockState(), 3);
            level.setBlock(TORCH.east(), Blocks.FURNACE.defaultBlockState(), 3);
            // Redstone mode 2 is "always on"; one block each way, at speed 1.
            String command = "setblock " + TORCH.getX() + " " + TORCH.getY() + " " + TORCH.getZ() + " " + id
                    + "{XRange:1,ZRange:1,YRange:1,Speed:1,RedstoneMode:2,Active:1b}";
            Sessions.LOG.info("Self-test (live): /{}", command);
            level.setBlock(TORCH, Blocks.AIR.defaultBlockState(), 3);
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command);
            EXPECTED.add(new Expectation(id, "block " + id));
        }
        return !EXPECTED.isEmpty();
    }

    /**
     * Creates the entity directly and sets it going through its own setters, by name, the way its
     * item would. {@code EntityType.create} is the part that moves between lines.
     */
    private static boolean spawn(ServerLevel level, EntityType<?> type, BlockPos at) {
        Entity entity = type.create(level, EntitySpawnReason.COMMAND);
        if (entity == null) return false;
        entity.setPos(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        for (String setter : new String[] {"setTimesAccelerated:2", "setTicksRemaining:400", "setTimeRate:4", "setRemainingTime:400"}) {
            String[] nv = setter.split(":");
            try {
                entity.getClass().getMethod(nv[0], int.class).invoke(entity, Integer.parseInt(nv[1]));
            } catch (ReflectiveOperationException ignored) {
                // Not this mod's setter.
            }
        }
        return level.addFreshEntity(entity);
    }

    static List<Expectation> expected() {
        return EXPECTED;
    }
}
