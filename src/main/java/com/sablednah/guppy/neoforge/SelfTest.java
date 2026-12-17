package com.sablednah.guppy.neoforge;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;

import com.sablednah.guppy.watch.Attribution;
import com.sablednah.guppy.watch.Compat;
import com.sablednah.guppy.watch.Exclusions;
import com.sablednah.guppy.watch.GuppyTicker;
import com.sablednah.guppy.watch.Sessions;
import com.sablednah.guppy.watch.TickWatch;

import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.TickingBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * {@code ./gradlew runSelfTest} (the shipped jar) or {@code runServer -Pselftest} (the classes): the only headless proof that vanilla's own ticks are left
 * alone and an accelerator's are caught. It plays the accelerators itself, the three ways the real
 * ones work, then waits for the sessions to close, logs a pass/fail block and stops the server.
 *
 * <p>This class is the one in Guppy that {@code Attribution} does not skip, so what it does is
 * reported as mod {@code guppy-selftest}, the way Time in a Bottle's entity is reported as its mod.</p>
 *
 * <p>FABRIC LINES: {@link #hooks} also plays a real player, item, entity and command through every hook,
 * because {@code defaultRequire} is 0 and one that failed to apply would otherwise only be missed. Nothing
 * here may look a Minecraft member up by name: the shipped jar's are {@code method_12345}.</p>
 */
final class SelfTest {

    private static final BlockPos FURNACE = new BlockPos(2, 200, 2);
    private static final BlockPos WHEAT = new BlockPos(5, 200, 5);
    /** Placed by the fake player, so it has somebody to be put to. */
    private static final BlockPos PLACED = new BlockPos(11, 200, 2);
    private static final BlockPos CLICKED = new BlockPos(11, 200, 8);
    /** Vanilla gets this long to tick the furnace (and must not be reported) before we accelerate. */
    private static final int SETTLE_TICKS = 40;
    /** How long the real accelerators get before their sessions are read. */
    private static final int LIVE_TICKS = 60;

    private static boolean running;
    private static int stage;
    private static long stageAt;
    private static int startedBefore;
    private static int endedBefore;
    private static final List<String> FAILED = new ArrayList<>();
    private static int passed;
    private static int expectedSessions;
    private static FakePlayer player;
    private static Stand stand;
    private static Stand rider;

    private SelfTest() {}

    /** Before the registries freeze. */
    static void register() {
        SelfTestWatch.register();
    }

    /** An armour stand that notes which entity Guppy thinks is ticking while it ticks. */
    private static final class Stand extends ArmorStand {
        Entity seen;

        Stand(Level level, double x, double y, double z) {
            super(level, x, y, z);
        }

        @Override
        public void tick() {
            seen = TickWatch.tickingEntity;
            super.tick();
        }
    }

    static boolean requested() {
        return Boolean.getBoolean("guppy.selftest");
    }

    static void start(MinecraftServer server) {
        ServerLevel level = server.overworld();
        level.setChunkForced(0, 0, true);
        level.setBlock(FURNACE, Blocks.FURNACE.defaultBlockState(), 3);
        level.setBlock(WHEAT.below(), Blocks.FARMLAND.defaultBlockState(), 3);
        level.setBlock(WHEAT, Blocks.WHEAT.defaultBlockState(), 3);
        running = true;
        stage = 0;
        stageAt = server.getTickCount();
        Sessions.LOG.info("=== Guppy self-test started ===");
    }

    static void tick(MinecraftServer server) {
        if (!running) return;
        long now = server.getTickCount();
        try {
            if (stage == 0 && now - stageAt >= SETTLE_TICKS) {
                vanillaLeftAlone(server.overworld());
                accelerate(server.overworld());
                hooks(server, server.overworld());
                stage = 1;
                stageAt = now;
            } else if (stage == 1 && now - stageAt >= 20L * (com.sablednah.guppy.GuppyConfig.QUIET_SECONDS.get() + 3)) {
                closed();
                entities();
                exclusions();
                messages();
                if (LiveMods.start(server)) {
                    stage = 2;
                    stageAt = now;
                } else {
                    Sessions.LOG.info("Self-test: no accelerator mods loaded (-PliveMods), so no live check");
                    finish(server);
                }
            } else if (stage == 2) {
                if (now - stageAt >= LIVE_TICKS) {
                    live();
                    finish(server);
                }
            }
        } catch (Throwable t) {
            fail("self-test threw " + t);
            Sessions.LOG.error("Guppy self-test threw", t);
            finish(server);
        }
    }

    private static void vanillaLeftAlone(ServerLevel level) {
        check("vanilla's block-entity pass was seen (the furnace ticked through our ticker)", TickWatch.blockEntityPassSeen);
        check("vanilla's own ticks opened no session", Sessions.startedCount() == 0 && Sessions.active().isEmpty());
        // Random ticks only run near a player, and a headless server has none, so ask vanilla for that pass:
        // the same method, through the same call our mixin marks. Grass and wheat both take random ticks.
        for (int i = 0; i < 5 && !TickWatch.randomPassSeen; i++) {
            level.tickChunk(level.getChunk(WHEAT.getX() >> 4, WHEAT.getZ() >> 4), 20000);
        }
        check("vanilla's random-tick pass was seen", TickWatch.randomPassSeen);
        check("and opened no session", Sessions.startedCount() == 0 && Sessions.active().isEmpty());
        TickWatch.randomPassSeen = true;
        startedBefore = Sessions.startedCount();
        endedBefore = Sessions.endedCount();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void accelerate(ServerLevel level) throws Exception {
        BlockState furnace = level.getBlockState(FURNACE);
        BlockEntity be = level.getBlockEntity(FURNACE);
        check("the furnace has a block entity", be != null);
        if (be == null) return;

        // 1. Time in a Bottle / Temporal Pouch: ask getTicker yourself and call it.
        BlockEntityTicker ticker = furnace.getTicker(level, be.getType());
        check("getTicker hands out our ticker on a server level", ticker instanceof GuppyTicker);
        for (int i = 0; i < 10; i++) ticker.tick(level, FURNACE, furnace, be);

        // 2. ProjectE: read the ticker the chunk bound, and call that.
        BlockEntityTicker bound = boundTicker(level, FURNACE);
        if (bound == null && FabricLoader.getInstance().isModLoaded("lithium")) {
            // Lithium puts an idle furnace to sleep by swapping its bound ticker out, so there is none to read.
            Sessions.LOG.info("Self-test: Lithium has the furnace asleep; using getTicker for ProjectE's route");
            bound = furnace.getTicker(level, be.getType());
        }
        check("the chunk's bound ticker is ours (ProjectE's route)", bound instanceof GuppyTicker);
        if (bound != null) for (int i = 0; i < 5; i++) bound.tick(level, FURNACE, furnace, be);

        // 3. Extra random ticks on a crop.
        BlockState wheat = level.getBlockState(WHEAT);
        for (int i = 0; i < 3; i++) wheat.randomTick(level, WHEAT, level.getRandom());

        List<Sessions.Session> active = Sessions.active();
        check("one session for the unattributed extra ticks", active.size() == 1);
        if (active.size() == 1) {
            Sessions.Session s = active.get(0);
            check("15 extra block-entity ticks counted (got " + s.blockEntityTicks() + ")", s.blockEntityTicks() == 15);
            check("3 extra random ticks counted (got " + s.randomTicks() + ")", s.randomTicks() == 3);
            check("2 blocks touched (got " + s.blocks() + ")", s.blocks() == 2);
            check("named the mod that did it (" + s.what + ")", s.what.contains("mod guppy-selftest"));
            check("said nobody could be named (" + s.who + ")", s.who.startsWith("unknown"));
            check("nobody is messaged when nobody is using it", s.target == null);
        }

        // 4. From an entity's tick, the way the bottle's entity does it: its own session, named by the entity.
        ArmorStand stand = new ArmorStand(level, 2.5, 201, 2.5);
        TickWatch.tickingEntity = stand;
        try {
            for (int i = 0; i < 4; i++) ticker.tick(level, FURNACE, furnace, be);
        } finally {
            TickWatch.tickingEntity = null;
        }
        active = Sessions.active();
        check("an entity's extra ticks get a session of their own", active.size() == 2);
        if (active.size() == 2) {
            Sessions.Session s = active.get(1);
            check("named by the entity (" + s.what + ")", s.what.startsWith("entity minecraft:armor_stand"));
            check("4 ticks on the entity's session (got " + s.blockEntityTicks() + ")", s.blockEntityTicks() == 4);
        }
        check("two sessions started", Sessions.startedCount() - startedBefore == 2);
        expectedSessions = 2;
    }

    /** {@code n} extra ticks for the block entity at {@code pos}, the way a bottle gives them. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static void extraTicks(ServerLevel level, BlockPos pos, int n) {
        BlockState state = level.getBlockState(pos);
        BlockEntity be = level.getBlockEntity(pos);
        if (be == null) return;
        BlockEntityTicker ticker = state.getTicker(level, be.getType());
        for (int i = 0; i < n; i++) ticker.tick(level, pos, state, be);
    }

    /** FABRIC LINES: every hook that names who and what, through the game's own code. */
    private static void hooks(MinecraftServer server, ServerLevel level) {
        player = FakePlayer.get(level);
        String name = Compat.name(player);
        player.setPos(PLACED.getX() + 0.5, PLACED.getY(), PLACED.getZ() + 4.5);

        // A block placed: BlockItemMixin. Something ticked from that block is put to whoever placed it.
        level.setBlock(PLACED, Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(PLACED.below(), Blocks.STONE.defaultBlockState(), 3);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FURNACE));
        player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, top(PLACED.below())));
        BlockEntity placed = level.getBlockEntity(PLACED);
        check("the fake player placed a furnace", placed != null);
        if (placed == null) return;
        TickWatch.vanillaTicking = placed;
        try {
            extraTicks(level, FURNACE, 1);
        } finally {
            TickWatch.vanillaTicking = null;
        }
        Sessions.Session s = session("block minecraft:furnace at " + PLACED.getX());
        check("put to whoever placed the block (" + (s == null ? "no session" : s.who) + ")",
                s != null && s.who.startsWith(name + " (placed it"));
        check("somebody who placed it earlier is not messaged", s != null && s.target == null);

        // An item in an inventory: ItemStackMixin. Named by the item, put to its holder.
        SelfTestWatch.furnace = PLACED;
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(SelfTestWatch.item));
        player.getInventory().tick();
        SelfTestWatch.furnace = null;
        s = session("item guppy:selftest_watch");
        check("an item's extra ticks are put to its holder (" + (s == null ? "no session" : s.who) + ")",
                s != null && s.who.equals(name) && player.getUUID().equals(s.target));

        // A block clicked: UseBlockCallback. An entity with no owner there is put to whoever clicked.
        level.setBlock(CLICKED, Blocks.STONE.defaultBlockState(), 3);
        player.gameMode.useItemOn(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND, top(CLICKED));
        stand = new Stand(level, CLICKED.getX() + 0.5, CLICKED.getY() + 1, CLICKED.getZ() + 0.5);
        TickWatch.tickingEntity = stand;
        try {
            extraTicks(level, FURNACE, 1);
        } finally {
            TickWatch.tickingEntity = null;
        }
        s = null;
        for (Sessions.Session a : Sessions.active()) {
            if (a.what.startsWith("entity minecraft:armor_stand") && a.who.startsWith(name)) s = a;
        }
        check("an ownerless entity is put to whoever just clicked there (" + (s == null ? "no session" : s.who) + ")",
                s != null && s.who.contains("with guppy:selftest_watch") && player.getUUID().equals(s.target));
        expectedSessions += 3;

        // A Torcherino's way in: the block's own getTicker, not the state's. BaseEntityBlockMixin.
        sideDoor(level);

        // A tick command: CommandsMixin.
        int before = GuppyEvents.commandsLogged;
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(),
                "/gamerule randomTickSpeed 3");
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "/list");
        check("a tick command is logged, and another is not (got " + (GuppyEvents.commandsLogged - before) + ")",
                GuppyEvents.commandsLogged - before == 1);

        // Which mod a class came from: the loader's own lookup.
        check("the loader names our classes (" + Attribution.modOf(Sessions.class) + ")",
                "guppy".equals(Attribution.modOf(Sessions.class)));
        check("and Fabric API's (" + Attribution.modOf(UseBlockCallback.class) + ")",
                Attribution.modOf(UseBlockCallback.class).startsWith("fabric-"));

        // An entity's own tick, and a passenger's: ServerLevelMixin. Read in entities(), once they have ticked.
        rider = new Stand(level, stand.getX(), stand.getY(), stand.getZ());
        level.addFreshEntity(stand);
        level.addFreshEntity(rider);
        check("one armour stand rides the other", rider.startRiding(stand));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void sideDoor(ServerLevel level) {
        BlockState state = level.getBlockState(FURNACE);
        BlockEntity be = level.getBlockEntity(FURNACE);
        BlockEntityTicker ticker = ((EntityBlock) state.getBlock()).getTicker(level, state, be.getType());
        check("a ticker asked of the block is ours too (a Torcherino's route)", ticker instanceof GuppyTicker);
        Sessions.Session s = session("code (mod guppy-selftest");
        long before = s == null ? 0 : s.blockEntityTicks();
        BlockEntityTicker outer = GuppyTicker.wrap((l, p, st, b) -> ticker.tick(l, p, st, b));
        outer.tick(level, FURNACE, state, be);
        check("a ticker that calls another for the same block is one tick",
                s != null && s.blockEntityTicks() - before == 1);
    }

    private static BlockHitResult top(BlockPos pos) {
        return new BlockHitResult(new Vec3(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5), Direction.UP, pos, false);
    }

    private static Sessions.Session session(String what) {
        for (Sessions.Session s : Sessions.active()) if (s.what.startsWith(what)) return s;
        return null;
    }

    private static void entities() {
        check("a ticking entity is known while it ticks", stand != null && stand.seen == stand);
        check("and so is a passenger", rider != null && rider.seen == rider);
    }

    /**
     * What ProjectE does: the level's list of tickers, then the wrapper's and the bound ticker's own field.
     * By type, not by name, because the shipped jar's fields have no names to look for.
     */
    private static BlockEntityTicker<?> boundTicker(ServerLevel level, BlockPos pos) throws Exception {
        for (Field f : Level.class.getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers()) || !List.class.isAssignableFrom(f.getType())) continue;
            f.setAccessible(true);
            if (!(f.get(level) instanceof List<?> list)) continue;
            for (Object wrapper : list) {
                if (!(wrapper instanceof TickingBlockEntity ticking) || !pos.equals(ticking.getPos())) continue;
                TickingBlockEntity bound = field(wrapper, TickingBlockEntity.class);
                return bound == null ? null : field(bound, BlockEntityTicker.class);
            }
        }
        return null;
    }

    private static <T> T field(Object owner, Class<T> type) throws Exception {
        for (Field f : owner.getClass().getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers()) || !type.isAssignableFrom(f.getType())) continue;
            f.setAccessible(true);
            return type.cast(f.get(owner));
        }
        return null;
    }

    private static void closed() {
        check("every session closed once it went quiet", Sessions.active().isEmpty());
        check("all " + expectedSessions + " sessions logged an end (got " + (Sessions.endedCount() - endedBefore) + ")",
                Sessions.endedCount() - endedBefore == expectedSessions);
    }

    private static void exclusions() {
        Exclusions ex = Exclusions.of(List.of("*sprinkler*", "*twerk*", "torcherino", "*watering_can*"));
        check("exclude: a sprinkler block by id", ex.excludes("cyclic", "com.lothrazar.cyclic.X", "cyclic:sprinkler"));
        check("exclude: a twerk mod by its class", ex.excludes("twerkitmeal", "com.x.TwerkHandler", ""));
        check("exclude: a bare id is that mod only", ex.excludes("torcherino", "a.B", "") && !ex.excludes("torcherinoplus", "a.B", ""));
        check("exclude: a watering can item", ex.excludes("justdirethings", "a.B", "justdirethings:watering_can"));
        check("exclude: leaves the Watch of Flowing Time alone",
                !ex.excludes("projecte", "moze_intel.projecte.gameObjs.items.rings.TimeWatch", "projecte:watch_of_flowing_time"));
        check("exclude: leaves Time in a Bottle alone",
                !ex.excludes("tiab", "org.mangorage.tiab.common.entities.TimeAcceleratorEntity", "tiab:time_accelerator"));
    }

    private static void messages() {
        String coloured = Announcer.format("&6Patience of a {player}", "Guppy", "x").getString();
        check("& codes become colour codes (" + coloured + ")", coloured.equals("§6Patience of a Guppy"));
        check("{what} is the short name", Announcer.thing("item projecte:watch_of_flowing_time (mod projecte: moze_intel.X)")
                .equals("projecte:watch_of_flowing_time"));
        check("{what} of a block drops the position", Announcer.thing("block projecte:dm_pedestal at 1 2 3 (mod projecte: x)")
                .equals("projecte:dm_pedestal"));
    }

    /** Every real accelerator found has a session of its own, named by it, that has counted ticks. */
    private static void live() {
        List<Sessions.Session> active = Sessions.active();
        for (Sessions.Session s : active) {
            Sessions.LOG.info("Self-test (live): #{} who: {} | what: {} | {}", s.id, s.who, s.what, s.tally());
        }
        for (LiveMods.Expectation e : LiveMods.expected()) {
            Sessions.Session found = null;
            for (Sessions.Session s : active) if (s.what.startsWith(e.whatContains())) found = s;
            check("live: " + e.label() + " was caught and named", found != null);
            if (found != null) check("live: " + e.label() + " counted extra ticks (" + found.tally() + ")",
                    found.blockEntityTicks() + found.randomTicks() > 0);
        }
    }

    private static void check(String what, boolean ok) {
        if (ok) {
            passed++;
            Sessions.LOG.info("  PASS {}", what);
        } else {
            fail(what);
        }
    }

    private static void fail(String what) {
        FAILED.add(what);
        Sessions.LOG.error("  FAIL {}", what);
    }

    private static void finish(MinecraftServer server) {
        running = false;
        if (rider != null) rider.discard();
        if (stand != null) stand.discard();
        if (FAILED.isEmpty()) {
            Sessions.LOG.info("=== Guppy self-test PASSED ({} checks) ===", passed);
        } else {
            Sessions.LOG.error("=== Guppy self-test FAILED: {} of {} ===", FAILED.size(), passed + FAILED.size());
            for (String f : FAILED) Sessions.LOG.error("  - {}", f);
        }
        server.halt(false);
    }
}
