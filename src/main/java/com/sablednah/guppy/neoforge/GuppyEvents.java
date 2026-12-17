package com.sablednah.guppy.neoforge;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.mojang.brigadier.ParseResults;
import com.sablednah.guppy.GuppyConfig;
import com.sablednah.guppy.watch.Compat;
import com.sablednah.guppy.watch.Recent;
import com.sablednah.guppy.watch.Sessions;
import com.sablednah.guppy.watch.TickWatch;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;

/**
 * The loader side: server lifecycle, the once-a-second sweep, who touched what, and commands.
 *
 * <p>FABRIC LINES: Fabric API's callbacks, and two mixins (in {@code mixin/fabric}) for the two things
 * it has no callback for: a block being placed, and a command being run.</p>
 */
public final class GuppyEvents {

    /** A minute of play with somebody online, then check both vanilla passes have been seen. */
    private static final int HEALTH_CHECK_TICKS = 20 * 60;

    private static List<String> commandPrefixes = List.of();
    private static int ticksWithPlayers;
    private static boolean healthChecked;
    private static MinecraftServer server;
    /** For the self-test: how many commands the log has taken. */
    static int commandsLogged;

    private GuppyEvents() {}

    public static void configure() {
        List<String> prefixes = new ArrayList<>();
        for (String c : GuppyConfig.COMMANDS.get()) {
            String p = normalise(c);
            if (!p.isEmpty()) prefixes.add(p);
        }
        commandPrefixes = List.copyOf(prefixes);
    }

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTING.register(GuppyEvents::onServerStarting);
        ServerLifecycleEvents.SERVER_STARTED.register(GuppyEvents::onServerStarted);
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> Sessions.serverStopping());
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> onServerStopped());
        ServerTickEvents.END_SERVER_TICK.register(GuppyEvents::onServerTick);
        CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> GuppyCommands.register(dispatcher));
        // Ahead of everybody else: the first listener to answer ends the round, so a bottle or a pouch
        // built on this same callback would otherwise hide the click that started it.
        UseBlockCallback.EVENT.addPhaseOrdering(Compat.id("first"), Event.DEFAULT_PHASE);
        UseBlockCallback.EVENT.register(Compat.id("first"), (player, level, hand, hit) -> {
            if (player instanceof ServerPlayer p) onRightClickBlock(p, hand, hit);
            return InteractionResult.PASS;
        });
        if (SelfTest.requested()) SelfTest.register();
    }

    /** The running server, or null. */
    static MinecraftServer server() {
        return server;
    }

    private static void onServerStarting(MinecraftServer starting) {
        server = starting;
        TickWatch.serverStarting(starting.getRunningThread());
        ticksWithPlayers = 0;
        healthChecked = false;
    }

    private static void onServerStarted(MinecraftServer started) {
        Sessions.serverStarted(started);
        if (SelfTest.requested()) SelfTest.start(started);
    }

    private static void onServerStopped() {
        server = null;
        TickWatch.serverStopped();
        Recent.clear();
        Announcer.clear();
    }

    private static void onServerTick(MinecraftServer server) {
        if (server.getTickCount() % 20 == 0) Sessions.sweep();
        if (!healthChecked && server.getPlayerCount() > 0 && ++ticksWithPlayers >= HEALTH_CHECK_TICKS) {
            healthChecked = true;
            healthCheck();
        }
        SelfTest.tick(server);
    }

    /**
     * A mixin another mod has beaten to the same method leaves that pass unseen, and detection of
     * that kind off. Say so once, rather than leave an owner trusting a silent log.
     */
    private static void healthCheck() {
        if (!TickWatch.blockEntityPassSeen) {
            Sessions.LOG.warn("Guppy has not seen vanilla's block-entity pass after a minute of play, so it is not "
                    + "watching block-entity acceleration. Another mod may have changed Level.tickBlockEntities.");
        }
        if (!TickWatch.randomPassSeen) {
            Sessions.LOG.warn("Guppy has not seen vanilla's random-tick pass after a minute of play, so it is not "
                    + "watching random-tick acceleration. Is randomTickSpeed 0, or has another mod changed ServerLevel.tickChunk?");
        }
    }

    private static void onRightClickBlock(ServerPlayer player, InteractionHand hand, BlockHitResult hit) {
        ItemStack held = player.getItemInHand(hand);
        String item = held.isEmpty() ? Recent.EMPTY_HAND : BuiltInRegistries.ITEM.getKey(held.getItem()).toString();
        Recent.clicked(player.level().dimension(), hit.getBlockPos(),
                new Recent.Touch(player.getUUID(), Compat.name(player), item, Sessions.now()));
    }

    /** From {@code BlockItemMixin}: a player has put a block down. */
    public static void onPlace(ServerPlayer player, Level level, BlockPos pos, BlockState placed) {
        String block = BuiltInRegistries.BLOCK.getKey(placed.getBlock()).toString();
        Recent.placed(level.dimension(), pos,
                new Recent.Touch(player.getUUID(), Compat.name(player), block, Sessions.now()));
    }

    /**
     * From {@code CommandsMixin}. {@code /tick rate 100} and friends speed up the whole server; that
     * belongs in the same log.
     */
    public static void onCommand(ParseResults<CommandSourceStack> parsed) {
        if (!GuppyConfig.LOG_COMMANDS.get() || commandPrefixes.isEmpty()) return;
        String typed = parsed.getReader().getString();
        String command = normalise(typed);
        boolean watched = false;
        for (String prefix : commandPrefixes) {
            if (command.equals(prefix) || command.startsWith(prefix + " ")) {
                watched = true;
                break;
            }
        }
        if (!watched) return;
        CommandSourceStack source = parsed.getContext().getSource();
        Vec3 at = source.getPosition();
        commandsLogged++;
        Sessions.LOG.info("Tick command | who: {} | command: /{} | where: {} {} {} {} | when: {}",
                source.getTextName(), typed.replaceFirst("^/", ""),
                Compat.dimension(source.getLevel().dimension()), (int) Math.floor(at.x), (int) Math.floor(at.y),
                (int) Math.floor(at.z), Sessions.timestamp());
    }

    private static String normalise(String command) {
        String c = command.trim();
        if (c.startsWith("/")) c = c.substring(1);
        return c.replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }
}
