# MakeCode for Minecraft compatibility matrix

Issue #395 (parent #370). Evidence and priorities only: this document changes no code.

It answers, for every call on MakeCode for Minecraft's public reference: does a program that uses it run in Halison
Code, what works differently on Java Edition, who is allowed to use it, where the code and the tests are, and which
issue owns the rest.

Base: `develop` on 2026-12-03, after #532, #533 and #534. MakeCode pages read the same day.

## Sources

- MakeCode reference: [minecraft.makecode.com/reference](https://minecraft.makecode.com/reference) and its eight
  namespace pages (`/reference/player`, `blocks`, `mobs`, `agent`, `builder`, `gameplay`, `positions`, `shapes`). The
  pages show example calls, not signatures. The [block gallery](https://minecraft.makecode.com/block-gallery) lists the
  same categories plus `loops` and gives no calls of its own.
- Halison Code declarations: `target/libs/core/sims.d.ts` (generated from `target/sim/api.ts`), `target/libs/core/ns.ts`
  and `target/libs/core/enums.d.ts`.
- Server validation: `RobotCommand.parse` in `core/src/main/java/halisoncode/robot/RobotCommand.java`. Each op it
  accepts is also in `ProtocolTest`, `ProtocolFuzzTest` (`core/src/test/java/halisoncode/net/`) and `RobotCommandTest`
  (`fabric/src/test/java/halisoncode/robot/`). The tables below name only the GameTests and editor tests.
- Editor tests: every block in the toolbox has a program in `e2e/programs/blocks.mjs` that the editor suite
  (`./gradlew :fabric:26.3:editorTest`) compiles, turns into blocks and back.
- Player help: [guide-en.md](player/guide-en.md) and [guide-nb.md](player/guide-nb.md), section "All robot commands".
- Semantics already recorded: [architecture.md](architecture.md) section 5 (API spec v1), the robot-free calls in
  [robot-free-building.md](robot-free-building.md), and the levels in [permission-levels.md](permission-levels.md).

MakeCode for Minecraft's own source is not public, so a difference is only listed where the reference page, a
Microsoft example or our own test shows it. Nothing here was compared with Minecraft Education in game; a row says
"Implemented" when our call takes MakeCode's name and arguments and does what the reference describes on Java Edition.

## Licence

MakeCode for Minecraft's source is not public, so nothing in Halison Code is copied from it. Names, arguments and
enum values follow the public reference pages, which a program needs to paste in unchanged. Our declarations, help
texts and Norwegian strings are written from scratch. The block and item id numbers come from public data, never
Microsoft's enum list (#29), and the one complete set of MakeCode typings found is GPL-3.0 and was only read, not
used (licence warning in [architecture.md](architecture.md), section 4). Microsoft's MIT example projects may be used
as test programs (#31).

## Status values

- **Implemented**: same name and arguments; a pasted program runs.
- **Partial**: the call exists, but some arguments or results differ. The row says how.
- **Missing**: no call with that name. An imported program shows it underlined in red (guide, "Projects from MakeCode
  for Minecraft").
- **Excluded**: left out on purpose, or only behind a setting that is off by default.
- **Unverified**: built, but the MakeCode behaviour it copies could not be confirmed from a public source.

## Authority

Every call that changes the world runs with the rights of the player who runs the program, never more. The robot's
calls need `halisoncode.robot` and, for building, `halisoncode.build`. Calls without a robot are on the levels of
[permission-levels.md](permission-levels.md): `world`, `entities`, `game` and `commands`, each a game rule with the
values everybody, builders, ops and off. Two kinds of call are never offered without a gate:

- Raw commands (`player.execute`, `mobs.execute`, `mobs.executeDetect`): excluded. #516 decides whether they come on
  the `commands` level, off by default.
- Changes to the whole world or to other players (time, weather, game rules, game mode, mobs by selector): missing,
  and when built they go on the `game` or `entities` level, ops only by default (#514, #515).

## player

| MakeCode call | Status | Halison Code | Evidence | Issue |
|---|---|---|---|---|
| `player.say(text)` | Partial | A system message to the owner only, not a public chat line. | `PlayerApi.java`; GameTest `playerCallsAnswerAboutTheOwner` | closed #26 |
| `player.teleport(pos)` | Implemented | Needs `halisoncode.teleport`: by default the host of a singleplayer world or an op. | GameTests `playerTeleportNeedsOperator`, `playerTeleportForAnOperator`, `permissionModDecidesTeleport` | closed #26 |
| `player.position()` | Implemented | The owner's feet block, world coordinates. | GameTest `playerCallsAnswerAboutTheOwner` | closed #26 |
| `player.name()` | Implemented | | GameTest `playerCallsAnswerAboutTheOwner` | closed #26 |
| `player.onChat(text, handler)` | Implemented | Up to three numbers after the keyword; only the owner's own chat. | GameTests `anotherPlayersChatNeverReachesTheProgram`, `halisonCodeChatCommand` | closed #27 |
| `player.runChatCommand(text)` | Partial | Runs the program's own `onChat` handlers in the editor; never a vanilla command. | `target/sim/simulator.ts`; `blocks.mjs` | closed #27 |
| `player.onDied(handler)` | Implemented | The owner's death only. | GameTest in `RelayGameTests` subscribing to `died` | closed #27 |
| `player.runChatCommandWithArguments(text, args)` | Missing | | | #513 |
| `player.onTravelled(method, handler)` | Missing | | | #513 |
| `player.onArrowShot(handler)` | Missing | | | #513 |
| `player.onTeleported(handler)` | Missing | | | #513 |
| `player.onTellCommand(text, handler)` | Missing | | | #513 |
| `player.tell(selector, text)` | Missing | | | #513 |
| `player.onItemInteracted(item, handler)` | Missing | | | #392 |
| `player.execute(command)` | Excluded | Raw command. | | #516 |

Halison Code extra: `player.getOrientation()` (GameTest `playerOrientationIsMinus180AtNorth`).

## blocks

| MakeCode call | Status | Halison Code | Evidence | Issue |
|---|---|---|---|---|
| `blocks.place(block, pos)` | Implemented | A fill of one block. Without a robot on the `world` level, with a robot from its inventory unless items are free. | `ns.ts`; `blocks.mjs` | closed #90, #512 |
| `blocks.fill(block, from, to, operation)` | Implemented | At most 32768 blocks; shares the build budget per tick. | GameTests in `RelayGameTests` and `RobotGameTests` (`hollowFillWithTooFewBlocksSaysWhy`) | closed #90, #512 |
| `blocks.replace(new, old, from, to)` | Implemented | On the player build queue, level `world`, spawn protection kept. | GameTests `twoPlayersBuildingShareTheBudget`, `worldBuildStopsWhenThePlayerLeaves`, `worldCallsKeepToSpawnProtection` | closed #512, #391 |
| `blocks.clone(from, to, dest, mask, mode)` | Implemented | As `blocks.replace`. | `RelayGameTests` | closed #512 |
| `blocks.cloneFiltered(from, to, dest, block, mode)` | Implemented | As `blocks.replace`. | `RelayGameTests` | closed #512 |
| `blocks.print(text, block, pos, direction)` | Partial | Our own 7-block-high font (`BlockFont`), at most 32 characters; letters look different from MakeCode's. | `RelayGameTests` | closed #512 |
| `blocks.testForBlock(block, pos)` | Partial | Compares the kind of block, not its state; loaded chunks only. | `RelayGameTests` | closed #512 |
| `blocks.onBlockBroken(block, handler)` | Implemented | Only blocks the owner breaks by hand. | GameTests `blockBrokenByTheOwnerOnly`, `blockBrokenEventsAreCapped` | closed #89 |
| `blocks.blockWithData(block, data)`, `blocks.blockById(id)` | Implemented | `id \| data << 16` in the editor. | `BlockIdsTest`; `blocks.mjs` | closed #512 |
| `blocks.blockByName(name)` | Partial | Takes a Java id (`oak_planks`), not a Bedrock name. | `RelayGameTests` | closed #512 |
| `blocks.repeater`, `blocks.comparator`, `blocks.lever` | Implemented | Placed in their state by robot and robot-free calls. | GameTest `redstoneValuesArePlacedInTheirState`; `BlockIdsTest` | closed #512 |
| `blocks.onBlockPlaced(block, handler)` | Missing | | | #392 |

Block ids follow MakeCode's legacy numbers for the blocks that have one. Every other block of Java 26.3 with an item
has a constant of its own whose value is its item's code (#29). A block with no Java counterpart has no constant; see
"Block ids" in [architecture.md](architecture.md).

## mobs

The whole namespace is missing: `spawn`, `kill`, `give`, `enchant`, `applyEffect`, `clearEffect`, `onMobKilled`,
`target`, `near`, `entitiesByType`, `playerByName`, `playersInGameMode`, `monster`, `teleportToPosition`,
`teleportToPlayer`, and selectors with `atCoordinate`, `withinRadius`, `outsideRadius`, `addRule`. Owner: #515, which
waits on the evaluation in #368. `mobs.execute` and `mobs.executeDetect` are excluded with `player.execute` (#516).

## agent

All agent calls act through a spawned robot, and its FakePlayer carries the owner's rights.

| MakeCode call | Status | Halison Code | Evidence | Issue |
|---|---|---|---|---|
| `agent.move(direction, n)` | Partial | Does not pass through solid blocks, unlike Bedrock; stops early when blocked. | `RobotGameTests`, `NeoForgeSmokeGameTests` | closed |
| `agent.turn(direction)` | Implemented | | `RobotGameTests` | closed |
| `agent.detect(kind, direction)` | Implemented | | GameTest `detectBlockAndRedstone` | closed |
| `agent.inspect(kind, direction)` | Implemented | | `RobotGameTests` | closed |
| `agent.setAssist(assist, on)` | Partial | `PLACE_ON_MOVE` only; the other two values are refused with `BAD_ARGS`. | `RobotCommand.java` (`agent.setAssist`); `RobotGameTests` | #536 |
| `agent.teleportToPlayer()` | Implemented | Same dimension only. | GameTest `teleportToPlayer` | closed #23 |
| `agent.teleport(pos, direction)` | Implemented | A free, loaded block in the robot's dimension, inside the world border. | `RobotGameTests` | closed #23 |
| `agent.getPosition()` | Implemented | | `RobotGameTests` | closed |
| `agent.getOrientation()` | Unverified | 0 south, 90 west, -180 north, -90 east, from the reference page; not compared in Minecraft Education. | `RobotGameTests` | closed #22 |
| `agent.place(direction)` | Implemented | From the selected slot; claims and protection apply. | `RobotGameTests`, `NeoForgeSmokeGameTests` | closed |
| `agent.destroy(direction)` | Partial | Drops go to the robot's inventory; unbreakable blocks stay unbreakable. | `RobotGameTests`, `NeoForgeSmokeGameTests` | closed |
| `agent.interact(direction)` | Implemented | | `RobotGameTests`, `NeoForgeSmokeGameTests` | closed |
| `agent.setSlot(slot)`, `agent.getItemCount(slot)`, `agent.getItemSpace(slot)` | Implemented | Slots 1 to 27. | `RobotGameTests` | closed |
| `agent.setItem(item, count, slot)` | Partial | A creative-style give: needs `halisoncode.free_items` (by default creative, or the game rule `free_items`). | `RobotGameTests`, `RelayGameTests` | closed #51 |
| `agent.collectAll()` | Implemented | Items within one block, by vanilla's pickup rule. | `RobotGameTests`, `NeoForgeSmokeGameTests` | closed #53 |
| `agent.transfer(n, from, to)` | Implemented | | `RobotGameTests` | closed |
| `agent.drop(direction, slot, n)` | Implemented | | `RobotGameTests` | closed |
| `agent.dropAll(direction)` | Implemented | No GameTest yet; protocol tests only. | `ProtocolTest` | closed |
| `agent.till(direction)` | Missing | | | #509 |
| `agent.attack(direction)` | Missing | | | #509 |
| `agent.collect(item)` | Missing | | | #509 |
| `agent.getItemDetail(slot)` | Missing | | | #509 |

Halison Code adds many agent calls of its own (sensors, measuring, containers, crafting, paths, named robots). They are
listed in the guide and in [capability-matrix.md](capability-matrix.md), and are not part of this comparison.

## builder

Halison Code's builder uses the robot today, with its range and inventory.

| MakeCode call | Status | Halison Code | Evidence | Issue |
|---|---|---|---|---|
| `builder.teleportTo(pos)`, `move`, `turn`, `face`, `mark`, `position` | Implemented | | `blocks.mjs` | closed #90 |
| `builder.place(block)`, `builder.line(block)` | Implemented | Through the robot. | `blocks.mjs`; `RobotGameTests` (`shapes.line`) | closed #90 |
| `builder.fill(block)` | Partial | Takes a `FillOperation` as second argument; through the robot. | `blocks.mjs` | closed #90 |
| `builder.setOrigin`, `teleportToOrigin`, `tracePath`, `raiseWall`, `copy`, `paste`, `pushState`, `popState`, `shift` | Missing | | | #511 |

## gameplay

| MakeCode call | Status | Halison Code | Evidence | Issue |
|---|---|---|---|---|
| `gameplay.timeQuery`, `time` | Missing | Halison Code's own `gameplay.timeOfDay()` reads the time of day. | GameTest `timeOfDayAndRainAreRead` | #514 |
| `gameplay.timeSet`, `timeAdd`, `setWeather`, `toggleDownfall`, `setGameRule`, `setGameMode` | Missing | Will be on the `game` level, ops only by default. | | #514 |
| `gameplay.xp(n, selector)` | Missing | As giving items. | | #514 |
| `gameplay.title(selector, title, subtitle)` | Missing | | | #514 |

Halison Code extras: `gameplay.timeOfDay()`, `gameplay.isRaining()`, `gameplay.onDayStart(handler)` (closed #87, #89).

## positions

| MakeCode call | Status | Halison Code | Evidence | Issue |
|---|---|---|---|---|
| `pos(x, y, z)`, `world(x, y, z)`, `posLocal(x, y, z)` | Implemented | `pos` is relative to the player's feet with world axes. | `ns.ts`; `blocks.mjs` | closed #90 |
| `posCamera(x, y, z)` | Implemented | The player's horizontal facing; the same as `posLocal(-x, y, z)`. | `ns.ts`; `blocks.mjs` | closed #510 |
| `randpos(from, to)` | Implemented | No test yet. | `ns.ts` | closed |
| `positions.groundPosition(pos)` | Implemented | Answered by the server. | `RelayGameTests` | closed |
| `position.getValue(axis)`, `toWorld()`, `toString()`, `equals(other)`, `add(other)` | Implemented | Methods on `Position`. `toWorld` asks the server. | `sims.d.ts`; `RelayGameTests` (`positions.toWorld`) | closed |
| `positions.add(a, b)` | Missing | The method `a.add(b)` exists; the namespace function does not. | | #536 |
| `positions.equals(a, b)` | Partial | The block "%position = %other" exists as the method `a.equals(b)`; the namespace function does not. | `sims.d.ts` | #536 |

## shapes

| MakeCode call | Status | Halison Code | Evidence | Issue |
|---|---|---|---|---|
| `shapes.line(block, from, to)` | Implemented | Through the robot. | `RobotGameTests` | closed #90 |
| `shapes.circle(block, center, radius, axis, operation)` | Implemented | Through the robot. No GameTest yet; protocol tests only. | `ProtocolTest` | closed #90 |
| `shapes.sphere(block, center, radius, operation)` | Implemented | Through the robot. | `RobotGameTests` | closed #90 |

Halison Code extra: `shapes.maze`.

## loops and the core concepts

`loops.forever` and `loops.pause` are declared in `sims.d.ts`. `if`, `while`, `for`, variables, math, text, lists and
functions come from pxt itself and behave as in every MakeCode editor. They are covered by the editor suite's example
programs (`e2e/programs/examples.mjs`).

## Gaps by issue

Player value: what a lesson gains. Risk: what the call could break if built without its limits.

| Issue | Calls | Player value | Risk | Priority | Milestone |
|---|---|---|---|---|---|
| #509 | `agent.till`, `attack`, `collect`, `getItemDetail` | Farming and inventory lessons run unchanged. | `attack` on players; goes through the FakePlayer, so claims apply. | P2 | 0.4.0 |
| #511 | nine builder calls | Builder lessons (walls, paths, copy and paste) run unchanged. | `copy` and `paste` move many blocks: same caps as `blocks.clone`. | P2 | 0.4.0 |
| #392 | `player.onItemInteracted`, `blocks.onBlockPlaced` | A world that reacts to the player. | Other players' activity must stay private. | P2 | 0.7.0 |
| #513 | travel, arrow, teleport and tell events; `tell`; `runChatCommandWithArguments` | Programs that react to movement and send messages. | `tell` reaches other players: rate limit and chat rules. | P2 | 0.7.0 |
| #514 | time, weather, game rules, game mode, `xp`, `title` | Lessons that set the scene. | Changes the world for everyone: `game` level, ops only by default. | P2 | 0.7.0 |
| #515 | the `mobs` namespace | Animal and effect lessons. | Spawning, selectors and other players: `entities` level, caps per player. | P2 | 0.7.0 |
| #516 | `player.execute`, `mobs.execute`, `mobs.executeDetect` | Old lessons that use commands. | Bypasses every other limit: `commands` level, off by default, or not at all. | P3 | 0.7.0 |
| #536 | `agent.setAssist` values 1 and 2; `positions.add`, `positions.equals` as namespace functions | Fewer red lines in imported programs. | `DESTROY_OBSTACLES` breaks blocks: through the FakePlayer. | P3 | 0.4.0 |

## Duplicates reconciled

On 2026-12-03 the maintainer closed four older issues as duplicates; their scope is in a comment on the issue that
took them over:

- #104 (till) and #103 (attack) into #509.
- #92 (copy and paste) into #511.
- #393 (feedback on the player's own screen) into #514: a title on the own screen stays on the everybody level, a
  title to others is on the game level.

The gaps that had no issue are #536.
