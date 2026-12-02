/// <reference path="../libs/core/enums.d.ts"/>
/// <reference path="../libs/core/blocks.d.ts"/>

namespace pxsim {
    // Position kinds, the same numbers as halisoncode.robot.Positions.
    const WORLD = 0, RELATIVE = 1, LOCAL = 2;

    /**
     * A block position: in the world, relative to you (~), or local to your facing (^).
     */
    //% blockNamespace=positions
    export class Position {
        constructor(public x: number, public y: number, public z: number, public kind = WORLD) {
        }

        /**
         * One coordinate of the position.
         * For example: use the y value of agent position in say to tell how deep down the robot is digging.
         * @param axis which coordinate, eg: Axis.X
         */
        //% blockId=position_get_value block="%position=agent_get_position|%axis value"
        //% blockNamespace=positions weight=80
        getValue(axis: Axis): number {
            return axis === Axis.Y ? this.y : axis === Axis.Z ? this.z : this.x;
        }

        /**
         * The same place in world coordinates. The game works out positions relative to you from where you stand and face now.
         * For example: turn ~0 ~0 ~5 into world coordinates with to world, so the spot stays the same even after you walk away.
         */
        //% blockId=position_to_world block="%position=positions_pos|to world"
        //% blockNamespace=positions weight=79
        async toWorldAsync(): Promise<Position> {
            if (this.kind === WORLD) return this;
            const [x, y, z] = await agent.call("positions.toWorld", [this.kind, this.x, this.y, this.z]);
            return new Position(x, y, z);
        }

        /**
         * Add the coordinates of another position. The result is the same kind as this one.
         * For example: add world 0 5 0 to agent position with + to get the spot 5 blocks above the robot.
         * @param other what to add
         */
        //% blockId=position_add block="%position=positions_pos|+ %other=positions_pos"
        //% blockNamespace=positions weight=78
        add(other: Position): Position {
            return new Position(this.x + other.x, this.y + other.y, this.z + other.z, this.kind);
        }

        /**
         * True if both positions are the same kind with the same coordinates.
         * For example: use = in an if to check whether agent position is the same as your chest's position before the robot unloads.
         * @param other the position to compare with
         */
        //% blockId=position_equals block="%position=positions_pos|= %other=positions_pos"
        //% blockNamespace=positions weight=77
        equals(other: Position): boolean {
            return !!other && this.kind === other.kind && this.x === other.x && this.y === other.y && this.z === other.z;
        }

        /**
         * The position as text, written as in commands: "1 2 3", "~1 ~2 ~3" or "^1 ^2 ^3".
         * For example: put agent position as text in say to read the robot's coordinates in the chat, like "10 64 -3".
         */
        //% blockId=position_to_string block="%position=positions_pos|as text"
        //% blockNamespace=positions weight=76
        toString(): string {
            const p = this.kind === RELATIVE ? "~" : this.kind === LOCAL ? "^" : "";
            return `${p}${this.x} ${p}${this.y} ${p}${this.z}`;
        }

        /**
         * How far it is to another position in a straight line, in blocks, with decimals: from world 0 64 0 to world
         * 3 68 0 is 5. Two positions of different kinds are first turned into world positions, as to world does.
         * For example: use agent position distance to your house in an if to call the robot back when it is more than 20 blocks away.
         * @param other the position to measure to
         */
        //% blockId=position_distance_to block="%position=positions_pos|distance to %other=positions_pos"
        //% blockNamespace=positions weight=75
        async distanceToAsync(other: Position): Promise<number> {
            // Same kind: the difference does not depend on where you stand or face, so no need to ask the game.
            const a = this.kind === other.kind ? this : await this.toWorldAsync();
            const b = this.kind === other.kind ? other : await other.toWorldAsync();
            const dx = a.x - b.x, dy = a.y - b.y, dz = a.z - b.z;
            return Math.sqrt(dx * dx + dy * dy + dz * dz);
        }

        /**
         * Subtract the coordinates of another position: how far you go from the other one to this one. The result is
         * the same kind as this one, and like + it does not turn other kinds into world positions.
         * For example: take your house's position - agent position to see how many blocks the robot still has to go in x, y and z.
         * @param other what to subtract
         */
        //% blockId=position_subtract block="%position=positions_pos|- %other=positions_pos"
        //% blockNamespace=positions weight=74
        subtract(other: Position): Position {
            return new Position(this.x - other.x, this.y - other.y, this.z - other.z, this.kind);
        }

        /**
         * Multiply every coordinate by a number, rounded to whole blocks (half away from zero). The same kind as this one.
         * For example: use ~1 ~0 ~0 times 4 to get the spot 4 blocks away in the same direction, for a fence post every fourth block.
         * @param factor how many times, eg: 2
         */
        //% blockId=position_scale block="%position=positions_pos|times %factor"
        //% blockNamespace=positions weight=73
        scale(factor: number): Position {
            // The game takes whole block coordinates only; rounding the size keeps -p.scale(f) equal to p.scale(-f).
            const r = (v: number) => v * factor < 0 ? -Math.round(-v * factor) : Math.round(v * factor);
            return new Position(r(this.x), r(this.y), r(this.z), this.kind);
        }
    }
}

namespace pxsim.positions {
    /**
     * A position relative to your feet, with world axes (x east, y up, z south). The same as pos(x, y, z).
     */
    //% blockHidden=true
    export function create(x: number, y: number, z: number): Position {
        return new Position(x, y, z, 1);
    }

    /**
     * A position that turns with you: x to your left, y up, z forward. The same as posLocal(x, y, z).
     */
    //% blockHidden=true
    export function createLocal(x: number, y: number, z: number): Position {
        return new Position(x, y, z, 2);
    }

    /**
     * A fixed position in the world. The same as world(x, y, z).
     */
    //% blockHidden=true
    export function createWorld(x: number, y: number, z: number): Position {
        return new Position(x, y, z, 0);
    }

    /**
     * The ground under a position: the air block above the first solid block or liquid below it. If the position is
     * inside a solid block, the search starts at the next air block under it. Answers a world position.
     * For example: use agent move to with ground position under a spot high in the air, so the robot lands on the grass instead.
     * @param position where to start looking down, eg: pos(0, 0, 0)
     */
    //% blockId=positions_ground_position block="ground position under %position=positions_pos"
    //% weight=61
    export async function groundPositionAsync(position: Position): Promise<Position> {
        const p = await position.toWorldAsync();
        const [x, y, z] = await agent.call("positions.groundPosition", [p.x, p.y, p.z]);
        return new Position(x, y, z);
    }

    /**
     * A random block position in the box between two corners, the same kind as the first corner.
     * For example: plant flowers in random spots by using pick random position from one corner of your garden to the other in agent teleport.
     * @param from one corner
     * @param to the opposite corner
     */
    //% blockId=positions_random block="pick random position|from %from=positions_pos|to %to=positions_pos"
    //% weight=60
    export function random(from: Position, to: Position): Position {
        const r = (a: number, b: number) => Math.min(a, b) + Math.floor(Math.random() * (Math.abs(a - b) + 1));
        return new Position(r(from.x, to.x), r(from.y, to.y), r(from.z, to.z), from.kind);
    }

    // The distance of each position in the list from `from`, measured as distanceTo does. A list from the program is a
    // RefCollection in the simulator; no list (findBounds answers null) counts as empty.
    async function distances(list: Position[], from: Position): Promise<{ p: Position, d: number }[]> {
        const all: Position[] = list ? (list as any as RefCollection).toArray() : [];
        // Mixed kinds: turn `from` into a world position once instead of once for every position in the list.
        const f = all.some(p => p.kind !== from.kind) ? await from.toWorldAsync() : from;
        const res: { p: Position, d: number }[] = [];
        for (let i = 0; i < all.length; i++) res.push({ p: all[i], d: await f.distanceToAsync(all[i]) });
        return res;
    }

    /**
     * A new list with the same positions, nearest to a position first (straight line, as distance to measures it).
     * Positions just as far away keep their order. The list itself does not change; no list gives an empty list.
     * For example: sort your list of chest positions by distance from agent position, so the robot visits the nearest chest first.
     * @param list the positions to sort
     * @param from where to measure from
     */
    //% blockId=positions_sort_by_distance block="sort %list=variables_get(list)|by distance from %from=positions_pos"
    //% weight=59
    export async function sortByDistanceAsync(list: Position[], from: Position): Promise<Position[]> {
        const sorted = (await distances(list, from)).sort((a, b) => a.d - b.d).map(e => e.p);
        return RefCollection.fromAny(sorted, false) as any;
    }

    /**
     * The position in the list nearest to a position (straight line, as distance to measures it), the first one if
     * two are just as near, or null when the list is empty.
     * For example: use nearest in your list of torch spots to agent position in agent move to, so the robot walks to the closest one.
     * @param list the positions to look through
     * @param from where to measure from
     */
    //% blockId=positions_nearest block="nearest in %list=variables_get(list)|to %from=positions_pos"
    //% weight=58
    export async function nearestAsync(list: Position[], from: Position): Promise<Position> {
        const all = await distances(list, from);
        let best = all[0];
        for (let i = 1; i < all.length; i++) if (all[i].d < best.d) best = all[i];
        return best ? best.p : null;
    }
}

namespace pxsim.agent {
    /**
     * Move the robot in a direction
     * For example: build a bridge by using agent move forward by 1 together with agent place down 10 times.
     * @param direction which way to move, eg: SixDirection.Forward
     * @param steps how many blocks, eg: 1
     */
    //% blockId=agent_move block="agent move %direction|by %steps"
    //% steps.min=1 steps.max=64
    //% group="Movement" weight=100
    export async function moveAsync(direction: SixDirection, steps: number): Promise<void> {
        const b = board(), r = b.robot;
        const res = await b.relay.command("agent.move", [direction, steps], r);
        b.log(`${who(r)}move ${direction} ${steps}: ${res.value ? "done" : "blocked"}`);
    }

    /**
     * Turn the robot left or right
     * For example: make the robot walk around a square house: move forward 5, then agent turn right, and repeat 4 times.
     * @param direction which way to turn, eg: TurnDirection.Left
     */
    //% blockId=agent_turn block="agent turn %direction"
    //% group="Movement" weight=99
    export async function turnAsync(direction: TurnDirection): Promise<void> {
        const b = board(), r = b.robot;
        await b.relay.command("agent.turn", [direction], r);
        b.log(`${who(r)}turn ${direction}: done`);
    }

    /**
     * Walk or fly to a position by itself, around walls and through wooden doors. With gravity the robot walks: it
     * climbs 1-block steps and falls down. When the position is a solid block (a log from find nearest), the robot
     * stops next to it and turns to face it if it can. True when it got there, false when there is no way (or none
     * within the search limit). Relative positions are worked out from where you stand now.
     * For example: use agent find nearest logs in agent move to, and the robot walks over to the tree and faces the trunk.
     * @param position where to go, eg: pos(0, 0, 5)
     */
    //% blockId=agent_move_to block="agent move to %position=positions_pos"
    //% group="Movement" weight=97
    export async function moveToAsync(position: Position): Promise<boolean> {
        if (!position) return false;
        const r = board().robot; // before the first await, see Robot.on
        const p = await position.toWorldAsync();
        return call("agent.moveTo", [p.x, p.y, p.z], r);
    }

    /**
     * Move the robot to your block at once, without walking. Only in the same dimension as you.
     * For example: the robot is stuck in a cave far away: agent teleport to player brings it right back to where you stand.
     */
    //% blockId=agent_teleport_to_player block="agent teleport to player"
    //% group="Movement" weight=95
    export function teleportToPlayerAsync(): Promise<void> {
        return call("agent.teleportToPlayer", []);
    }

    /**
     * Move the robot to a position at once, without walking, and turn it to a compass direction. The block must be
     * free and in a loaded chunk in the robot's dimension. Relative positions are worked out from where you stand now.
     * For example: start every build in the same place by using agent teleport to the corner of your plot, facing north.
     * @param position where to go, eg: pos(0, 0, 5)
     * @param facing which way to face, eg: CompassDirection.North
     */
    //% blockId=agent_teleport block="agent teleport to %position=positions_pos|facing %facing"
    //% group="Movement" weight=94
    export async function teleportAsync(position: Position, facing: CompassDirection): Promise<void> {
        if (!position) return;
        const r = board().robot; // before the first await, see Robot.on
        const p = await position.toWorldAsync();
        return call("agent.teleport", [p.x, p.y, p.z, facing], r);
    }

    /**
     * Remember where the robot stands now as its home. The home is saved with the robot, also over a restart.
     * For example: stand the robot next to your storage chest and use agent set home, so it knows where to bring its loot.
     */
    //% blockId=agent_set_home block="agent set home"
    //% group="Movement" weight=96
    export function setHomeAsync(): Promise<void> {
        return call("agent.setHome", []);
    }

    /**
     * Walk or fly home by itself, the same way as move to. True when it got there, false when there is no home, the
     * home is in another dimension, or there is no way (or none within the search limit).
     * For example: after mining, use agent go home in an if and say "Back home!" when the robot made it.
     */
    //% blockId=agent_go_home block="agent go home"
    //% group="Movement" weight=95
    export function goHomeAsync(): Promise<boolean> {
        return call("agent.goHome", []);
    }

    /**
     * Walk or fly to another of your robots, the same way as move to, and stop on a free block next to it, facing it.
     * True when it got there, false when there is no way, no free block next to it, or it moved away meanwhile. The
     * other robot must be loaded and in the same dimension, and close enough for the search. robots.get("") is agent.
     * For example: send the robot to robot Miner with agent go to, so it stops next to Miner and can help it.
     * @param robot which of your robots to go to
     */
    //% blockId=agent_go_to_robot block="agent go to %robot=robots_get"
    //% group="Movement" weight=95
    export function goToRobotAsync(robot: Robot): Promise<boolean> {
        if (!robot) return Promise.resolve(false);
        return call("agent.goToRobot", [robot.name]);
    }

    /**
     * Walk along a path of one kind of block (dirt path, gravel, planks, ...) until it ends or splits. Without a block
     * the robot follows the block it stands on. With a block, a robot next to the path steps onto it; one that is not
     * on the path or next to it answers end and says "I am not on the path". It goes forward if it can, else the only way the path goes, one step
     * up or down too, and through wooden doors and gates. At a junction it stops on the junction block, still facing
     * the way it came: turn and follow the path again. Answers why it stopped: end, junction, blocked, or limit after
     * 256 blocks. On a path that goes round in a ring, it stops when it is back where it started (end).
     * Keep left (or right) to solve a maze: at every junction the robot takes the left-most (right-most) way, and at
     * a dead end with a wall in front it turns round and walks back. It stops where the path ends without a wall (the
     * way out), back where it started, or at the limit: follow the path again to go on.
     * For example: lay a gravel path to your farm and use agent follow path of gravel, so the robot walks there until the path ends.
     * @param block the path block, eg: Block.Gravel
     * @param side the side to keep to, eg: TurnDirection.Left
     */
    //% blockId=agent_follow_path block="agent follow path||of %block|keep %side"
    //% expandableArgumentMode="enabled"
    //% group="Movement" weight=94
    export function followPathAsync(block?: Block, side?: TurnDirection): Promise<PathStop> {
        return call("agent.followPath", [block || 0, side || 0]);
    }

    // Every function below sends the op and args exactly as halisoncode.net.Protocol and RobotCommand.parse decode them.

    /**
     * Sends one command, logs the result and returns the server's value. Also used by Position.toWorld. The robot is
     * the board's current one when call starts; a function that awaits before its command passes the robot it read.
     */
    export async function call(op: string, args: any[], robot = board().robot): Promise<any> {
        const b = board();
        const line = `${who(robot)}${op.replace(/^agent\./, "")} ${args.join(" ")}: `;
        // A refused command (issue #218) goes to the log with its error, then on into the program.
        const res = await b.relay.command(op, args, robot).catch((e: any) => {
            b.log(line + e.text);
            throw e;
        });
        b.log(line + (res.value === undefined ? "done" : res.value));
        // Why the robot did less than asked (no blocks left, not on the path): the robot says it in the game too.
        if (res.message) b.log(`${who(robot)}${robotText(res)}`);
        return res.value;
    }

    // "Miner: " before a named robot's lines in the log; the default robot's lines are as they always were.
    function who(robot: string): string {
        return robot ? `${robot}: ` : "";
    }

    /**
     * Place the block or item in the selected slot.
     * For example: light up a tunnel by having the robot place a torch from its selected slot with agent place left every 5 steps.
     * @param direction where to place, eg: SixDirection.Forward
     */
    //% blockId=agent_place block="agent place %direction"
    //% group="Building" weight=90
    // A statement as in MakeCode, so pasted `agent.place(...)` lines stay blocks; the server's true/false goes to the log.
    // shortcut: no way to read the result in a program, add a separate boolean block if players ask for one.
    export async function placeAsync(direction: SixDirection): Promise<void> {
        await call("agent.place", [direction]);
    }

    /**
     * Break the block next to the robot; the drops go into its inventory.
     * For example: dig a tunnel by repeating agent destroy forward and agent move forward 10 times.
     * @param direction which block to break, eg: SixDirection.Forward
     */
    //% blockId=agent_destroy block="agent destroy %direction"
    //% group="Building" weight=89
    export async function destroyAsync(direction: SixDirection): Promise<void> {
        await call("agent.destroy", [direction]);
    }

    /**
     * Use the block next to the robot like a right-click with an empty hand: open or close a wooden door, trapdoor or
     * fence gate, press a button, flip a lever. Iron doors need redstone. Other blocks are left alone.
     * For example: when the robot reaches your wooden door, agent interact forward opens it so the robot can walk inside.
     * @param direction which block to use, eg: SixDirection.Forward
     */
    //% blockId=agent_interact block="agent interact %direction"
    //% group="Building" weight=87
    // A statement as in MakeCode; the server's true/false (did the block react) goes to the log, agent.isOpen reads doors.
    export async function interactAsync(direction: SixDirection): Promise<void> {
        await call("agent.interact", [direction]);
    }

    /**
     * Turn a robot assist on or off. Place on move puts the selected block in each spot the robot leaves.
     * For example: turn agent assist place on move on with planks selected, and the robot leaves a floor of planks wherever it walks.
     * @param assist which assist, eg: AgentAssist.PlaceOnMove
     * @param on true to turn it on, eg: true
     */
    //% blockId=agent_set_assist block="agent assist %assist|%on"
    //% group="Building" weight=88
    export function setAssistAsync(assist: AgentAssist, on: boolean): Promise<void> {
        return call("agent.setAssist", [assist, on]);
    }

    /**
     * Turn gravity on or off. With gravity the robot falls after a sideways step and climbs 1-block bumps.
     * For example: turn agent gravity on before a walk over hills, so the robot climbs small bumps and falls down instead of flying.
     * @param on true to turn it on, eg: true
     */
    //% blockId=agent_set_gravity block="agent gravity %on"
    //% group="Movement" weight=98
    export function setGravityAsync(on: boolean): Promise<void> {
        return call("agent.setGravity", [on]);
    }

    /**
     * Check what is next to the robot. Block: true if the block would stop a move.
     * For example: use agent detect block forward in an if, so the robot only destroys forward when something is in the way.
     * @param kind what to look for, eg: AgentDetection.Block
     * @param direction where to look, eg: SixDirection.Forward
     */
    //% blockId=agent_detect block="agent detect %kind|%direction"
    //% group="Inspecting" weight=80
    export function detectAsync(kind: AgentDetection, direction: SixDirection): Promise<boolean> {
        return call("agent.detect", [kind, direction]);
    }

    /**
     * True if a hostile mob, an animal, a player or a dropped item is in the block next to the robot.
     * For example: use agent detect hostile mob forward in an if, so the robot stops and warns you when a zombie is right in front.
     * @param kind what to look for, eg: EntityKind.Mob
     * @param direction where to look, eg: SixDirection.Forward
     */
    //% blockId=agent_detect_entity block="agent detect %kind|%direction"
    //% group="Inspecting" weight=80
    export function detectEntityAsync(kind: EntityKind, direction: SixDirection): Promise<boolean> {
        return call("agent.detectEntity", [kind, direction]);
    }

    /**
     * How many hostile mobs, animals, players or dropped items are in the cube of that radius around the robot.
     * For example: use agent count nearby animal within 10 in say to tell how many cows and sheep are around your farm.
     * @param kind what to count, eg: EntityKind.Animal
     * @param radius how far to look, 1 to 8, eg: 4
     */
    //% blockId=agent_count_nearby block="agent count nearby %kind|within %radius"
    //% radius.min=1 radius.max=8
    //% group="Inspecting" weight=79
    export function countNearbyAsync(kind: EntityKind, radius: number): Promise<number> {
        return call("agent.countNearby", [kind, radius]);
    }

    /**
     * True if the door, trapdoor or fence gate next to the robot is open. False for blocks that cannot open.
     * For example: use agent is open forward in an if, and let the robot close the door with agent interact if it was left open.
     * @param direction where to look, eg: SixDirection.Forward
     */
    //% blockId=agent_is_open block="agent is open %direction"
    //% group="Inspecting" weight=79
    export function isOpenAsync(direction: SixDirection): Promise<boolean> {
        return call("agent.isOpen", [direction]);
    }

    /**
     * Redstone signal strength of the block next to the robot, 0 to 15, as F3 shows it: what redstone dust, a lever or
     * a redstone block gives out, or how strongly another block is powered.
     * For example: use agent redstone power down in say to check how strong the signal is in the redstone dust under the robot.
     * @param direction where to look, eg: SixDirection.Forward
     */
    //% blockId=agent_redstone_power block="agent redstone power %direction"
    //% group="Inspecting" weight=79
    export function redstonePowerAsync(direction: SixDirection): Promise<number> {
        return call("agent.redstonePower", [direction]);
    }

    /**
     * Run code when your robot gets a redstone signal: when the block it stands in goes from no signal to a signal,
     * for example from a lever, a button or a redstone block next to it. Only your default robot, while it is loaded.
     * For example: put a lever next to the robot and your digging blocks in on agent redstone powered, so the robot starts digging when you flip it.
     * @param handler the code to run
     */
    //% blockId=agent_on_redstone_powered block="on agent redstone powered"
    //% group="Inspecting" weight=78
    export function onRedstonePowered(handler: () => void): void {
        board().onRedstonePowered(handler as any as RefAction);
    }

    /**
     * Where the robot is: its block position in the world.
     * For example: use agent position in say to tell your friend where the robot is, or save it in a variable to come back later.
     */
    //% blockId=agent_get_position block="agent position"
    //% group="Inspecting" weight=78
    export async function getPositionAsync(): Promise<Position> {
        const [x, y, z] = await call("agent.getPosition", []);
        return new Position(x, y, z);
    }

    /**
     * Which way the robot faces, in degrees: south 0, west 90, north -180, east -90.
     * For example: use agent orientation in an if to check if it is 0, so you know the robot faces south before it builds.
     */
    //% blockId=agent_get_orientation block="agent orientation"
    //% group="Inspecting" weight=77
    export function getOrientationAsync(): Promise<number> {
        return call("agent.getOrientation", []);
    }

    /**
     * Where the nearest block of this kind is, counted in block steps from the robot, or null if there is none
     * within the radius (in loaded chunks).
     * For example: use agent find nearest diamond ore within 20 in agent move to, so the robot walks over to the diamonds.
     * @param block the block to look for, eg: Block.OakLog
     * @param radius how far to look, 1 to 32, eg: 16
     */
    //% blockId=agent_find_nearest block="agent find nearest %block|within %radius"
    //% radius.min=1 radius.max=32
    //% group="Inspecting" weight=76
    export async function findNearestAsync(block: Block, radius: number): Promise<Position> {
        return found(await call("agent.findNearest", [block, radius]));
    }

    /**
     * Where the nearest block of a category (all logs, all leaves, all ores, ...) is, or null if there is none
     * within the radius (in loaded chunks).
     * For example: use agent find nearest logs within 15 in agent move to, so the robot walks to the closest tree of any kind.
     * @param category what to look for, eg: BlockCategory.Logs
     * @param radius how far to look, 1 to 32, eg: 16
     */
    //% blockId=agent_find_nearest_category block="agent find nearest %category|within %radius"
    //% radius.min=1 radius.max=32
    //% group="Inspecting" weight=75
    export async function findNearestCategoryAsync(category: BlockCategory, radius: number): Promise<Position> {
        return found(await call("agent.findNearestCategory", [category, radius]));
    }

    // Sensors (issues #159 and #161): what is around the robot. Invisible players and spectators are never found.

    /**
     * Where the hostile mobs, animals, players or dropped items in the cube of that radius around the robot are,
     * nearest first: a list of their block positions in the world, empty when there is none. At most the 64 nearest.
     * For example: save agent radar hostile mob within 16 in a list and use its length in say to warn how many monsters are near.
     * @param kind what to look for, eg: EntityKind.Mob
     * @param radius how far to look, 1 to 16, eg: 8
     */
    //% blockId=agent_radar block="agent radar %kind|within %radius"
    //% radius.min=1 radius.max=16
    //% group="Sensors" weight=62
    export async function radarAsync(kind: EntityKind, radius: number): Promise<Position[]> {
        const v: number[] = await call("agent.radar", [kind, radius]);
        const found: Position[] = [];
        for (let i = 0; i + 2 < v.length; i += 3) found.push(new Position(v[i], v[i + 1], v[i + 2]));
        // Not deep: a deep copy turns each Position into a plain record without its methods (toString, toWorld).
        return RefCollection.fromAny(found, false) as any;
    }

    /**
     * Where the nearest hostile mob, animal, player or dropped item in the cube of that radius around the robot is,
     * or null if there is none. The same as the first position from radar.
     * For example: use agent nearest item within 8 in agent move to, so the robot walks over to the nearest dropped item.
     * @param kind what to look for, eg: EntityKind.Player
     * @param radius how far to look, 1 to 16, eg: 8
     */
    //% blockId=agent_nearest_entity block="agent nearest %kind|within %radius"
    //% radius.min=1 radius.max=16
    //% group="Sensors" weight=61
    export async function nearestEntityAsync(kind: EntityKind, radius: number): Promise<Position> {
        const v: number[] = await call("agent.radar", [kind, radius]);
        return v.length ? new Position(v[0], v[1], v[2]) : null;
    }

    /**
     * Which liquid is in the block next to the robot: water (also a waterlogged block), lava or none.
     * For example: use agent detect liquid down in an if and check for lava, so the robot places cobblestone from its selected slot instead of falling in.
     * @param direction where to look, eg: SixDirection.Down
     */
    //% blockId=agent_detect_liquid block="agent detect liquid %direction"
    //% group="Sensors" weight=60
    export function detectLiquidAsync(direction: SixDirection): Promise<Liquid> {
        return call("agent.detectLiquid", [direction]);
    }

    /**
     * False if the block next to the robot is dangerous: lava in it or under it, a drop of more than 3 blocks under
     * it, or a hostile mob in it or next to it. A wall is safe: the robot cannot go there.
     * For example: use agent is safe forward in an if before agent move forward, so the robot never walks into lava or off a cliff.
     * @param direction where to look, eg: SixDirection.Forward
     */
    //% blockId=agent_is_safe block="agent is safe %direction"
    //% group="Sensors" weight=59
    export function isSafeAsync(direction: SixDirection): Promise<boolean> {
        return call("agent.isSafe", [direction]);
    }

    // World queries (issue #87): the robot's own block, nothing further away.

    /**
     * How light it is where the robot stands, 0 (dark) to 15 (full daylight or right next to a torch). Sky light is
     * lower at night and in rain. Hostile mobs can spawn on blocks with light 0.
     * For example: use agent light level in an if, and let the robot place a torch when it is below 8 in a cave.
     */
    //% blockId=agent_light_level block="agent light level"
    //% group="Sensors" weight=57
    export function lightLevelAsync(): Promise<number> {
        return call("agent.lightLevel", []);
    }

    /**
     * The biome where the robot stands, as its short id: "plains", "desert", "dark_forest". Biomes from other mods
     * keep their mod name: "mymod:crystal_cave".
     * For example: use agent biome in an if to check for "desert", so the robot builds a sandstone house there.
     */
    //% blockId=agent_biome block="agent biome"
    //% group="Sensors" weight=56
    export function biomeAsync(): Promise<string> {
        return call("agent.biome", []);
    }

    /**
     * The temperature of the biome where the robot stands. Biomes below 0.15 get snow instead of rain (snowy plains 0),
     * plains 0.8, desert 2.
     * For example: use agent temperature in an if to check if it is below 0.15, so the robot knows it will snow there.
     */
    //% blockId=agent_temperature block="agent temperature"
    //% group="Sensors" weight=55
    export function temperatureAsync(): Promise<number> {
        return call("agent.temperature", []);
    }

    // The server answers [x, y, z], or no value when nothing was found.
    function found(value: number[]): Position {
        return value ? new Position(value[0], value[1], value[2]) : null;
    }

    // Measuring (issues #126 to #132): the robot reads blocks in loaded chunks and does not move.

    /**
     * How many free blocks there are in a direction before the first block that would stop a move. Answers max when
     * nothing is in the way within max blocks.
     * For example: use agent measure free forward up to 20 in agent move forward by, so the robot walks right up to the wall.
     * @param direction where to measure, eg: SixDirection.Forward
     * @param max how far to look, 1 to 32, eg: 32
     */
    //% blockId=agent_measure block="agent measure free %direction|up to %max"
    //% max.min=1 max.max=32
    //% group="Measuring" weight=74
    export function measureAsync(direction: SixDirection, max: number): Promise<number> {
        return call("agent.measure", [direction, max]);
    }

    /**
     * How long a wall is. Counts the solid blocks in a row, starting with the block in direction and going along: for
     * the wall in front, along right gives its width and along up its height. 0 when there is no block there.
     * For example: use agent measure wall forward along up up to 30 in say to tell how tall the cliff in front of the robot is.
     * @param direction where the wall is, eg: SixDirection.Forward
     * @param along which way to count, eg: SixDirection.Right
     * @param max how far to count, 1 to 32, eg: 32
     */
    //% blockId=agent_measure_run block="agent measure wall %direction|along %along|up to %max"
    //% max.min=1 max.max=32
    //% group="Measuring" weight=73
    export function measureRunAsync(direction: SixDirection, along: SixDirection, max: number): Promise<number> {
        return call("agent.measureRun", [direction, along, max]);
    }

    /**
     * The free width across the robot along an axis, from the obstacle on one side to the obstacle on the other, at
     * the robot's height (the robot's own block counts): the width of a valley or corridor, or floor to ceiling with Y.
     * Answers max when one side is open.
     * For example: use agent measure gap Y up to 10 in say to tell how many blocks there are from the cave floor to the ceiling.
     * @param axis which way across, eg: Axis.X
     * @param max how far to look on each side, 1 to 32, eg: 32
     */
    //% blockId=agent_measure_gap block="agent measure gap %axis|up to %max"
    //% max.min=1 max.max=32
    //% group="Measuring" weight=72
    export function measureGapAsync(axis: Axis, max: number): Promise<number> {
        return call("agent.measureGap", [axis, max]);
    }

    /**
     * The y of the highest solid block at a position's x and z, with leaves ignored (the game's own height map, so
     * water counts as ground). The position's own y is not used.
     * For example: use agent ground height at a position in say to find out how high the hilltop is before you build a tower there.
     * @param position where to look, eg: pos(0, 0, 5)
     */
    //% blockId=agent_ground_height block="agent ground height at %position=positions_pos"
    //% group="Measuring" weight=71
    export async function groundHeightAsync(position: Position): Promise<number> {
        const r = board().robot;
        const p = await position.toWorldAsync();
        return call("agent.groundHeight", [p.x, p.z], r);
    }

    /**
     * The ground heights along a line: the first one block from the robot in direction, then one per block. Each is
     * what ground height answers there. Shows the shape of a valley or a hill.
     * For example: put agent height profile forward length 10 in a variable and say each height to see if a valley or a hill lies ahead.
     * @param direction which way: forward, back, left or right, eg: SixDirection.Forward
     * @param length how many blocks, 1 to 32, eg: 16
     */
    //% blockId=agent_height_profile block="agent height profile %direction|length %length"
    //% length.min=1 length.max=32
    //% group="Measuring" weight=70
    export async function heightProfileAsync(direction: SixDirection, length: number): Promise<number[]> {
        // The program's arrays are RefCollections in the simulator.
        return RefCollection.fromAny(await call("agent.heightProfile", [direction, length])) as any;
    }

    /**
     * True if every block in the box between two corners is air or something a block can replace (grass, a snow
     * layer, water). A torch, flower or sign makes it false. At most 32 blocks on each side.
     * For example: use agent is area free in an if, so the robot only builds a 3 by 3 hut when nothing stands in the way.
     * @param corner1 one corner
     * @param corner2 the opposite corner
     */
    //% blockId=agent_is_area_free block="agent is area free|from %corner1=positions_pos|to %corner2=positions_pos"
    //% group="Measuring" weight=69
    export async function isAreaFreeAsync(corner1: Position, corner2: Position): Promise<boolean> {
        const r = board().robot;
        return call("agent.isAreaFree", await corners(corner1, corner2), r);
    }

    /**
     * How many blocks in the box between two corners are not air or replaceable (grass, a snow layer, water), so a
     * program can decide whether to clear it first. Torches, flowers and signs count too: they are in the way of a
     * block (issue #436). At most 32 blocks on each side.
     * For example: use agent count blocks in an if, and when the answer is more than 0, let the robot clear the area before it builds.
     * @param corner1 one corner
     * @param corner2 the opposite corner
     */
    //% blockId=agent_count_solid block="agent count blocks|from %corner1=positions_pos|to %corner2=positions_pos"
    //% group="Measuring" weight=68
    export async function countSolidAsync(corner1: Position, corner2: Position): Promise<number> {
        const r = board().robot;
        return call("agent.countSolid", await corners(corner1, corner2), r);
    }

    // Both corners in world coordinates, as the server takes a box: [x1, y1, z1, x2, y2, z2].
    async function corners(a: Position, b: Position): Promise<number[]> {
        const p = await a.toWorldAsync();
        const q = await b.toWorldAsync();
        return [p.x, p.y, p.z, q.x, q.y, q.z];
    }

    /**
     * The outer edges of the building in front of the robot: the lowest and the highest corner of the solid blocks
     * connected to the block in front (touching sides), at most max blocks on each side. A list of two world
     * positions, or null when there is no block in front. Blocks on the ground connect to the ground.
     * For example: put agent find bounds forward up to 32 in a variable to get the lowest and highest corner of the house in front of the robot.
     * @param max the largest size on each side, 1 to 32, eg: 32
     */
    //% blockId=agent_find_bounds block="agent find bounds forward|up to %max"
    //% max.min=1 max.max=32
    //% group="Measuring" weight=67
    export async function findBoundsAsync(max: number): Promise<Position[]> {
        const v: number[] = await call("agent.findBounds", [max]);
        return v ? RefCollection.fromAny([new Position(v[0], v[1], v[2]), new Position(v[3], v[4], v[5])], false) as any : null;
    }

    /**
     * Read the block next to the robot. Block: its id (-1 if unknown). Data: its data value.
     * For example: use agent inspect block down in an if to check which block id the robot stands on before it digs.
     * @param kind what to read, eg: AgentInspection.Block
     * @param direction where to look, eg: SixDirection.Forward
     */
    //% blockId=agent_inspect block="agent inspect %kind|%direction"
    //% group="Inspecting" weight=79
    export function inspectAsync(kind: AgentInspection, direction: SixDirection): Promise<number> {
        return call("agent.inspect", [kind, direction]);
    }

    /**
     * Choose the slot that place and place on move use.
     * For example: agent set active slot 2 before agent place down, so the robot builds with the planks in slot 2.
     * @param slot slot 1 to 27, eg: 1
     */
    //% blockId=agent_set_slot block="agent set active slot %slot"
    //% slot.min=1 slot.max=27
    //% group="Inventory" weight=70
    export function setSlotAsync(slot: number): Promise<void> {
        return call("agent.setSlot", [slot]);
    }

    /**
     * Number of items in a slot.
     * For example: use agent item count in slot 1 in an if to check that the robot still has blocks left before it builds the next wall.
     * @param slot slot 1 to 27, eg: 1
     */
    //% blockId=agent_get_item_count block="agent item count in slot %slot"
    //% slot.min=1 slot.max=27
    //% group="Inventory" weight=69
    export function getItemCountAsync(slot: number): Promise<number> {
        return call("agent.getItemCount", [slot]);
    }

    /**
     * How many more items fit in a slot.
     * For example: use agent space left in slot 1 in say to tell how many more cobblestones fit before the stack in slot 1 is full.
     * @param slot slot 1 to 27, eg: 1
     */
    //% blockId=agent_get_item_space block="agent space left in slot %slot"
    //% slot.min=1 slot.max=27
    //% group="Inventory" weight=68
    export function getItemSpaceAsync(slot: number): Promise<number> {
        return call("agent.getItemSpace", [slot]);
    }

    /**
     * How many of the robot's 27 slots are empty.
     * For example: use agent free slots in say while the robot mines, to tell how many of its 27 slots are still empty.
     */
    //% blockId=agent_free_slots block="agent free slots"
    //% group="Inventory" weight=68
    export function freeSlotsAsync(): Promise<number> {
        return call("agent.freeSlots", []);
    }

    /**
     * True if no slot is empty. A slot that is not a full stack can still take more of the same item.
     * For example: use agent is inventory full in an if, so the robot stops mining and goes back to the chest when no slot is empty.
     */
    //% blockId=agent_is_inventory_full block="agent is inventory full"
    //% group="Inventory" weight=68
    export function isInventoryFullAsync(): Promise<boolean> {
        return call("agent.isInventoryFull", []);
    }

    /**
     * Put blocks or items in a slot, replacing what is there (creative mode or the gamerule halisoncode:free_items only). Air empties it.
     * For example: in creative mode, agent give stone count 64 in slot 1 fills the robot with stone before it builds a wall.
     * @param blockOrItem the item or block, eg: Item.Stone
     * @param count how many, eg: 64
     * @param slot slot 1 to 27, eg: 1
     */
    //% blockId=agent_set_item block="agent give %blockOrItem|count %count|in slot %slot"
    //% blockOrItem.shadow=halisoncode_item count.min=1 count.max=64 slot.min=1 slot.max=27
    //% group="Inventory" weight=67
    export function setItemAsync(blockOrItem: number, count: number, slot: number): Promise<void> {
        return call("agent.setItem", [blockOrItem, count, slot]);
    }

    /**
     * Pick up the items lying within one block of the robot.
     * For example: after the robot chops a tree, use agent collect all to pick up the saplings and apples lying right next to it.
     */
    //% blockId=agent_collect_all block="agent collect all"
    //% group="Inventory" weight=66
    export function collectAllAsync(): Promise<void> {
        return call("agent.collectAll", []);
    }

    /**
     * Drop items from a slot.
     * For example: agent drop forward from slot 1 amount 5 gives a friend standing in front of the robot 5 torches.
     * @param direction where to drop, eg: SixDirection.Forward
     * @param slot slot 1 to 27, eg: 1
     * @param quantity how many, eg: 1
     */
    //% blockId=agent_drop block="agent drop %direction|from slot %slot|amount %quantity"
    //% slot.min=1 slot.max=27 quantity.min=1 quantity.max=64
    //% group="Inventory" weight=65
    export async function dropAsync(direction: SixDirection, slot: number, quantity: number): Promise<void> {
        await call("agent.drop", [direction, slot, quantity]);
    }

    /**
     * Drop everything the robot carries.
     * For example: when the robot is back from mining, agent drop all forward empties everything it carries in front of you.
     * @param direction where to drop, eg: SixDirection.Forward
     */
    //% blockId=agent_drop_all block="agent drop all %direction"
    //% group="Inventory" weight=64
    export function dropAllAsync(direction: SixDirection): Promise<void> {
        return call("agent.dropAll", [direction]);
    }

    /**
     * Move items from one slot to another.
     * For example: agent transfer amount 10 from slot 3 to slot 1 moves 10 planks to slot 1 so they are ready to place.
     * @param quantity how many, eg: 1
     * @param sourceSlot from slot, eg: 1
     * @param destinationSlot to slot, eg: 2
     */
    //% blockId=agent_transfer block="agent transfer amount %quantity|from slot %sourceSlot|to slot %destinationSlot"
    //% quantity.min=1 quantity.max=64 sourceSlot.min=1 sourceSlot.max=27 destinationSlot.min=1 destinationSlot.max=27
    //% group="Inventory" weight=63
    export function transferAsync(quantity: number, sourceSlot: number, destinationSlot: number): Promise<void> {
        return call("agent.transfer", [quantity, sourceSlot, destinationSlot]);
    }

    /**
     * Put items from the robot into the chest, barrel, hopper or furnace next to it, as a hopper would: a furnace takes
     * what to smelt from above and fuel from the side. True if anything moved; what does not fit stays in the robot.
     * For example: stand the robot on top of a furnace and use agent store items down from slot 1 to put raw iron in to smelt.
     * @param direction where the container is, eg: SixDirection.Forward
     * @param slot robot slot 1 to 27, or 0 for all slots, eg: 0
     */
    //% blockId=agent_store_items block="agent store items %direction|from slot %slot"
    //% slot.min=0 slot.max=27
    //% group="Containers" weight=60
    export function storeItemsAsync(direction: SixDirection, slot: number): Promise<boolean> {
        return call("agent.storeItems", [direction, slot]);
    }

    /**
     * Take items from one stack in the container next to the robot. A furnace gives its output downwards.
     * True if anything moved.
     * For example: with the robot under a furnace, agent take items up from slot 0 amount 8 takes out the iron ingots it has made.
     * @param direction where the container is, eg: SixDirection.Forward
     * @param slot container slot, or 0 for the first stack, eg: 0
     * @param count how many at most, eg: 64
     */
    //% blockId=agent_take_items block="agent take items %direction|from slot %slot|amount %count"
    //% slot.min=0 slot.max=54 count.min=1 count.max=64
    //% group="Containers" weight=59
    export function takeItemsAsync(direction: SixDirection, slot: number, count: number): Promise<boolean> {
        return call("agent.takeItems", [direction, slot, count]);
    }

    /**
     * Take one kind of item from any slot of the container next to the robot. Stops when the robot is full.
     * Answers how many it got.
     * For example: use agent take from forward item coal amount 16 in say to tell how many coal the robot got from the chest.
     * @param direction where the container is, eg: SixDirection.Forward
     * @param item what to take, eg: Item.Cobblestone
     * @param count how many at most, eg: 64
     */
    //% blockId=agent_take_item block="agent take from %direction|item %item|amount %count"
    //% item.shadow=halisoncode_item count.min=1 count.max=64
    //% group="Containers" weight=58
    export function takeItemAsync(direction: SixDirection, item: number, count: number): Promise<number> {
        return call("agent.takeItem", [direction, item, count]);
    }

    /**
     * How many of an item the container next to the robot holds (0 if there is none or it is protected).
     * For example: use agent count in container forward of diamond in say to tell how many diamonds are in the chest in front of the robot.
     * @param direction where the container is, eg: SixDirection.Forward
     * @param item what to count, eg: Item.Cobblestone
     */
    //% blockId=agent_container_count block="agent count in container %direction|of %item"
    //% item.shadow=halisoncode_item
    //% group="Containers" weight=57
    export function containerCountAsync(direction: SixDirection, item: number): Promise<number> {
        return call("agent.containerCount", [direction, item]);
    }

    /**
     * Number of slots in the container next to the robot: 27 for a chest, 54 for a double chest, 0 if there is none.
     * For example: use agent container size forward in say to find out if the chest in front of the robot is a double chest with 54 slots.
     * @param direction where the container is, eg: SixDirection.Forward
     */
    //% blockId=agent_container_size block="agent container size %direction"
    //% group="Containers" weight=56
    export function containerSizeAsync(direction: SixDirection): Promise<number> {
        return call("agent.containerSize", [direction]);
    }

    /**
     * Sort the chest, barrel, shulker box or hopper next to the robot: equal items are stacked together and ordered by
     * name. Furnaces are left alone.
     * For example: after the robot stores its loot, agent sort container forward stacks the same items together in the chest.
     * @param direction where the container is, eg: SixDirection.Forward
     */
    //% blockId=agent_sort_container block="agent sort container %direction"
    //% group="Containers" weight=55
    export async function sortContainerAsync(direction: SixDirection): Promise<void> {
        await call("agent.sortContainer", [direction]);
    }

    /**
     * Craft an item from the robot's own inventory, like a player: 2x2 recipes always, 3x3 recipes only with a crafting
     * table next to the robot. Makes whole recipes until at least count items are made, the ingredients run out or the
     * robot is full. Answers how many it made; with nothing to make it is 0 and nothing is used.
     * For example: when the robot carries oak logs, use agent craft oak planks amount 8 in say to tell how many planks it made.
     * @param item what to make, eg: Item.OakPlanks
     * @param count how many at least, eg: 4
     */
    //% blockId=agent_craft block="agent craft %item|amount %count"
    //% item.shadow=halisoncode_item count.min=1 count.max=64
    //% group="Crafting" weight=54
    export function craftAsync(item: number, count: number): Promise<number> {
        return call("agent.craft", [item, count]);
    }

    /**
     * True if the robot can craft at least count of an item right now, with what it carries and where it stands.
     * For example: use agent can craft crafting table amount 1 in an if, so the robot only tries when it carries enough planks.
     * @param item what to make, eg: Item.Stick
     * @param count how many at least, eg: 4
     */
    //% blockId=agent_can_craft block="agent can craft %item|amount %count"
    //% item.shadow=halisoncode_item count.min=1 count.max=64
    //% group="Crafting" weight=53
    export function canCraftAsync(item: number, count: number): Promise<boolean> {
        return call("agent.canCraft", [item, count]);
    }

    /**
     * Cut stone with the stonecutter next to the robot, from the robot's own inventory. Answers how many it made.
     * For example: with a stonecutter next to the robot, use agent stonecut stone bricks amount 4 in say to tell how many bricks it made.
     * @param item what to make, eg: Item.StoneBricks
     * @param count how many at least, eg: 4
     */
    //% blockId=agent_stonecut block="agent stonecut %item|amount %count"
    //% item.shadow=halisoncode_item count.min=1 count.max=64
    //% group="Crafting" weight=52
    export function stonecutAsync(item: number, count: number): Promise<number> {
        return call("agent.stonecut", [item, count]);
    }

    /**
     * Show a short text over the robot for a few seconds. Text longer than 80 characters is cut.
     * For example: put agent say Done! at the end of a tunnel program, so the robot shows Done! over its head when it finishes.
     * @param text what to say, eg: "Hello!"
     */
    //% blockId=agent_say block="agent say %text"
    //% group="Feedback" weight=50
    export function sayAsync(text: string): Promise<void> {
        return call("agent.say", ["" + text]);
    }

    /**
     * Show your screen through the robot's eyes, from behind the robot, or your own view again. The server decides
     * who may use the robot camera; if it is not allowed, the program stops with an error.
     * For example: use agent camera eyes to look through the robot's eyes while it digs a tunnel, and agent camera off to get your own view back.
     * @param mode which view, eg: CameraMode.Follow
     */
    //% blockId=agent_camera block="agent camera %mode"
    //% group="Feedback" weight=49
    export function cameraAsync(mode: CameraMode): Promise<void> {
        return call("agent.camera", [mode]);
    }
}

// Several robots (issue #141): robots.get("Miner") is one of your robots with the same calls as agent, which is your
// default robot. Every call goes through the agent function with the board's current robot set for that moment.

namespace pxsim {
    /**
     * One of your robots, by name. It has the same calls as agent; agent is your default robot.
     */
    //% blockNamespace=robots
    export class Robot {
        constructor(public name: string) {
        }

        // Runs an agent function for this robot. Commands read board().robot before their first await, and the
        // simulator only switches between parallel code at an await, so a robot in another runInParallel never mixes in.
        private on<T>(f: () => T): T {
            const b = board();
            b.robot = this.name;
            try {
                return f();
            } finally {
                b.robot = "";
            }
        }

        /**
         * Move the robot in a direction
         * For example: robot Miner move forward by 5 sends the robot named Miner 5 blocks ahead while your other robots stay put.
         * @param direction which way to move, eg: SixDirection.Forward
         * @param steps how many blocks, eg: 1
         */
        //% blockId=robot_move block="%robot=robots_get|move %direction|by %steps"
        //% steps.min=1 steps.max=64
        //% blockNamespace=robots weight=90
        moveAsync(direction: SixDirection, steps: number): Promise<void> {
            return this.on(() => agent.moveAsync(direction, steps));
        }

        /**
         * Turn the robot left or right
         * For example: robot Kintro turn left makes only the robot named Kintro face a new way before it starts the next row.
         * @param direction which way to turn, eg: TurnDirection.Left
         */
        //% blockId=robot_turn block="%robot=robots_get|turn %direction"
        //% blockNamespace=robots weight=89
        turnAsync(direction: TurnDirection): Promise<void> {
            return this.on(() => agent.turnAsync(direction));
        }

        /**
         * Walk or fly to a position by itself, like agent move to. True when it got there.
         * For example: use robot Miner move to a position in an if, and let Miner say Here! when it got to the mine entrance.
         * @param position where to go, eg: pos(0, 0, 5)
         */
        //% blockId=robot_move_to block="%robot=robots_get|move to %position=positions_pos"
        //% blockNamespace=robots weight=88
        moveToAsync(position: Position): Promise<boolean> {
            return this.on(() => agent.moveToAsync(position));
        }

        /**
         * Move this robot to your block at once, like agent teleport to player.
         * For example: robot Kintro teleport to player brings the robot named Kintro to where you stand at once when it got lost.
         */
        //% blockId=robot_teleport_to_player block="%robot=robots_get|teleport to player"
        //% blockNamespace=robots weight=87
        teleportToPlayerAsync(): Promise<void> {
            return this.on(() => agent.teleportToPlayerAsync());
        }

        /**
         * Move this robot to a position at once and turn it, like agent teleport.
         * For example: robot Miner teleport to a position facing north puts Miner at the start of the tunnel, ready to dig.
         * @param position where to go, eg: pos(0, 0, 5)
         * @param facing which way to face, eg: CompassDirection.North
         */
        //% blockId=robot_teleport block="%robot=robots_get|teleport to %position=positions_pos|facing %facing"
        //% blockNamespace=robots weight=87
        teleportAsync(position: Position, facing: CompassDirection): Promise<void> {
            return this.on(() => agent.teleportAsync(position, facing));
        }

        /**
         * Place the block or item in the selected slot.
         * For example: robot Kintro place down lets the robot named Kintro lay the block from its selected slot under itself to build a bridge.
         * @param direction where to place, eg: SixDirection.Forward
         */
        //% blockId=robot_place block="%robot=robots_get|place %direction"
        //% blockNamespace=robots weight=87
        placeAsync(direction: SixDirection): Promise<void> {
            return this.on(() => agent.placeAsync(direction));
        }

        /**
         * Break the block next to the robot; the drops go into its inventory.
         * For example: repeat robot Miner destroy forward and robot Miner move forward 10 times to let Miner dig a tunnel and keep the stone.
         * @param direction which block to break, eg: SixDirection.Forward
         */
        //% blockId=robot_destroy block="%robot=robots_get|destroy %direction"
        //% blockNamespace=robots weight=86
        destroyAsync(direction: SixDirection): Promise<void> {
            return this.on(() => agent.destroyAsync(direction));
        }

        /**
         * Pick up the items lying within one block of the robot.
         * For example: after Kintro chops a tree, robot Kintro collect all picks up the saplings lying right next to it.
         */
        //% blockId=robot_collect_all block="%robot=robots_get|collect all"
        //% blockNamespace=robots weight=85
        collectAllAsync(): Promise<void> {
            return this.on(() => agent.collectAllAsync());
        }

        /**
         * Show a short text over the robot for a few seconds.
         * For example: robot Miner say Found iron! shows the text over Miner, so you know which of your robots found it.
         * @param text what to say, eg: "Hello!"
         */
        //% blockId=robot_say block="%robot=robots_get|say %text"
        //% blockNamespace=robots weight=84
        sayAsync(text: string): Promise<void> {
            return this.on(() => agent.sayAsync(text));
        }

        /**
         * Walk or fly to another of your robots and stop next to it, facing it, like agent go to. True when it got there.
         * For example: use robot Kintro go to robot Miner in an if, and let Kintro say Here I am! when it stands next to Miner.
         * @param other which of your robots to go to
         */
        //% blockId=robot_go_to_robot block="%robot=robots_get|go to %other=robots_get"
        //% blockNamespace=robots weight=88
        goToRobotAsync(other: Robot): Promise<boolean> {
            return this.on(() => agent.goToRobotAsync(other));
        }

        /**
         * Where the robot is: its block position in the world, like agent position.
         * For example: use robot Miner position in teleport to, so you jump straight to where Miner is digging.
         */
        //% blockId=robot_get_position block="%robot=robots_get|position"
        //% blockNamespace=robots weight=83
        getPositionAsync(): Promise<Position> {
            return this.on(() => agent.getPositionAsync());
        }

        // The other agent calls, in JavaScript and Python only (no blocks: the agent blocks already show them all).

        /** Like agent.setHome. */
        //%
        setHomeAsync(): Promise<void> {
            return this.on(() => agent.setHomeAsync());
        }

        /** Like agent.goHome. */
        //%
        goHomeAsync(): Promise<boolean> {
            return this.on(() => agent.goHomeAsync());
        }

        /** Like agent.followPath. */
        //%
        followPathAsync(block?: Block, side?: TurnDirection): Promise<PathStop> {
            return this.on(() => agent.followPathAsync(block, side));
        }

        /** Like agent.interact. */
        //%
        interactAsync(direction: SixDirection): Promise<void> {
            return this.on(() => agent.interactAsync(direction));
        }

        /** Like agent.setAssist. */
        //%
        setAssistAsync(assist: AgentAssist, on: boolean): Promise<void> {
            return this.on(() => agent.setAssistAsync(assist, on));
        }

        /** Like agent.setGravity. */
        //%
        setGravityAsync(on: boolean): Promise<void> {
            return this.on(() => agent.setGravityAsync(on));
        }

        /** Like agent.detect. */
        //%
        detectAsync(kind: AgentDetection, direction: SixDirection): Promise<boolean> {
            return this.on(() => agent.detectAsync(kind, direction));
        }

        /** Like agent.detectEntity. */
        //%
        detectEntityAsync(kind: EntityKind, direction: SixDirection): Promise<boolean> {
            return this.on(() => agent.detectEntityAsync(kind, direction));
        }

        /** Like agent.countNearby. */
        //%
        countNearbyAsync(kind: EntityKind, radius: number): Promise<number> {
            return this.on(() => agent.countNearbyAsync(kind, radius));
        }

        /** Like agent.isOpen. */
        //%
        isOpenAsync(direction: SixDirection): Promise<boolean> {
            return this.on(() => agent.isOpenAsync(direction));
        }

        /** Like agent.redstonePower. */
        //%
        redstonePowerAsync(direction: SixDirection): Promise<number> {
            return this.on(() => agent.redstonePowerAsync(direction));
        }

        /** Like agent.getOrientation. */
        //%
        getOrientationAsync(): Promise<number> {
            return this.on(() => agent.getOrientationAsync());
        }

        /** Like agent.findNearest. */
        //%
        findNearestAsync(block: Block, radius: number): Promise<Position> {
            return this.on(() => agent.findNearestAsync(block, radius));
        }

        /** Like agent.findNearestCategory. */
        //%
        findNearestCategoryAsync(category: BlockCategory, radius: number): Promise<Position> {
            return this.on(() => agent.findNearestCategoryAsync(category, radius));
        }

        /** Like agent.radar. */
        //%
        radarAsync(kind: EntityKind, radius: number): Promise<Position[]> {
            return this.on(() => agent.radarAsync(kind, radius));
        }

        /** Like agent.nearestEntity. */
        //%
        nearestEntityAsync(kind: EntityKind, radius: number): Promise<Position> {
            return this.on(() => agent.nearestEntityAsync(kind, radius));
        }

        /** Like agent.detectLiquid. */
        //%
        detectLiquidAsync(direction: SixDirection): Promise<Liquid> {
            return this.on(() => agent.detectLiquidAsync(direction));
        }

        /** Like agent.isSafe. */
        //%
        isSafeAsync(direction: SixDirection): Promise<boolean> {
            return this.on(() => agent.isSafeAsync(direction));
        }

        /** Like agent.lightLevel. */
        //%
        lightLevelAsync(): Promise<number> {
            return this.on(() => agent.lightLevelAsync());
        }

        /** Like agent.biome. */
        //%
        biomeAsync(): Promise<string> {
            return this.on(() => agent.biomeAsync());
        }

        /** Like agent.temperature. */
        //%
        temperatureAsync(): Promise<number> {
            return this.on(() => agent.temperatureAsync());
        }

        /** Like agent.measure. */
        //%
        measureAsync(direction: SixDirection, max: number): Promise<number> {
            return this.on(() => agent.measureAsync(direction, max));
        }

        /** Like agent.measureRun. */
        //%
        measureRunAsync(direction: SixDirection, along: SixDirection, max: number): Promise<number> {
            return this.on(() => agent.measureRunAsync(direction, along, max));
        }

        /** Like agent.measureGap. */
        //%
        measureGapAsync(axis: Axis, max: number): Promise<number> {
            return this.on(() => agent.measureGapAsync(axis, max));
        }

        /** Like agent.groundHeight. */
        //%
        groundHeightAsync(position: Position): Promise<number> {
            return this.on(() => agent.groundHeightAsync(position));
        }

        /** Like agent.heightProfile. */
        //%
        heightProfileAsync(direction: SixDirection, length: number): Promise<number[]> {
            return this.on(() => agent.heightProfileAsync(direction, length));
        }

        /** Like agent.isAreaFree. */
        //%
        isAreaFreeAsync(corner1: Position, corner2: Position): Promise<boolean> {
            return this.on(() => agent.isAreaFreeAsync(corner1, corner2));
        }

        /** Like agent.countSolid. */
        //%
        countSolidAsync(corner1: Position, corner2: Position): Promise<number> {
            return this.on(() => agent.countSolidAsync(corner1, corner2));
        }

        /** Like agent.findBounds. */
        //%
        findBoundsAsync(max: number): Promise<Position[]> {
            return this.on(() => agent.findBoundsAsync(max));
        }

        /** Like agent.inspect. */
        //%
        inspectAsync(kind: AgentInspection, direction: SixDirection): Promise<number> {
            return this.on(() => agent.inspectAsync(kind, direction));
        }

        /** Like agent.setSlot. */
        //%
        setSlotAsync(slot: number): Promise<void> {
            return this.on(() => agent.setSlotAsync(slot));
        }

        /** Like agent.getItemCount. */
        //%
        getItemCountAsync(slot: number): Promise<number> {
            return this.on(() => agent.getItemCountAsync(slot));
        }

        /** Like agent.getItemSpace. */
        //%
        getItemSpaceAsync(slot: number): Promise<number> {
            return this.on(() => agent.getItemSpaceAsync(slot));
        }

        /** Like agent.freeSlots. */
        //%
        freeSlotsAsync(): Promise<number> {
            return this.on(() => agent.freeSlotsAsync());
        }

        /** Like agent.isInventoryFull. */
        //%
        isInventoryFullAsync(): Promise<boolean> {
            return this.on(() => agent.isInventoryFullAsync());
        }

        /** Like agent.setItem. */
        //%
        setItemAsync(blockOrItem: number, count: number, slot: number): Promise<void> {
            return this.on(() => agent.setItemAsync(blockOrItem, count, slot));
        }

        /** Like agent.drop. */
        //%
        dropAsync(direction: SixDirection, slot: number, quantity: number): Promise<void> {
            return this.on(() => agent.dropAsync(direction, slot, quantity));
        }

        /** Like agent.dropAll. */
        //%
        dropAllAsync(direction: SixDirection): Promise<void> {
            return this.on(() => agent.dropAllAsync(direction));
        }

        /** Like agent.transfer. */
        //%
        transferAsync(quantity: number, sourceSlot: number, destinationSlot: number): Promise<void> {
            return this.on(() => agent.transferAsync(quantity, sourceSlot, destinationSlot));
        }

        /** Like agent.storeItems. */
        //%
        storeItemsAsync(direction: SixDirection, slot: number): Promise<boolean> {
            return this.on(() => agent.storeItemsAsync(direction, slot));
        }

        /** Like agent.takeItems. */
        //%
        takeItemsAsync(direction: SixDirection, slot: number, count: number): Promise<boolean> {
            return this.on(() => agent.takeItemsAsync(direction, slot, count));
        }

        /** Like agent.takeItem. */
        //%
        takeItemAsync(direction: SixDirection, item: number, count: number): Promise<number> {
            return this.on(() => agent.takeItemAsync(direction, item, count));
        }

        /** Like agent.containerCount. */
        //%
        containerCountAsync(direction: SixDirection, item: number): Promise<number> {
            return this.on(() => agent.containerCountAsync(direction, item));
        }

        /** Like agent.containerSize. */
        //%
        containerSizeAsync(direction: SixDirection): Promise<number> {
            return this.on(() => agent.containerSizeAsync(direction));
        }

        /** Like agent.sortContainer. */
        //%
        sortContainerAsync(direction: SixDirection): Promise<void> {
            return this.on(() => agent.sortContainerAsync(direction));
        }

        /** Like agent.craft. */
        //%
        craftAsync(item: number, count: number): Promise<number> {
            return this.on(() => agent.craftAsync(item, count));
        }

        /** Like agent.canCraft. */
        //%
        canCraftAsync(item: number, count: number): Promise<boolean> {
            return this.on(() => agent.canCraftAsync(item, count));
        }

        /** Like agent.stonecut. */
        //%
        stonecutAsync(item: number, count: number): Promise<number> {
            return this.on(() => agent.stonecutAsync(item, count));
        }

        /** Like agent.camera: your view through this robot. */
        //%
        cameraAsync(mode: CameraMode): Promise<void> {
            return this.on(() => agent.cameraAsync(mode));
        }
    }
}

// The player API (issue #26): names as in MakeCode for Minecraft. Every call is about you, the program's owner, and
// is checked by the game. Unlike MakeCode, say shows the message to you only, not to everyone in the chat.
namespace pxsim.player {
    /**
     * Show a message in your chat. Only you see it. Longer than 256 characters is cut, and it is plain text (no colours).
     * For example: put say Tunnel done! at the end of your program, so a message only you can see shows up in your chat.
     * @param message what to show, eg: "Hi!"
     */
    //% blockId=player_say block="say %message"
    //% weight=100
    export function sayAsync(message: string): Promise<void> {
        return agent.call("player.say", ["" + message], "");
    }

    /**
     * Where you are: the block your feet are in, as a world position.
     * For example: use player world position in say to show the x, y and z of the block you stand in, so you can find your base again.
     */
    //% blockId=player_position block="player world position"
    //% weight=90
    export async function positionAsync(): Promise<Position> {
        const [x, y, z] = await agent.call("player.position", [], "");
        return new Position(x, y, z);
    }

    /**
     * Which way you look, in degrees: south 0, west 90, north -180, east -90.
     * For example: use player orientation in an if to check whether you look south (0 degrees) before the robot builds that way.
     */
    //% blockId=player_get_orientation block="player orientation"
    //% weight=89
    export function getOrientationAsync(): Promise<number> {
        return agent.call("player.getOrientation", [], "");
    }

    /**
     * Your player name.
     * For example: use player name in agent say, so the robot greets you by your own name when the program starts.
     */
    //% blockId=player_name block="player name"
    //% weight=88
    export function nameAsync(): Promise<string> {
        return agent.call("player.name", [], "");
    }

    /**
     * Teleport yourself to a position in the same dimension. Only in singleplayer or for an operator; otherwise the
     * game refuses it with a NO_PERMISSION error. Relative positions are worked out from where you stand now.
     * For example: in singleplayer, teleport to the position of your house to get home at once after a long trip.
     * @param to where to go, eg: pos(0, 10, 0)
     */
    //% blockId=player_teleport block="teleport to %to=positions_pos"
    //% weight=80
    export async function teleportAsync(to: Position): Promise<void> {
        if (!to) return;
        const p = await to.toWorldAsync();
        await agent.call("player.teleport", [p.x, p.y, p.z], "");
    }

    // Issue #27: chat commands and death. The game sends only your own chat lines and deaths, and only the keyword and
    // the numbers, never the line itself. A program with handlers keeps running after its last line until you press Stop.

    /**
     * Run code when you type a chat command: a chat line that starts with the keyword, for example "jump 10". The
     * line is then not shown in the chat. The words after the keyword are num1, num2 and num3: whole numbers, or 0
     * when missing or not a number. Use * as the keyword to get every chat line. /halisoncode chat jump 10 does the same.
     * For example: on chat command tunnel, repeat num1 times agent destroy forward and agent move forward, so typing tunnel 5 digs 5 blocks.
     * @param command the keyword, one word, eg: "jump"
     * @param handler the code to run
     */
    //% blockId=player_on_chat block="on chat command %command"
    //% draggableParameters=reporter optionalVariableArgs=1
    //% weight=70
    export function onChat(command: string, handler: (num1: number, num2: number, num3: number) => void): void {
        board().onChat("" + command, handler as any as RefAction);
    }

    /**
     * Run code when you die.
     * For example: when you die, say "Try again!" and bring your robot back to the start with agent go home.
     * @param handler the code to run
     */
    //% blockId=player_on_died block="on player died"
    //% weight=69
    export function onDied(handler: () => void): void {
        board().onDied(handler as any as RefAction);
    }

    /**
     * Run your program's own on chat command code for a keyword, as if you had typed it, for example "jump 10". It
     * never sends anything to the chat or to the game, and it waits until that code has finished.
     * For example: run chat command "jump 10" at the start, so your on chat command jump code runs once without you typing it.
     * @param command the keyword and up to three numbers, eg: "jump"
     */
    //% blockId=player_run_chat_command block="run chat command %command"
    //% weight=68
    export function runChatCommandAsync(command: string): Promise<void> {
        return board().runChatCommand("" + command);
    }
}

// Time and weather (issue #87): MakeCode's gameplay category. They read the dimension you are in and need no robot.
namespace pxsim.gameplay {
    /**
     * The time of day in game ticks, 0 to 23999: 0 is sunrise, 6000 noon, 12000 sunset, 18000 midnight. Every
     * dimension has the Overworld's time.
     * For example: in an if, check whether time of day is more than 12000 and say "Sunset, go home!" before the mobs come.
     */
    //% blockId=gameplay_time_of_day block="time of day"
    //% weight=100
    export function timeOfDayAsync(): Promise<number> {
        return agent.call("gameplay.timeOfDay", [], "");
    }

    /**
     * True when it rains or thunders where you are (snow in cold biomes counts too). Never in the Nether or the End.
     * For example: use is raining in an if, so your robot builds a roof over the farm only when it rains.
     */
    //% blockId=gameplay_is_raining block="is raining"
    //% weight=90
    export function isRainingAsync(): Promise<boolean> {
        return agent.call("gameplay.isRaining", [], "");
    }

    /**
     * Run code when a new day starts where you are: when the time of day goes round from the night to the morning
     * (time 0). Sleeping through the night counts, and so does /time set to an earlier time of day.
     * For example: on day start, send your robot out to harvest the wheat, so the farm work happens every morning.
     * @param handler the code to run
     */
    //% blockId=gameplay_on_day_start block="on day start"
    //% weight=80
    export function onDayStart(handler: () => void): void {
        board().onDayStart(handler as any as RefAction);
    }
}

// Issue #249: named signals. Another mod on the server (or an operator with /halisoncode signal) sends one to you, and
// your program can send a name to other mods. Never to another player's program, and never any text but the name.
namespace pxsim.signals {
    /**
     * Run code when a signal with this name comes to you: from another mod on the server (a QR code scanned, a
     * checkpoint reached) or from /halisoncode signal. value is the number it carries, 0 when it has none. Names are one
     * word of letters, digits, - and _, and case matters. A program with handlers keeps running until you press Stop.
     * For example: on signal qr1, make your robot build a bridge when a classmate scans the QR code at the river.
     * @param name the signal's name, eg: "qr-forest"
     * @param handler the code to run
     */
    //% blockId=signals_on_received block="on signal %name"
    //% draggableParameters=reporter
    //% weight=100
    export function onReceived(name: string, handler: (value: number) => void): void {
        board().onSignal("" + name, handler as any as RefAction);
    }

    /**
     * Send a signal to the other mods on the server, for example to switch a lamp. Only the name goes, and the same
     * name at most once a second. It is never sent to another player. The log shows true when a mod took it, else
     * false and why.
     * For example: send signal lamp_on when your robot reaches the castle, so another mod on the server can switch on the lamp.
     * @param name the signal's name, eg: "lamp-red"
     */
    //% blockId=signals_send block="send signal %name"
    //% weight=90
    // A statement, like agent.place, so pasted `signals.send(...)` lines stay blocks; the server's true/false goes to the log.
    // shortcut: no way to read the answer in a program, add a boolean block if players ask for one.
    export async function sendAsync(name: string): Promise<void> {
        await agent.call("signals.send", ["" + name], "");
    }
}

namespace pxsim.robots {
    /**
     * One of your robots, by the name it got with /robot spawn <name>. It does what agent does. Give each robot its
     * own "run in parallel" so they work at the same time. The robot must exist in the game (see /robot list). The empty
     * name "" is your default robot, agent, so Miner go to robot "" walks Miner to agent.
     * For example: put robot Miner in agent go to so your agent walks over to the robot named Miner.
     * @param name the robot's name, eg: "Miner"
     */
    //% blockId=robots_get block="robot %name"
    //% weight=100
    export function get(name: string): Robot {
        return new Robot("" + name);
    }
}

// Building (issue #90): MakeCode's blocks.fill and blocks.place, shapes and builder, with our own declarations. The game
// sets every block through the robot's FakePlayer (claim mods apply), within 32 blocks of the robot, from the robot's
// inventory unless you get items free (creative mode or the gamerule halisoncode:free_items), at most 32768 blocks per call.

namespace pxsim.blocks {
    /**
     * Fill the box between two corners with a block. Replace sets every block, Hollow sets the outside and clears the
     * inside, Outline sets only the outside, Keep fills only air (and grass, water), Destroy is the same as Replace.
     * Air clears the box. The log shows how many blocks changed.
     * For example: fill with glass from ~0 ~0 ~0 to ~4 ~3 ~4 with hollow to build a glass room you can stand in.
     * @param block the block, eg: Block.Stone
     * @param from one corner
     * @param to the opposite corner
     * @param operator how to fill, eg: FillOperation.Replace
     */
    //% blockId=blocks_fill block="fill with %block|from %from=positions_pos|to %to=positions_pos|%operator"
    //% block.shadow=halisoncode_block weight=90
    export async function fillAsync(block: number, from: Position, to: Position, operator: FillOperation): Promise<void> {
        const p = await from.toWorldAsync();
        const q = await to.toWorldAsync();
        await agent.call("blocks.fill", [block, p.x, p.y, p.z, q.x, q.y, q.z, operator]);
    }

    /**
     * Place one block at a position, replacing what is there.
     * For example: place a torch at ~0 ~0 ~2 to light up the spot two blocks south of you.
     * @param block the block, eg: Block.Stone
     * @param position where to place it
     */
    //% blockId=blocks_place block="place %block|at %position=positions_pos"
    //% block.shadow=halisoncode_block weight=89
    export async function placeAsync(block: number, position: Position): Promise<void> {
        const p = await position.toWorldAsync();
        await agent.call("blocks.fill", [block, p.x, p.y, p.z, p.x, p.y, p.z, FillOperation.Replace]);
    }

    /**
     * Run code when you break a block of this kind by hand, as MakeCode's on block broken. Blocks your robots break
     * and blocks other players break do not count.
     * For example: on diamond ore broken, say "Diamonds!" so you notice every time you mine one by hand.
     * @param block the kind of block, eg: Block.DiamondOre
     * @param handler the code to run
     */
    //% blockId=blocks_on_block_broken block="on %block broken"
    //% block.shadow=halisoncode_block weight=88
    export function onBlockBroken(block: number, handler: () => void): void {
        board().onBlockBroken(block, handler as any as RefAction);
    }

    /**
     * Replace every block of one kind with another in the box between two corners, as MakeCode's replace. No robot
     * needed: you build yourself, in creative or with free items, within 32 blocks of where you stand. Protected
     * blocks are left as they are, and the log says how many.
     * For example: replace grass with sand from ~-5 ~-1 ~-5 to ~5 ~-1 ~5 to turn the lawn around you into a beach.
     * @param newblock the block to put in, eg: Block.Sand
     * @param oldblock the block to take away, eg: Block.Grass
     * @param from one corner
     * @param to the opposite corner
     */
    //% blockId=blocks_replace block="replace %oldblock|with %newblock|from %from=positions_pos|to %to=positions_pos"
    //% newblock.shadow=halisoncode_block oldblock.shadow=halisoncode_block group="Without a robot" weight=50
    export async function replaceAsync(newblock: number, oldblock: number, from: Position, to: Position): Promise<void> {
        const p = await from.toWorldAsync();
        const q = await to.toWorldAsync();
        await agent.call("blocks.replace", [newblock, oldblock, p.x, p.y, p.z, q.x, q.y, q.z]);
    }

    /**
     * Copy the blocks in a box to another place, as MakeCode's clone. The destination is the lowest corner of the
     * copy. Masked leaves out air; Normal refuses a copy that overlaps the original, Force allows it, Move also clears
     * the original. The contents of chests are not copied. No robot needed, as for replace.
     * For example: clone from ~0 ~0 ~0 to ~4 ~4 ~4 into ~8 ~0 ~0 with replace and normal to build a second house next to the first.
     * @param begin one corner of the original
     * @param end the opposite corner
     * @param destination the lowest corner of the copy
     * @param mask which blocks to copy, eg: CloneMask.Replace
     * @param mode what to do with the original, eg: CloneMode.Normal
     */
    //% blockId=blocks_clone block="clone from %begin=positions_pos|to %end=positions_pos|into %destination=positions_pos|mask %mask|mode %mode"
    //% group="Without a robot" weight=49
    export async function cloneAsync(begin: Position, end: Position, destination: Position, mask: CloneMask, mode: CloneMode): Promise<void> {
        const p = await begin.toWorldAsync();
        const q = await end.toWorldAsync();
        const d = await destination.toWorldAsync();
        await agent.call("blocks.clone", [p.x, p.y, p.z, q.x, q.y, q.z, d.x, d.y, d.z, mask, mode]);
    }

    /**
     * Copy only the blocks of one kind in a box to another place, as MakeCode's clone filtered. Otherwise as clone.
     * For example: clone only gold block from ~0 ~0 ~0 to ~6 ~6 ~6 into ~0 ~10 ~0 with normal to copy just the gold of a statue.
     * @param begin one corner of the original
     * @param end the opposite corner
     * @param destination the lowest corner of the copy
     * @param block the kind of block to copy, eg: Block.GoldBlock
     * @param mode what to do with the original, eg: CloneMode.Normal
     */
    //% blockId=blocks_clone_filtered block="clone only %block|from %begin=positions_pos|to %end=positions_pos|into %destination=positions_pos|mode %mode"
    //% block.shadow=halisoncode_block group="Without a robot" weight=48
    export async function cloneFilteredAsync(begin: Position, end: Position, destination: Position, block: number, mode: CloneMode): Promise<void> {
        const p = await begin.toWorldAsync();
        const q = await end.toWorldAsync();
        const d = await destination.toWorldAsync();
        await agent.call("blocks.cloneFiltered", [p.x, p.y, p.z, q.x, q.y, q.z, d.x, d.y, d.z, block, mode]);
    }

    /**
     * Write text with blocks, as MakeCode's print. The letters are 7 blocks high and stand upright from the position,
     * one after the other in the direction. At most 32 characters; lowercase is written as uppercase. No robot needed,
     * as for replace.
     * For example: print "HI" of gold block at ~2 ~0 ~2 along east to write a sign you can read from the south.
     * @param text what to write, eg: "HI"
     * @param block the block, eg: Block.GoldBlock
     * @param position the lower corner of the first letter
     * @param direction the way the text runs, eg: CompassDirection.East
     */
    //% blockId=blocks_print block="print %text|of %block|at %position=positions_pos|along %direction"
    //% block.shadow=halisoncode_block group="Without a robot" weight=47
    export async function printAsync(text: string, block: number, position: Position, direction: CompassDirection): Promise<void> {
        const p = await position.toWorldAsync();
        await agent.call("blocks.print", [text, block, p.x, p.y, p.z, direction]);
    }

    /**
     * True if the block at a position is of this kind, as MakeCode's test for block. It reads your own world, in
     * loaded chunks only, and looks at the kind of block, not its state: water of any depth is water.
     * For example: if test for lava at ~0 ~-1 ~0, say "Hot!" to warn yourself before you step on lava.
     * @param block the kind of block, eg: Block.Stone
     * @param position where to look
     */
    //% blockId=blocks_test_for_block block="test for %block|at %position=positions_pos"
    //% block.shadow=halisoncode_block weight=87
    export async function testForBlockAsync(block: number, position: Position): Promise<boolean> {
        const p = await position.toWorldAsync();
        return agent.call("blocks.testForBlock", [block, p.x, p.y, p.z]);
    }

    /**
     * A block from its name: a Java id such as "oak_planks" or "minecraft:oak_planks", or a name from the block list
     * such as "OakPlanks". A name that is no block stops the program with an error.
     * For example: place block named "glass" at ~0 ~0 ~2 to use a block whose name you got from chat.
     * @param name the name, eg: "stone"
     */
    //% blockId=blocks_block_by_name block="block named %name"
    //% weight=62
    export function blockByNameAsync(name: string): Promise<number> {
        return agent.call("blocks.blockByName", [name]);
    }
}

namespace pxsim.shapes {
    /**
     * A straight line of blocks from one position to another, both ends included.
     * For example: line of oak fence from ~0 ~0 ~0 to ~10 ~0 ~0 makes a fence 11 blocks long towards the east.
     * @param block the block, eg: Block.Stone
     * @param from where the line starts
     * @param to where the line ends
     */
    //% blockId=shapes_line block="line of %block|from %from=positions_pos|to %to=positions_pos"
    //% block.shadow=halisoncode_block weight=90
    export async function lineAsync(block: number, from: Position, to: Position): Promise<void> {
        const p = await from.toWorldAsync();
        const q = await to.toWorldAsync();
        await agent.call("shapes.line", [block, p.x, p.y, p.z, q.x, q.y, q.z]);
    }

    /**
     * A circle of blocks around a centre, flat across an axis (Y lies on the ground). Replace fills it, Outline sets
     * only the ring, Hollow sets the ring and clears the inside.
     * For example: circle of stone with radius 5 around Y and outline makes a flat ring on the ground for an arena.
     * @param block the block, eg: Block.Stone
     * @param center the centre
     * @param radius 1 to 32, eg: 5
     * @param orientation the axis the circle goes around, eg: Axis.Y
     * @param operator how to fill, eg: ShapeOperation.Replace
     */
    //% blockId=shapes_circle block="circle of %block|center %center=positions_pos|radius %radius|around %orientation|%operator"
    //% block.shadow=halisoncode_block radius.min=1 radius.max=32 weight=89
    export async function circleAsync(block: number, center: Position, radius: number, orientation: Axis, operator: ShapeOperation): Promise<void> {
        const p = await center.toWorldAsync();
        await agent.call("shapes.circle", [block, p.x, p.y, p.z, radius, orientation, operator]);
    }

    /**
     * A ball of blocks around a centre. Replace fills it, Outline sets only the shell, Hollow sets the shell and
     * clears the inside. A radius above 15 is more than 32768 blocks and ends the program.
     * For example: sphere of glass with radius 6 and hollow makes a glass bubble you can live in under water.
     * @param block the block, eg: Block.Stone
     * @param center the centre
     * @param radius 1 to 15, eg: 5
     * @param operator how to fill, eg: ShapeOperation.Replace
     */
    //% blockId=shapes_sphere block="sphere of %block|center %center=positions_pos|radius %radius|%operator"
    //% block.shadow=halisoncode_block radius.min=1 radius.max=15 weight=88
    export async function sphereAsync(block: number, center: Position, radius: number, operator: ShapeOperation): Promise<void> {
        const p = await center.toWorldAsync();
        await agent.call("shapes.sphere", [block, p.x, p.y, p.z, radius, operator]);
    }

    /**
     * A maze with exactly one way between any two places in it: walls 2 blocks high on a floor, with the entrance on
     * the north side and the exit on the south side. It goes east (width) and south (length) from the corner. The
     * corner is at foot height, like a fill's corner: the walls stand on that layer and the floor replaces the ground
     * one block below it, so pos(0, 0, 0) builds on the ground you stand on. An even width or length builds one block less. The same seed always builds the
     * same maze; without a seed it is a new one each time. Follow the floor block with agent follow path.
     * For example: build a maze at ~2 ~0 ~0 with width 11 and length 11, then let your robot solve it with agent follow path.
     * @param corner the north-west corner at foot height (the floor goes one block below)
     * @param width 5 to 32 blocks, eg: 15
     * @param length 5 to 32 blocks, eg: 15
     * @param wall the wall block, eg: Block.StoneBricks
     * @param floor the floor block, eg: Block.OakPlanks
     * @param seed the maze number, eg: 42
     */
    //% blockId=shapes_maze block="maze at %corner=positions_pos|width %width|length %length|walls of %wall|floor of %floor||seed %seed"
    //% wall.shadow=halisoncode_block floor.shadow=halisoncode_block width.min=5 width.max=32 length.min=5 length.max=32 weight=87
    export async function mazeAsync(corner: Position, width: number, length: number, wall: number, floor: number, seed?: number): Promise<void> {
        const p = await corner.toWorldAsync();
        const args = [p.x, p.y, p.z, width, length, wall, floor];
        if (seed !== undefined) args.push(seed);
        await agent.call("shapes.maze", args);
    }
}

namespace pxsim.builder {
    // CompassDirection clockwise from north, as x and z steps.
    const STEPS = [[0, -1], [1, 0], [0, 1], [-1, 0]];

    // The builder lives in the editor: only where it starts (your feet) and what it builds ask the game.
    async function state(): Promise<{ at: Position, facing: number, marks: Position[] }> {
        const b = board().builder;
        if (!b.at) b.at = await positions.create(0, 0, 0).toWorldAsync();
        return b;
    }

    /**
     * Put the builder at a position. It starts at your feet facing south; it is invisible and never touches blocks
     * when it moves.
     * For example: builder teleport to ~0 ~0 ~5 to start a wall five blocks south of you instead of at your feet.
     * @param position where to go
     */
    //% blockId=builder_teleport_to block="builder teleport to %position=positions_pos"
    //% weight=100
    export async function teleportToAsync(position: Position): Promise<void> {
        const b = board().builder;
        b.at = await position.toWorldAsync();
    }

    /**
     * Move the builder, relative to the way it faces.
     * For example: builder move forward by 3 between each builder place to put pillars three blocks apart.
     * @param direction which way, eg: SixDirection.Forward
     * @param steps how many blocks, eg: 1
     */
    //% blockId=builder_move block="builder move %direction|by %steps"
    //% weight=99
    export async function moveAsync(direction: SixDirection, steps: number): Promise<void> {
        const b = await state();
        if (direction === SixDirection.Up || direction === SixDirection.Down) {
            b.at = new Position(b.at.x, b.at.y + (direction === SixDirection.Up ? steps : -steps), b.at.z);
            return;
        }
        const turn = direction === SixDirection.Back ? 2 : direction === SixDirection.Left ? 3 : direction === SixDirection.Right ? 1 : 0;
        const step = STEPS[(b.facing + turn) % 4];
        b.at = new Position(b.at.x + step[0] * steps, b.at.y, b.at.z + step[1] * steps);
    }

    /**
     * Turn the builder left or right.
     * For example: repeat builder move forward by 5 and builder turn right 4 times to walk the builder round a square.
     * @param direction which way, eg: TurnDirection.Left
     */
    //% blockId=builder_turn block="builder turn %direction"
    //% weight=98
    export function turn(direction: TurnDirection): void {
        const b = board().builder;
        b.facing = (b.facing + (direction === TurnDirection.Left ? 3 : 1)) % 4;
    }

    /**
     * Make the builder face a compass direction.
     * For example: builder face east before you start, so your bridge always goes east, whichever way you look.
     * @param direction which way, eg: CompassDirection.North
     */
    //% blockId=builder_face block="builder face %direction"
    //% weight=97
    export function face(direction: CompassDirection): void {
        board().builder.facing = direction;
    }

    /**
     * Remember where the builder is. Line and fill go from the last mark to the builder.
     * For example: builder place mark, move the builder 6 forward, then builder line from mark to lay a row of 7 blocks.
     */
    //% blockId=builder_mark block="builder place mark"
    //% weight=96
    export async function markAsync(): Promise<void> {
        const b = await state();
        b.marks.push(b.at);
    }

    /**
     * Where the builder is.
     * For example: use builder position in place to put a torch exactly where the builder stopped.
     */
    //% blockId=builder_position block="builder position"
    //% weight=95
    export async function positionAsync(): Promise<Position> {
        return (await state()).at;
    }

    /**
     * Place a block where the builder is.
     * For example: builder place gold block after each builder move forward by 2 to make a dotted golden path.
     * @param block the block, eg: Block.Stone
     */
    //% blockId=builder_place block="builder place %block"
    //% block.shadow=halisoncode_block weight=94
    export async function placeAsync(block: number): Promise<void> {
        const b = await state();
        await blocks.placeAsync(block, b.at);
    }

    /**
     * A line of blocks from the last mark to the builder. Without a mark it starts where the builder is.
     * For example: set a mark, move the builder 8 up, and builder line from mark with ladder makes a tall ladder.
     * @param block the block, eg: Block.Stone
     */
    //% blockId=builder_line block="builder line from mark with %block"
    //% block.shadow=halisoncode_block weight=93
    export async function lineAsync(block: number): Promise<void> {
        const b = await state();
        await shapes.lineAsync(block, b.marks[b.marks.length - 1] || b.at, b.at);
    }

    /**
     * Fill the box between the last mark and the builder. Without a mark it fills where the builder is.
     * For example: set a mark, move the builder 5 forward and 5 right, then builder fill from mark with planks for a floor.
     * @param block the block, eg: Block.Stone
     * @param operator how to fill, eg: FillOperation.Replace
     */
    //% blockId=builder_fill block="builder fill from mark with %block|%operator"
    //% block.shadow=halisoncode_block weight=92
    export async function fillAsync(block: number, operator: FillOperation): Promise<void> {
        const b = await state();
        await blocks.fillAsync(block, b.marks[b.marks.length - 1] || b.at, b.at, operator);
    }
}

namespace pxsim.console {
    /**
     * Write a line in the simulator
     * For example: say how many blocks your robot has mined after each step, so you can follow the program in the simulator.
     */
    //% blockId=console_say block="say %text"
    export function log(text: string): void {
        board().log(`say: ${text}`);
    }
}

namespace pxsim.control {
    /**
     * Run code at the same time as the rest of the program, for example to let a second robot work while the first
     * one does something else. Each robot does one thing at a time; give each robot its own run in parallel.
     * For example: put robot Miner digging in one run in parallel and robot Kintro building in another, so both work at once.
     * @param handler the code to run
     */
    //% blockId=control_run_in_parallel block="run in parallel"
    //% handlerStatement=1 blockNamespace=robots weight=80
    export function runInParallel(handler: RefAction): void {
        thread.runInBackground(handler);
    }
}

// Issue #215, names and block texts as in MakeCode for Minecraft. Both use pxt's own fibers, like runInParallel: a
// pause only holds the code that awaits it, and Stop kills the runtime, so a pause or loop that is waiting never resumes.
namespace pxsim.loops {
    /**
     * Pause this part of the program for some milliseconds (1000 ms is one second). Code in run in parallel and in
     * other forever loops keeps running.
     * For example: pause (ms) 1000 between each block your robot places, so you can watch the tower grow one second at a time.
     * @param ms how long to pause, in milliseconds, eg: 100
     */
    //% blockId=loops_pause block="pause (ms) %ms"
    //% weight=99
    export function pauseAsync(ms: number): Promise<void> {
        return new Promise<void>(resolve => runtime.schedule(resolve, ms));
    }

    /**
     * Run code over and over again, at the same time as the rest of the program, until the program is stopped.
     * For example: in forever, check if it is raining and let your robot close the barn door when it is.
     * @param handler the code to repeat
     */
    //% blockId=loops_forever block="forever"
    //% afterOnStart=true blockAllowMultiple=1 weight=100
    export function forever(handler: RefAction): void {
        // thread.forever waits 20 ms between rounds, so a loop that never awaits cannot freeze the editor.
        thread.forever(handler);
    }
}
