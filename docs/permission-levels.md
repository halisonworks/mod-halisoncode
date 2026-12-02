# Permission levels for program calls

Issue #507, part of #506. Status: proposed, waiting for the owner's decision. Date: 2026-12-02. Base: `develop` at
`a8e95de` (after release 0.1.0).

## Why

Every call a program makes today acts through the player's robot (`robot` actor) or concerns the player themselves
(`player` actor), and follows the owner's rights: building rights, Allow, Deny and Border blocks, claims and spawn
protection (see [capability-contract.md](capability-contract.md), decision 4). The MakeCode for Minecraft calls that are
still missing (the table in #506) also reach things no robot touches: blocks far from any robot (`blocks`, `builder`),
other entities (`mobs`) and the game's own settings (`gameplay`, `execute`). Before any of them is built, the server
needs a way to decide who may use them.

## Decision 1: six levels

Every call belongs to exactly one level. A call that only reads or computes belongs to no level and is always allowed.

| Level | What its calls do | Permission node | Without a permission mod |
|---|---|---|---|
| robot | What Kintro does today, through its queue and its FakePlayer | `halisoncode.robot` (exists) | everyone |
| player | Messages, titles and events for the player who runs the program, and nobody else | `halisoncode.player` | everyone |
| world | Change blocks without a robot: `blocks.replace`, `clone`, `print`, the builder | `halisoncode.world` | game rule `halisoncode:world_calls`, default `builders` |
| entities | Spawn, change or remove other entities: the `mobs` namespace | `halisoncode.entities` | game rule `halisoncode:entity_calls`, default `ops` |
| game | Time, weather, game mode, game rules, experience | `halisoncode.game` | game rule `halisoncode:game_calls`, default `ops` |
| commands | Run a Minecraft command: `player.execute`, `mobs.execute`, `mobs.executeDetect` | `halisoncode.commands` | game rule `halisoncode:command_calls`, default `ops` |

The existing nodes `halisoncode.build`, `halisoncode.free_items`, `halisoncode.teleport` and `halisoncode.builder` stay as
they are. They narrow what a level allows; they never widen it.

## Decision 2: one game rule per new level, no extra config entry

The four new game rules take `everybody`, `builders`, `ops` or `off`. `builders` means ops and players given
`/halisoncode builder add`, the same group as the existing building rights. This matches `halisoncode:robot_camera`,
which ops already change in game with `/gamerule`.

The issue proposed a setting in `config/halisoncode-server.json` as well. This record leaves it out: two places for the
same switch would disagree, and a teacher changes a game rule in game without restarting the server. The config file
keeps holding limits (issue #52).

`robot` and `player` get no game rule. `halisoncode:enabled` already switches the whole mod off, and a permission mod can
take either level from a single player.

## Decision 3: per player through what exists

The issue proposed a command that gives one player one level. This record proposes none for now:

- A permission mod (LuckPerms) already gives or takes each node per player.
- Without one, `/halisoncode builder add <player>` puts a player in the `builders` group, which is what a teacher needs
  for `world` in a class. Classroom roles beyond that are #508.

If #508 shows that a teacher needs more without a permission mod, a command comes there.

## Decision 4: who counts as an op

`ops` means command permission level 2 (`McCompat.isGamemaster`), as for `/gamerule`. In singleplayer with cheats on the
host has it, so the host can use every level. With cheats off the host has `robot`, `player` and whatever the game rules
give `everybody`, as for vanilla commands.

## Decision 5: a refused call

A refused call ends with `Result.Code.NO_PERMISSION` in the robot log, as `player.teleport` does today. The text names
the level and what to do: "mobs.spawn needs the level entities: ask an operator, or see /gamerule
halisoncode:entity_calls". The program stops as for every other error. Nothing is sent to the chat.

## Decision 6: where each missing call goes

| Calls | Issue | Level |
|---|---|---|
| `agent.teleport`, `agent.teleportToPlayer` | #23 | robot (the owner range of #200 still applies) |
| `agent.till`, `attack`, `collect`, `getItemDetail` | #509 | robot |
| `player.onItemInteracted`, `onTravelled`, `onArrowShot`, `onTeleported`, `onTellCommand` | #392, #513 | player |
| `player.tell` | #513 | player (to other players only when they are named; chat limits apply) |
| `player.runChatCommandWithArguments` | #513 | none (like `runChatCommand`, it runs the program's own chat handlers in the editor and sends nothing to the game) |
| `blocks.onBlockPlaced` | #392 | player |
| `blocks.testForBlock` | #512 | none (reads a loaded block) |
| `blocks.blockById`, `blockByName`, `blockWithData`, `repeater`, `comparator`, `lever` | #512 | none (computes a value) |
| `blocks.print`, `replace`, `clone`, `cloneFiltered` | #512 | world |
| `builder.*` | #511 | world |
| `positions.groundPosition`, `posCamera` | #510 | none |
| `mobs.*` except `execute` and `executeDetect` | #515 | entities |
| `gameplay.time`, `timeQuery` | #514 | none |
| `gameplay.title` for the player who runs the program | #514 | player |
| `gameplay.title` for other players, `setGameMode`, `timeSet`, `timeAdd`, `setWeather`, `toggleDownfall`, `xp`, `setGameRule` | #514 | game |
| `player.execute`, `mobs.execute`, `mobs.executeDetect` | #516 | commands |

`world` calls act as the `player` actor and follow the protection rules that #367 writes down for building without a
robot. No `world` call is registered before #367 is decided.

## Done when

- The owner has decided this record (status changed to decided, with the date).
- The nodes, game rules and refusals are built, with GameTests on both loaders for each level at each game rule value.
- `docs/server-admin.md` and `docs/commands.md` describe the levels and game rules.

## Open questions for the owner

1. Game rules only, or also the config file as the issue proposed (decision 2)?
2. No per-level command for now, `builder add` and permission mods instead (decision 3)?
3. Defaults: `world` for builders, `entities`, `game` and `commands` for ops. Should `commands` be `off` by default
   instead, since it can do anything an op can?
