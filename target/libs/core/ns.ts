/**
 * Robot commands
 */
//% color=#2E7D32 weight=100 icon="\uf1b9"
//% groups='["Movement", "Building", "Inspecting", "Sensors", "Measuring", "Inventory", "Containers", "Crafting", "Feedback"]'
namespace agent {
    /**
     * Why follow path stopped, to compare with what it answers.
     * For example: in an if, compare what agent follow path answers with junction, and turn the robot before you follow on.
     * @param stop the reason, eg: PathStop.Junction
     */
    //% shim=TD_ID blockId=agent_path_stop block="%stop"
    //% group="Movement" weight=93
    export function pathStop(stop: PathStop): number {
        return stop;
    }

    /**
     * A liquid, to compare with what detect liquid answers.
     * For example: in an if, check whether agent detect liquid forward equals lava, and stop the robot before it walks in.
     * @param liquid the liquid, eg: Liquid.Lava
     */
    //% shim=TD_ID blockId=agent_liquid block="%liquid"
    //% group="Sensors" weight=58
    export function liquid(liquid: Liquid): number {
        return liquid;
    }

    // Issue #433. These actions answer a value, so their own blocks are reporters, and a reporter cannot stand alone
    // under "on start". Each statement block below has the same label and writes the same call (blockAliasFor), so
    // `agent.goHome()` on its own line in JavaScript or Python becomes this block, and the block writes it back. The
    // texts come from the aliased call (also the translations), and JavaScript completion leaves these names out.

    /**
     * Walk or fly to a position by itself, around walls and through wooden doors.
     * For example: agent move to ~10 ~0 ~0 sends the robot ten blocks east, finding its own way around walls.
     * @param position where to go, eg: pos(0, 0, 5)
     */
    //% blockId=agent_move_to_statement block="agent move to %position=positions_pos"
    //% group="Movement" weight=97 blockAliasFor="agent.moveTo"
    export function _moveToStatement(position: Position): void {
        agent.moveTo(position);
    }

    /**
     * Walk or fly home by itself, the same way as move to.
     * For example: put agent go home at the end of your mining program, so the robot walks back by itself when done.
     */
    //% blockId=agent_go_home_statement block="agent go home"
    //% group="Movement" weight=95 blockAliasFor="agent.goHome"
    export function _goHomeStatement(): void {
        agent.goHome();
    }

    /**
     * Walk or fly to another of your robots, the same way as move to, and stop on a free block next to it.
     * For example: agent go to robot Miner makes your robot walk over and stop next to Miner, ready to help.
     * @param robot which of your robots to go to
     */
    //% blockId=agent_go_to_robot_statement block="agent go to %robot=robots_get"
    //% group="Movement" weight=95 blockAliasFor="agent.goToRobot"
    export function _goToRobotStatement(robot: Robot): void {
        agent.goToRobot(robot);
    }

    /**
     * Walk along a path of one kind of block (dirt path, gravel, planks, ...) until it ends or splits.
     * For example: agent follow path of gravel walks the robot along your gravel road until it ends or splits.
     * @param block the path block, eg: Block.Gravel
     * @param side the side to keep to, eg: TurnDirection.Left
     */
    //% blockId=agent_follow_path_statement block="agent follow path||of %block|keep %side"
    //% expandableArgumentMode="enabled"
    //% group="Movement" weight=94 blockAliasFor="agent.followPath"
    export function _followPathStatement(block?: Block, side?: TurnDirection): void {
        agent.followPath(block, side);
    }

    /**
     * Put items from the robot into the container next to it, as a hopper would.
     * For example: after mining, agent store items forward from slot 0 puts everything the robot carries into the chest in front.
     * @param direction where the container is, eg: SixDirection.Forward
     * @param slot robot slot 1 to 27, or 0 for all slots, eg: 0
     */
    //% blockId=agent_store_items_statement block="agent store items %direction|from slot %slot"
    //% slot.min=0 slot.max=27
    //% group="Containers" weight=60 blockAliasFor="agent.storeItems"
    export function _storeItemsStatement(direction: SixDirection, slot: number): void {
        agent.storeItems(direction, slot);
    }

    /**
     * Take items from one stack in the container next to the robot.
     * For example: agent take items forward from slot 1 amount 16 takes 16 items from the first stack of the chest in front.
     * @param direction where the container is, eg: SixDirection.Forward
     * @param slot container slot, or 0 for the first stack, eg: 0
     * @param count how many at most, eg: 64
     */
    //% blockId=agent_take_items_statement block="agent take items %direction|from slot %slot|amount %count"
    //% slot.min=0 slot.max=54 count.min=1 count.max=64
    //% group="Containers" weight=59 blockAliasFor="agent.takeItems"
    export function _takeItemsStatement(direction: SixDirection, slot: number, count: number): void {
        agent.takeItems(direction, slot, count);
    }

    /**
     * Take one kind of item from any slot of the container next to the robot.
     * For example: agent take from forward item cobblestone amount 32 fetches 32 cobblestone from the chest before the robot builds.
     * @param direction where the container is, eg: SixDirection.Forward
     * @param item what to take, eg: Item.Cobblestone
     * @param count how many at most, eg: 64
     */
    //% blockId=agent_take_item_statement block="agent take from %direction|item %item|amount %count"
    //% item.shadow=halisoncode_item count.min=1 count.max=64
    //% group="Containers" weight=58 blockAliasFor="agent.takeItem"
    export function _takeItemStatement(direction: SixDirection, item: number, count: number): void {
        agent.takeItem(direction, item, count);
    }

    /**
     * Craft an item from the robot's own inventory, like a player.
     * For example: when the robot has oak logs, agent craft oak planks amount 4 turns them into planks to build with.
     * @param item what to make, eg: Item.OakPlanks
     * @param count how many at least, eg: 4
     */
    //% blockId=agent_craft_statement block="agent craft %item|amount %count"
    //% item.shadow=halisoncode_item count.min=1 count.max=64
    //% group="Crafting" weight=54 blockAliasFor="agent.craft"
    export function _craftStatement(item: number, count: number): void {
        agent.craft(item, count);
    }

    /**
     * Cut stone with the stonecutter next to the robot, from the robot's own inventory.
     * For example: with a stonecutter next to it, agent stonecut stone bricks amount 4 makes stone bricks from the robot's stone.
     * @param item what to make, eg: Item.StoneBricks
     * @param count how many at least, eg: 4
     */
    //% blockId=agent_stonecut_statement block="agent stonecut %item|amount %count"
    //% item.shadow=halisoncode_item count.min=1 count.max=64
    //% group="Crafting" weight=52 blockAliasFor="agent.stonecut"
    export function _stonecutStatement(item: number, count: number): void {
        agent.stonecut(item, count);
    }
}

/**
 * You, the player who runs the program (issue #26)
 */
//% color=#1565C0 weight=97 icon=""
namespace player {
}

/**
 * The time and weather where you are (issue #87)
 */
//% color=#F9A825 weight=92 icon=""
namespace gameplay {
}

/**
 * Your other robots, by name (issue #141). agent is your default robot.
 */
//% color=#558B2F weight=95 icon="\uf0c0"
namespace robots {
}

/**
 * Named signals to and from other mods on the server, or from /halisoncode signal (issue #249)
 */
//% color=#E65100 weight=85 icon="\uf1eb"
namespace signals {
}

/**
 * Positions in the world
 */
//% color=#00838F weight=90 icon=""
namespace positions {
}

// The MakeCode globals. They carry the blocks, so pasted `pos(0, 0, 1)` lines decompile to blocks.

/**
 * A position relative to your feet, with world axes: x east, y up, z south. Like ~ in commands.
 * For example: use ~0 ~3 ~0 in place to put a block three blocks above your feet, wherever you stand.
 * @param x blocks east, eg: 0
 * @param y blocks up, eg: 0
 * @param z blocks south, eg: 0
 */
//% blockId=positions_pos block="~%x|~%y|~%z" blockNamespace=positions
//% inlineInputMode=inline weight=100
function pos(x: number, y: number, z: number): Position {
    return positions.create(x, y, z);
}

/**
 * A position that turns with you: x to your left, y up, z forward. Like ^ in commands.
 * For example: use ^0 ^0 ^2 in place to put a block two steps in front of you, whichever way you face.
 * @param x blocks to the left, eg: 0
 * @param y blocks up, eg: 0
 * @param z blocks forward, eg: 0
 */
//% blockId=positions_pos_local block="^%x|^%y|^%z" blockNamespace=positions
//% inlineInputMode=inline weight=99
function posLocal(x: number, y: number, z: number): Position {
    return positions.createLocal(x, y, z);
}

/**
 * A position from where you stand and face, as MakeCode's camera position: x to your right, y up, z forward. Looking
 * up or down does not change it. The same place as posLocal with x to the left.
 * For example: use camera 1 0 3 in place to put a block three steps ahead and one to your right.
 * @param x blocks to the right, eg: 0
 * @param y blocks up, eg: 0
 * @param z blocks forward, eg: 0
 */
//% blockId=positions_pos_camera block="camera %x|%y|%z" blockNamespace=positions
//% inlineInputMode=inline weight=97
function posCamera(x: number, y: number, z: number): Position {
    return positions.createLocal(-x, y, z);
}

/**
 * A fixed position in the world.
 * For example: use world 100 64 -20 in agent move to so the robot always walks to the same village well.
 * @param x world x, eg: 0
 * @param y world y, eg: 64
 * @param z world z, eg: 0
 */
//% blockId=positions_world block="world %x|%y|%z" blockNamespace=positions
//% inlineInputMode=inline weight=98
function world(x: number, y: number, z: number): Position {
    return positions.createWorld(x, y, z);
}

/**
 * A random block position in the box between two corners. The same as positions.random.
 */
function randpos(from: Position, to: Position): Position {
    return positions.random(from, to);
}

/**
 * An invisible builder that moves around and builds lines and boxes (issue #90)
 */
//% color=#AD1457 weight=75 icon=""
namespace builder {
}

/**
 * Lines, circles, spheres and mazes of blocks (issues #90 and #182)
 */
//% color=#6A1B9A weight=70 icon=""
namespace shapes {
}

/**
 * Text output in the simulator
 */
//% color=#455A64 weight=50
namespace console {
}

/**
 * Blocks and items as numbers, and filling a box with blocks
 */
//% color=#6D4C41 weight=80 icon=""
namespace blocks {
    /**
     * An item (or block) for the calls that take items: chests, crafting, setItem.
     * @param item the item, eg: Item.Coal
     */
    //% shim=TD_ID blockId=halisoncode_item block="%item" blockHidden=true
    //% item.fieldEditor="gridpicker" item.fieldOptions.hasSearchBar=true
    //% item.fieldOptions.columns=3 item.fieldOptions.width=360 item.fieldOptions.maxRows=8
    export function item(item: Item): number {
        return item;
    }

    /**
     * A block as a number. Programs that pass Block.Stone where an item is wanted show this block.
     * @param block the block, eg: Block.Stone
     */
    //% shim=TD_ID blockId=halisoncode_block block="%block" blockHidden=true
    export function block(block: Block): number {
        return block;
    }

    /**
     * A block from its number, as MakeCode's block by id: the old Minecraft id, such as 5 for planks. The number is
     * only checked when a call uses it; one with no Java block stops the program with an error.
     * For example: place block by id 20 at ~0 ~0 ~2 to place glass by its number from an old tutorial.
     * @param id the block's number, eg: 1
     */
    //% blockId=blocks_block_by_id block="block by id %id"
    //% weight=63
    export function blockById(id: number): number {
        return id;
    }

    /**
     * A block with a data value, as MakeCode's block with data: data picks the variant, such as 1 for spruce planks.
     * A data value with no Java block stops the program with an error when a call uses it.
     * For example: place oak planks with data 2 at ~0 ~0 ~2 to place birch planks.
     * @param block the block, eg: Block.OakPlanks
     * @param data the variant, eg: 0
     */
    //% blockId=blocks_block_with_data block="%block=halisoncode_block|with data %data"
    //% weight=61
    export function blockWithData(block: number, data: number): number {
        return (block & 0xFFFF) | (data << 16);
    }

    /**
     * A redstone repeater that sends its signal towards a direction, as MakeCode's repeater. The delay is 1 to 4
     * redstone ticks. Place it with place or fill, by your robot or without one.
     * For example: place repeater towards east with delay 2 at ~1 ~0 ~0 to slow a redstone line down.
     * @param direction where the signal goes, eg: CompassDirection.East
     * @param delay 1 to 4, eg: 1
     */
    //% blockId=blocks_repeater block="repeater towards %direction|delay %delay"
    //% delay.min=1 delay.max=4 weight=60
    export function repeater(direction: CompassDirection, delay: number): number {
        const d = Math.max(1, Math.min(4, Math.round(delay)));
        return Block.Repeater | (((direction & 3) | ((d - 1) << 2)) << 16);
    }

    /**
     * A redstone comparator that sends its signal towards a direction, as MakeCode's comparator. Compare passes the
     * signal from behind when no side signal is stronger; subtract takes the side signal away from it.
     * For example: place comparator towards north in subtract mode at ~0 ~0 ~1 to read how full a chest behind it is.
     * @param direction where the signal goes, eg: CompassDirection.North
     * @param mode compare or subtract, eg: ComparatorMode.Compare
     */
    //% blockId=blocks_comparator block="comparator towards %direction|mode %mode"
    //% weight=59
    export function comparator(direction: CompassDirection, mode: ComparatorMode): number {
        return Block.Comparator | (((direction & 3) | (mode == ComparatorMode.Subtract ? 4 : 0)) << 16);
    }

    /**
     * A lever on the top, side or bottom of a block, as MakeCode's lever. A lever needs the block it hangs on.
     * For example: place lever on a side, facing south at ~0 ~1 ~1 to put a switch on the wall in front of you.
     * @param position where the lever hangs and which way it points, eg: LeverPosition.BlockTopPointsSouthWhenOff
     */
    //% blockId=blocks_lever block="lever %position"
    //% weight=58
    export function lever(position: LeverPosition): number {
        return Block.Lever | ((position & 7) << 16);
    }
}

// Issue #221. MakeCode Python turns `assert x, "text"` into control.assert and `raise Error("text")` into control.fail,
// so these names make both compile. Both throw like JavaScript `throw`: a try/catch catches the text, and with none
// the program ends with the text in a dialog (debug mode also marks the line or block).
namespace control {
    /**
     * Stop the program with a message when a condition is false, to check that the program did what it should.
     * For example: after the robot builds, check blocks placed = 10 or stop with "Missing blocks!" to test that the wall is complete.
     * @param condition what must be true, eg: true
     * @param message what to show when it is false, eg: "check failed"
     */
    // pxt writes Python calls by name, and `control.assert(...)` is not Python (assert is a keyword). So the block
    // writes control.check (blockAliasFor), and control.assert in JavaScript or Python decompiles to the same block.
    //% blockId=control_assert block="check %condition|or stop with %message"
    //% blockNamespace=logic weight=10 blockAliasFor="control.check"
    export function assert(condition: boolean, message: string): void {
        if (!condition) throw message;
    }

    /**
     * Stop the program with a message when a condition is false, to check that the program did what it should.
     * For example: after the robot builds, check blocks placed = 10 or stop with "Missing blocks!" to test that the wall is complete.
     * @param condition what must be true, eg: true
     * @param message what to show when it is false, eg: "check failed"
     */
    export function check(condition: boolean, message: string): void {
        assert(condition, message);
    }

    /**
     * Stop the program with an error message.
     * For example: in an if, stop with error "No more blocks" when the robot has nothing left to build with, so you know why it stopped.
     * @param message what went wrong, eg: "something went wrong"
     */
    //% blockId=control_fail block="stop with error %message"
    //% blockNamespace=logic weight=9
    export function fail(message: string): void {
        throw message;
    }
}
