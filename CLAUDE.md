# CLAUDE.md

Working notes. `README.md` says what the mod does. This file covers the conventions it doesn't.

Guppy is a small joke mod with one useful half: it logs tick acceleration. The build, stamp,
deploy and publishing setup follows `../CityWorld-ReForged` (and `../ChatFilter-ReForged`, which
has the mixin and self-test conventions). It ships on the same six lines as CityWorld.

## Build & run

```bash
export JAVA_HOME=/mnt/d/Repos/sable/CityWorld-ReForged/tools/jdk21   # jdk17 on mc1.20.1, jdk25 on 26.x
./gradlew compileJava
./gradlew runServer -Pselftest     # headless self-test: logs PASS/FAIL and stops the server
./gradlew build                    # build/libs/guppy-<v>+mc<mc>.jar
./deploy.sh                        # build + copy into this line's CurseForge instance
```

- `run/server.properties` uses port **25590** (flat world, offline). It's gitignored, so set it by hand.
- **`SelfTest` is the only headless proof.** It plays the three accelerator styles itself:
  `getTicker` from outside, the chunk's bound ticker (ProjectE's route, by reflection), and an
  entity's tick. It also checks that vanilla's own ticks open no session. A headless server has no
  player, so no random-tick pass runs. The test says so and turns random-tick detection on by hand.
- If `vanilla's own ticks opened no session` fails with a real mod's entity as session #1, an earlier live
  run saved that entity in the test world. Use a fresh world (`level-name` in `run/server.properties`).
- Real mods can go in `run/mods` for a live check (GAG and ProjectE exist for 1.21.1; Time in a
  Bottle exists for 1.21.1 and 26.x).

### Fabric lines

The `mc<version>-fabric` branches use Loom, and the commands differ a little:

```bash
./gradlew runSelfTest                      # the shipped jar on a real production server
./gradlew runSelfTest -PliveMods=<folder>  # the same, with every jar in that folder
./gradlew prodClient                       # the shipped jar in a real client
./deploy.sh                                # into that version's Fabric instance; picks its own JDK
```

- **`runSelfTest` is the proof, not `runServer -Pselftest`.** Dev runs on readable names, players don't.
- Try new detection with Lithium in `-PliveMods`. It rewrites vanilla's tick loops.
- 1.20.1 on WSL: put `scripts/wsl-stubs` first on the PATH, or start-up sits for ten minutes in `lshw`.
- Dev server ports are 25680-25685, one per line (`docs/VERSIONS.md`).

### Multiplayer (the broadcast, the cooldown)

The self-test has no players, so anything about who is told needs real clients. `TestClient.cmd`
(from SableCraft-Standards; read its comments) launches dev clients **from Windows**:
`TestClient.cmd main` is Sablednah, the default is TestBuddy, and `third` is TestThird.

- Start `./gradlew runServer` in WSL. Enable RCON in `run/server.properties` with a port of its own
  (`rcon.port=25591`), because Standards uses 25575.
- From WSL: `cmd.exe /c "TestClient.cmd main" < /dev/null &` and `cmd.exe /c TestClient.cmd < /dev/null &`.
  The first launch compiles for several minutes. Wait for "joined the game" in the server log.
- Trigger without anyone clicking: on 1.21.1, with ProjectE in `run/mods`, run
  `give Sablednah projecte:watch_of_flowing_time[projecte:active=true]` near a furnace (creative).
- Read chat from the **client** logs: `grep -o '\[CHAT\].*' runBuddy/logs/latest.log`. RCON does
  not see messages sent to players.
- Stop with RCON `stop`. Kill the clients from PowerShell (`Get-CimInstance Win32_Process`, matching
  `runMain|runBuddy|TestClient`): `pgrep` can't see them.
- Verified 2026-10-22 on 1.21.1: Sablednah got "Captain Guppy!", and TestBuddy got
  "Sablednah is Captain Guppy!".

## How detection works (read before changing anything)

`watch/TickWatch` holds the whole idea. In short:

- **Block entities**: `BlockStateBaseMixin` wraps every server-side `getTicker` result in
  `GuppyTicker`. `LevelMixin` sets `vanillaSlot` around each `TickingBlockEntity.tick()` in
  `Level.tickBlockEntities`. The first `GuppyTicker` to run inside that call takes the slot and is
  vanilla's tick. Every other call counts as extra. That includes a ticker called from *inside*
  another block entity's vanilla tick, which is how pedestals and Torcherinos work. A Torcherino asks
  the block for its ticker, not the state, so `BaseEntityBlockMixin` wraps `createTickerHelper` too.
- **Random ticks**: `ServerLevelMixin` counts depth around the whole of `tickChunk`, because Lithium
  replaces the loop inside it. A `randomTick` at depth 0 is extra.
- **Context** (who/what): the entity being ticked (`tickNonPassenger` / `tickPassenger`) and the
  item stack being inventory-ticked (`ItemStack.inventoryTick`). `Recent` remembers clicks and
  placements as a fallback.
- **Attribution**: one stack walk when a session opens, never per tick. The first frame that
  isn't Minecraft, the loader, mixin or Guppy is the culprit. A stack with no such frame belongs to
  vanilla (bone meal on a grown stem calls `randomTick`) and its session is silent. Mod ids come
  from the loader's scan data by package, because the runtime class-to-jar mapping changes between
  FML versions (`IModFileInfo.moduleName` is gone on FML 10).

Mixins use `defaultRequire = 0`. If one fails to apply, its pass is never seen, and
`blockEntityPassSeen` / `randomPassSeen` keep that kind of detection off rather than reporting
every vanilla tick. `GuppyEvents.healthCheck` warns after a minute of play.

**When porting, check these call sites first:** `Level.tickBlockEntities` (the
`TickingBlockEntity.tick()` invoke), `ServerLevel.tickChunk`, `BaseEntityBlock.createTickerHelper`,
`ServerLevel.tickNonPassenger` / `tickPassenger`, `ItemStack.inventoryTick` (the `Item.inventoryTick`
descriptor changes between lines), and `BlockStateBase.getTicker` / `randomTick`. Names that move
between lines (dimension id, player name) live in `watch/Compat`.

## Branches

`main` = 1.21.11, plus `mc1.20.1` (Forge 47, `legacyforge` MDG), `mc1.21.1`, `mc26.1`, `mc26.2`,
`mc26.3`. Each has a Fabric twin named `mc<version>-fabric` (`mc1.21.11-fabric` for `main`).
Features land on `main` and get cherry-picked onto the others. Docs live on `main` only.
Porting notes go in `docs/VERSIONS.md`. CurseForge only.

## Tone

Player-facing strings are dry. The joke is the message pool, which is the owner's to change.
