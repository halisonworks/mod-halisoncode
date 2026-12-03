# Building without a robot: who builds, with what, where

Issue #367, part of #366. Status: decided by the owner on 2026-12-02. Base: `develop` after #528.

## Why

Today every call that changes blocks acts through the player's robot: `blocks.fill`, `blocks.place`, the shapes and
the builder go through `RobotManager.build`, take blocks from the robot's inventory, and stay within 32 blocks of the
robot ([capability-matrix.md](capability-matrix.md), rows `blocks.fill` to `builder.fill`). MakeCode for Minecraft also
has calls that change blocks with no agent at all: `blocks.replace`, `clone`, `print` and the rest of the builder
(#511, #512). [permission-levels.md](permission-levels.md) put them in the level `world` and says no `world` call is
registered before this record decides how they act. The capability contract adds the rule that a robot-free edit
uses its own op strings and never takes over today's robot calls (decision 4 in
[capability-contract.md](capability-contract.md)).

This record decides that, and nothing is built in this issue.

## What the robot does today

Kept as the baseline, so each decision below says what is the same and what differs.

| Question | Robot (`robot` actor), today |
|---|---|
| Who edits | A FakePlayer with the owner's UUID (`RobotManager.java:1359`), so claim mods, spawn protection, the world border and Allow, Deny and Border blocks (#481, `BuildArea`) see the owner |
| Game mode | Follows the owner: spectator builds nothing, adventure may use blocks but not build |
| Materials | The robot's inventory, unless free items (owner in creative, game rule `halisoncode:free_items`, or the node `halisoncode.free_items`). Otherwise `NO_ITEMS` |
| Blocks in the way | Broken; the drops go into the robot |
| Where | Within 32 blocks of the robot on each axis (`OUT_OF_RANGE`), loaded chunks only (`UNLOADED`), the robot's dimension |
| How much | At most 32768 blocks per call (`RobotCommand.java:141`); at most `buildBlocksPerTick` (256) changes per tick, shared by every robot |
| When rights change | Each block goes through the FakePlayer, so a block that is no longer allowed is refused when its turn comes |
| Player leaves | All the player's robots stop (`ServerRelay.java:96`) |
| Undo | None. What is built stays |

## Decision 1: the `player` actor builds through a FakePlayer of its own

A `world` call acts as the `player` actor (capability contract, decision 4). Its edits run through a FakePlayer that
carries the player's UUID, placed at the block it changes, the same way the robot's do. It is not the player's own
entity, so the player's hand, cooldowns and position do not change.

Why: claim and protection mods, spawn protection, the world border and Allow, Deny and Border blocks then see the
same person, by the same code path that is already tested for robots. Writing blocks straight with `Level.setBlock`
would skip all of them, which is the "bypass server policy" #366 rules out.

## Decision 2: game mode and materials

| Player's game mode | `world` calls |
|---|---|
| Creative | Allowed. No items are used |
| Survival, with free items (game rule or node) | Allowed. No items are used |
| Survival, without free items | Refused: `NO_ITEMS` with "building without a robot needs free items; use your robot, or ask an operator about halisoncode:free_items" |
| Adventure | Refused: `NO_PERMISSION`, as for a robot |
| Spectator | Refused: `NO_PERMISSION`, as for a robot |

Blocks that a `world` call removes or replaces leave no drops, as `/fill` does.

Why: in survival, gathering materials is the robot's job, and that is the challenge Kintro offers. Taking blocks from
the player's own inventory would make a second, half-finished survival builder. A server that wants survival players
to build freely already has the free items switch. This can be widened later without breaking any program.

## Decision 3: where

- Only in the player's own dimension, and only in loaded chunks (`UNLOADED` otherwise).
- Within 32 blocks of the player on each axis, measured from the block the player stands on when the call starts
  (`OUT_OF_RANGE` otherwise). The same number as the robot's rule, with the player as the anchor.
- `clone` (#512) checks both the source box and the target box.

Why: a player watches what they build, and the 32-block rule keeps a program from reaching into someone else's base
far away. MakeCode in Bedrock allows any loaded position; a server that wants that can be served later by a game rule,
not by a wider default.

## Decision 4: how much and when

- At most 32768 blocks per call, as for the robot. A larger box is refused before anything changes.
- The edits run over ticks in a queue of the player's own, at most `buildBlocksPerTick` changes per tick, shared with
  the robots. So a big build cannot freeze the server, and a program's calls happen in order.
- The call answers when its last block is done, like `blocks.fill` today.

This needs a new route in decision 5 of the capability contract: `player queue`. It is added there when the first
`world` call is built.

## Decision 5: when something changes during a build

| Event | What happens |
|---|---|
| The player loses the `world` level (game rule, node or builder tag), or the game rule becomes `off` | The build stops at the next tick with `NO_PERMISSION`. Blocks already changed stay |
| The player changes to adventure or spectator, or loses free items in survival | The same: stops with `NO_PERMISSION` or `NO_ITEMS` |
| A block is protected (claim, spawn protection, Deny or Border) | That block is skipped and counted; the call answers with how many were refused, as the robot's fill does |
| A chunk in the box unloads | The build stops with `UNLOADED` |
| The player leaves, or stops the program | The build stops. Blocks already changed stay |

There is no undo. Neither the robot nor `/fill` has one, and an undo would have to store every block it replaced.

Why: checking the level and game mode once per tick is cheap, and it means taking a right away works within a tick,
which is what a teacher expects.

## Decision 6: today's calls do not change

`blocks.fill`, `blocks.place`, the shapes and today's builder calls keep acting through the robot, with the robot's
inventory and the robot's 32-block rule. Saved programs give the same result on every server. The robot-free calls
are new op strings from #511 and #512, and the editor shows them in their own group, so a player can tell which
calls need a robot.

## Test matrix (for the implementation, on Fabric and NeoForge)

| Case | Expected |
|---|---|
| Creative player, `world` allowed, box inside range | Built, no items used |
| Survival without free items | `NO_ITEMS`, nothing changed |
| Survival with the free items game rule | Built, no items used, no drops |
| Adventure, spectator | `NO_PERMISSION`, nothing changed |
| `world_calls` set to `ops`, plain player | `NO_PERMISSION` with the level in the message |
| Box 33 blocks from the player | `OUT_OF_RANGE`, nothing changed |
| Box over 32768 blocks | `OUT_OF_RANGE`, nothing changed |
| Part of the box under a Deny block, protect_world on | Those blocks refused and counted, the rest built |
| Spawn protection, player without op | Blocks in the spawn area refused |
| Rule changed to `off` during a large build | Stops with `NO_PERMISSION` at the next tick |
| Player disconnects during a build | Stops, no error in the server log |
| Two players building at once | Both finish; together at most `buildBlocksPerTick` changes per tick |
| `blocks.fill` with a robot, same server | Unchanged: robot inventory and robot range |

## Decided

The owner approved decisions 1 to 6 as written on 2026-12-02. #511 and #512 can start; the first `world` call adds
the `player queue` route to the capability contract and the test matrix above to the GameTests.

## Built

#512 built `blocks.replace`, `clone`, `cloneFiltered` and `print` on these rules (`WorldBuilds`), with the route
"player build queue" in decision 5 of the capability contract. Three details the decisions left open:

- Liquids are not placed or broken by hand in the game, so a world call sets or clears water and lava after the
  spawn protection, world border and Allow and Deny checks, without the claim mods' break and place events.
- Clone copies block states (facing, half, and so on), never the contents of chests and other block entities: that
  would copy items. A block with no item form (fire, a portal) is not placed and is counted as not changed.
- The GameTests `worldCallsBuildWithoutARobot`, `worldCallsFollowGameModeAndLevel` and
  `worldCallsKeepToRangeAndProtection` cover the matrix rows for creative, survival with and without free items,
  adventure, the level, range, volume, a Deny block and a level taken away during a call.
  `twoPlayersBuildingShareTheBudget`, `worldBuildStopsWhenThePlayerLeaves` and `worldCallsKeepToSpawnProtection`
  (#391) cover two players at once, a disconnect during a build and spawn protection.
- On NeoForge, `world_calls_build_without_a_robot` (#366) builds in creative without a robot, has one block refused
  by a claim mod that sees the player's UUID, and refuses an adventure player. The other rows run the same shared code.
- An unloaded chunk cannot be reached at the start of a call, since the box must be within 32 blocks of the player;
  `WorldBuilds` stops a build with `UNLOADED` if a chunk unloads during it. No GameTest unloads a chunk mid-build.
