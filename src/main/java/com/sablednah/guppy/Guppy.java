package com.sablednah.guppy;

import com.sablednah.guppy.neoforge.Announcer;
import com.sablednah.guppy.neoforge.GuppyEvents;
import com.sablednah.guppy.watch.Exclusions;
import com.sablednah.guppy.watch.Sessions;
import com.sablednah.guppy.watch.TickWatch;

import fuzs.forgeconfigapiport.fabric.api.v5.ConfigRegistry;
import fuzs.forgeconfigapiport.fabric.api.v5.ModConfigEvents;
import net.fabricmc.api.ModInitializer;
import net.neoforged.fml.config.ModConfig;

/**
 * Guppy: for players with the patience of a guppy.
 *
 * <p>After X33n's rant in SkyFactory ("you have the patience of a guppy"). Whenever something hands
 * out extra ticks (a Time in a Bottle, a Watch of Flowing Time, a Temporal Pouch, a Torcherino or
 * anything else built the same way) the player is told so, and the server log records who, what,
 * where and when, which is the part an owner actually wants after a lag spike.</p>
 *
 * <p>Detection is of the ticks themselves, not of any particular item: see
 * {@link com.sablednah.guppy.watch.TickWatch}. Server-side; a client only needs it for the splash.</p>
 */
public final class Guppy implements ModInitializer {

    public static final String MODID = "guppy";

    /** FABRIC LINES: the common entrypoint, named in fabric.mod.json. */
    @Override
    public void onInitialize() {
        // Which build, not just which release. Same format across the family of mods.
        Sessions.LOG.info("Guppy {}", BuildInfo.describe());

        GuppyEvents.register();
        Sessions.onStart(Announcer::announce);

        // Listening before registering: Forge Config API Port loads a common config as it is registered.
        ModConfigEvents.loading(MODID).register(config -> {
            if (config.getSpec() == GuppyConfig.SPEC) apply();
        });
        ModConfigEvents.reloading(MODID).register(config -> {
            if (config.getSpec() == GuppyConfig.SPEC) apply();
        });
        // COMMON here even on 26.3, where NeoForge renamed it LOCAL: the port still calls it COMMON, and the
        // file is guppy-common.toml as before.
        ConfigRegistry.INSTANCE.register(MODID, ModConfig.Type.COMMON, GuppyConfig.SPEC);
    }

    private static void apply() {
        TickWatch.configure(GuppyConfig.BLOCK_ENTITIES.get(), GuppyConfig.RANDOM_TICKS.get());
        Sessions.configure(new Sessions.Settings(GuppyConfig.LOG.get(), GuppyConfig.QUIET_SECONDS.get(),
                GuppyConfig.ONGOING_MINUTES.get(), GuppyConfig.NEARBY_RADIUS.get(),
                Exclusions.of(GuppyConfig.EXCLUDE.get())));
        GuppyEvents.configure();
    }
}
