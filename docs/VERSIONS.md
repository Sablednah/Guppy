# Versions

| Branch | Minecraft | Loader | MDG | JDK | Source changes from `main` |
|---|---|---|---|---|---|
| `main` | 1.21.11 | NeoForge 21.11.42 | 2.0.141 | 21 | none |
| `mc1.20.1` | 1.20.1 | **Forge** 47.4.23 | legacyforge 2.0.147 | 17 | see below |
| `mc1.21.1` | 1.21.1 | NeoForge 21.1.251 | 2.0.141 | 21 | `Item.inventoryTick(…, int, boolean)` (runs client-side too, so guarded); `ResourceKey.location`; `GameProfile.getName`; op level as an int; `EntityType.create(Level)` |
| `mc26.1` | 26.1.2 | NeoForge 26.1.2.95 | 2.0.144 | 25 | toolchain and `JAVA_25` mixin level only |
| `mc26.2` | 26.2 | NeoForge 26.2.0.59 | 2.0.144 | 25 | toolchain only |
| `mc26.3` | 26.3 | NeoForge 26.3.0.58-beta | 2.0.147 | 25 | config registered as `LOCAL` with the file name kept (FML 12) |

Ported 2026-10-21. The hooked call sites (see CLAUDE.md) have the same shape on every line.

## Self-test results (2026-10-21)

| Line | Checks | Live, against the real mods in `run/mods` |
|---|---|---|
| 1.21.11 | 27 PASS | none: no accelerator mod is built for 1.21.11 |
| 1.21.1 | 33 PASS | Time in a Bottle 6.5.4, GAG Temporal Pouch 5.2.0 (+ Placebo), ProjectE 1.1.0 Watch of Flowing Time in a hotbar: all caught and named |
| 26.1 / 26.2 | 29 PASS | Time in a Bottle 8.0.0 |
| 26.3 | 27 PASS | none: TiaB 8.0.0 does not load on NeoForge 26.3.0.58 (it uses `ModConfig.Type.SERVER`, which FML 12 removed) |
| 1.20.1 | 27 PASS (dev) | none: the dev runtime is mojmap and released 1.20.1 jars are SRG |

## 1.20.1 (Forge)

- `mods.toml` (not `neoforge.mods.toml`) with `mandatory=true`; mixins are found through the jar
  manifest's `MixinConfigs`, not a `[[mixins]]` block.
- A refmap is written by the Mixin annotation processor (`legacyForge.mixin`). **Check the shipped
  jar's `guppy.refmap.json`**: an empty one compiles and runs in dev, then fails in production.
- No MixinExtras, so `@Redirect` replaces `@WrapOperation` (same bodies, calling the target directly).
- Forge doesn't merge mod `texts/splashes.txt`, so `SplashManagerMixin` (client) adds the line to
  the list `prepare` returns. It copies the list rather than shadowing a field, to stay clear of
  reobfuscation.
- `ForgeConfigSpec.defineListAllowEmpty` has no element-supplier overload.
- Every mod jar needs a `pack.mcmeta` (`pack_format` 15). Without one, Forge shows "failed to load a
  valid ResourcePackInfo" on the loading screen. The NeoForge lines don't need one.
- The production jar was tested by the owner in the `1.20.1  Forge` instance on 2026-12-17: working.

# Fabric

Ported 2026-12-17. One branch per version, each on top of the NeoForge/Forge branch it came from. Jars
are `guppy-<v>+mc<mc>-fabric.jar`. Fabric Loader 0.20.1 everywhere.

| Branch | Minecraft | Loom | Fabric API | Forge Config API Port | JDK | Dev port |
|---|---|---|---|---|---|---|
| `mc1.21.11-fabric` | 1.21.11 | 1.17.21 (remap) | 0.141.7 | 21.11.1 | 21 | 25680 |
| `mc1.21.1-fabric` | 1.21.1 | 1.17.21 (remap) | 0.116.19 | 21.1.6 | 21 | 25681 |
| `mc1.20.1-fabric` | 1.20.1 | 1.17.21 (remap) | 0.92.13 | 8.0.3 | 21, emitting 17 | 25682 |
| `mc26.1-fabric` | 26.1.2 | 1.20.2 (no remap) | 0.155.5 | 26.1.5 | 25 | 25683 |
| `mc26.2-fabric` | 26.2 | 1.20.2 (no remap) | 0.161.2 | 26.2.1 | 25 | 25684 |
| `mc26.3-fabric` | 26.3 | 1.20.2 (no remap) | 0.169.4 | 26.3.1 | 25 | 25685 |

## What differs from NeoForge

- The detection mixins are the same. The package is still `com.sablednah.guppy.neoforge`, as in
  Standards, so cherry-picks apply. Fabric-only mixins are in `mixin/fabric/`.
- Fabric API has no event for a placed block or a command being run, and doesn't merge mod splash
  files: `BlockItemMixin`, `CommandsMixin` and `SplashManagerMixin` stand in for those.
- Attribution asks each loaded mod for the class file, instead of the loader's scan data.
- **Never look a Minecraft member up by name.** Shipped 1.x jars run on intermediary names, so it
  works in dev and fails for players. `SelfTest` finds fields by type.
- Forge Config API Port: 1.21.1 has its NeoForge classes in `fabric.api.neoforge.v4`; 1.20.1 has only
  `ForgeConfigSpec`, in `api.config.v2`. On 26.3 it kept the name `COMMON`, so nothing changes there.
- 26.x: `gradle/gradle-daemon-jvm.properties` makes Gradle run itself on Java 25, which this Loom
  needs, whatever launched it.

## Two things real mods showed

- **Lithium** replaces the loop inside `ServerLevel.tickChunk`, so a hook on the `randomTick` call in
  there never runs, and every vanilla random tick then looks like Lithium speeding time up. So every line
  treats the whole of `tickChunk` as vanilla's pass: `@WrapMethod`, or on Forge 1.20.1, which has no
  MixinExtras, an `@Inject` at each end plus a reset at the end of the server tick.
- **Torcherino** calls `EntityBlock.getTicker` on the block, not `BlockState.getTicker`, so the
  `BlockStateBase` wrap never sees the block-entity ticks it gives. `BaseEntityBlockMixin` wraps
  `createTickerHelper` to catch them.

Both were found on Fabric and carried to the Forge/NeoForge lines on 2026-12-17. There, the self-test
passes on all six, and a player on 1.21.11 and 1.20.1 got past the one-minute health check with no warning
and no false report. The owner tested the shipped 1.20.1 jar in the `1.20.1  Forge` instance, which has
Torcherino 20.0.0, the same day: working. On 1.21.1 with Lithium 0.15.4 and Time in a Bottle 6.5.4, the
owner's crops gave no false report, and the bottle used on beetroots and wheat was logged each time. The
NeoForge self-test still has no check of its own for either.

## Results (2026-12-17)

`runSelfTest` runs the shipped jar on a real production server.

| Line | Alone | With real mods (`-PliveMods`) |
|---|---|---|
| 1.21.11 | 42 PASS | 42 PASS with C2ME and Lithium; no accelerator mod is built for it |
| 1.21.1 | 42 PASS | 44 PASS: Time in a Bottle caught and named, C2ME, Lithium |
| 1.20.1 | 42 PASS | 44 PASS: Torcherino caught and named, C2ME, Lithium |
| 26.1 / 26.2 / 26.3 | 42 PASS | 44 PASS: Time in a Bottle 8.0.0 caught and named, C2ME, Lithium |

- The shipped jar also reached the title screen in a real client on all six, with the splash added.
- Multiplayer, on 1.21.1 with two clients: Sablednah sneak-clicked a furnace with a bottle and saw
  "Patience of a Guppy"; TestBuddy saw "Sablednah is Captain Guppy!". An edited message was used on the
  next click without a restart, and a client with no mods could join.
- The owner played the 1.1.0 jars in the Fabric instances the same day, all caught and named: 1.20.1 with
  Torcherino 20.0.0, 1.21.1 with Torcherino 24.1.0 and Time in a Bottle 6.5.4, 26.2 with Time in a Bottle 8.0.0.
- Not tried on Fabric: Gadgets Against Grind, ProjectE, and multiplayer on the other five lines.
