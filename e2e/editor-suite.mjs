// Editor test suite (issue #136): drives the Halison Code editor in headless Chromium against the standalone relay.
// Run it with ./gradlew :fabric:26.3:editorTest (not part of `build`). It checks:
//   1. every toolbox block from target/libs/core: JavaScript to Blocks to Python to Blocks to JavaScript, no grey
//      blocks, no changed or lost arguments, and a test program for every block (programs/blocks.mjs);
//   2. small MakeCode-style example programs (programs/examples.mjs) round-trip the same way and run unchanged in the
//      simulator against the relay's fake answers, with the robot log they must produce;
//   3. pause and forever (issue #215): the times in the robot log, a forever that repeats, and Stop during a pause; the
//      robot log keeps its newest 1000 lines (issue #283);
//   4. position math (issue #219): distance, subtract, scale, sort by distance and nearest give the right numbers,
//      the player calls (issue #26) and go to robot (issue #243) send their ops and use the relay's answers; chat and death events (issue #27)
//      run their handlers with the numbers, keep the program running until Stop, and runChatCommand sends nothing;
//      block broken, redstone and day start events (issue #89) run their handlers; a signal runs its handler with its
//      number and signals.send answers false with no other mod (issue #249);
//   5. robot errors and assert (issues #218, #221): a refused command is caught in JavaScript, Python and run in
//      parallel code, and nobody catching it, STOPPED and Stop end the program; assert, raise and throw end it with
//      their message;
//   6. debug mode (issue #217): a breakpoint and a step stop before the next robot command, the variables show, the
//      heartbeat goes on, continue runs to the end, Exit Debug Mode and /robot stop end a stopped program, breakpoints
//      in Python and JavaScript, slow motion gives the normal robot log, and an uncaught robot error or failed assert
//      marks its block;
//   7. saved projects from before commit d506004 (fixtures/) load with their Block values intact, and projects saved by the
//      editor before (issue #357) open, unchanged, and run;
//   8. the Examples gallery (issue #216): a card per example program, in English and Norwegian, that opens its program,
//      with no request to another host;
//   9. branding: the header names Halison Code once, the About box says pxt editor and not Microsoft MakeCode, and a new
//      project opens without the README side panel. Screenshots go to HALISONCODE_SHOTS (default fabric/versions/26.3/build/editor-test);
//  10. MakeCode for Minecraft projects (issue #483) open as new projects from an .mkcd file and from a share link (Import
//      URL, makecode.com answered by the test), with a comment above each line that has a call the editor does not know
//      and a report of those calls.
// The relay token stays in this process (lib/relay.mjs). Output: progress lines, then one summary line.
import { chromium } from "playwright-core";
import { existsSync, mkdirSync, readFileSync, readdirSync, statSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath, pathToFileURL } from "node:url";
import { startRelay, URL_PATTERN } from "./lib/relay.mjs";
import * as editor from "./lib/editor.mjs";
import { BLOCK_PROGRAMS } from "./programs/blocks.mjs";
import { EXAMPLES, galleryCards } from "./programs/examples.mjs";

const here = dirname(fileURLToPath(import.meta.url));
const core = join(here, "..", "target", "libs", "core");
const shots = process.env.HALISONCODE_SHOTS ?? join(here, "..", "fabric", "versions", "26.3", "build", "editor-test");
const port = Number(process.env.HALISONCODE_TEST_PORT ?? 25591);
const failures = [];
const counts = { blocks: 0, programs: 0, fixtures: 0, checks: 0 };

const step = text => console.log(`# ${text}`);
const same = (a, b) => JSON.stringify(a) === JSON.stringify(b);
const fail = (what, why) => {
    failures.push(`${what}: ${why}`);
    console.log(`FAIL ${what}: ${why}`);
};
const check = (ok, what, why) => {
    counts.checks++;
    if (!ok) fail(what, why);
    return ok;
};

/** Every visible blockId declared in the core library: a `//%` comment group with blockId= and without blockHidden. */
export function toolboxBlocks() {
    const ids = [];
    for (const file of ["sims.d.ts", "ns.ts"]) {
        let group = "";
        for (const line of readFileSync(join(core, file), "utf8").split("\n").concat("")) {
            if (line.trim().startsWith("//%")) {
                group += " " + line;
                continue;
            }
            const id = group.match(/blockId=(\w+)/)?.[1];
            if (id && !/blockHidden=true/.test(group)) ids.push(id);
            group = "";
        }
    }
    return ids;
}

// Lines that differ between what went in and what came back, for the failure message.
function changedLines(before, after) {
    const a = before.trim().split("\n").map(l => l.trim());
    const b = after.trim().split("\n").map(l => l.trim());
    const gone = a.filter(l => !b.includes(l));
    const added = b.filter(l => !a.includes(l));
    if (gone.length === 0 && added.length === 0) {
        // Same lines, so the order, indentation or line endings changed: show the first line that differs.
        const x = before.trim().split("\n"), y = after.trim().split("\n");
        const i = x.findIndex((l, k) => l !== y[k]);
        return `line ${i + 1} was ${JSON.stringify(x[i])}, came back as ${JSON.stringify(y[i])}`;
    }
    return `lost or changed: ${JSON.stringify(gone)}; came back as: ${JSON.stringify(added)}`;
}

/** JavaScript to Blocks to Python to Blocks to JavaScript. Returns the block types seen in Blocks. */
async function roundTrip(page, name, js) {
    await editor.toJavaScript(page, true);
    await editor.setSource(page, "ts", js);
    await editor.toBlocks(page);
    const types = await editor.blockTypes(page);
    check((await editor.greyBlocks(page)).length === 0, name, `grey blocks from JavaScript: ${JSON.stringify(await editor.greyBlocks(page))}`);
    const py = await editor.toPython(page);
    await editor.toBlocks(page);
    check((await editor.greyBlocks(page)).length === 0, name, `grey blocks from Python: ${JSON.stringify(await editor.greyBlocks(page))}`);
    const back = await editor.toJavaScript(page);
    check(back.trim() === js.trim(), name, changedLines(js, back));
    return { types, py, back };
}

async function blocksSection(page) {
    const ids = toolboxBlocks();
    step(`${ids.length} toolbox blocks in target/libs/core`);
    const missing = ids.filter(id => !BLOCK_PROGRAMS[id]);
    check(missing.length === 0, "block programs", `no test program in e2e/programs/blocks.mjs for ${missing.join(", ")}`);
    const stale = Object.keys(BLOCK_PROGRAMS).filter(id => !ids.includes(id));
    check(stale.length === 0, "block programs", `programs for blocks that are not in the toolbox: ${stale.join(", ")}`);
    // One program with every block keeps the run short; a failure names the lines (and so the blocks) that changed.
    const js = Object.values(BLOCK_PROGRAMS).join("\n") + "\n";
    const { types, py } = await roundTrip(page, "every block", js);
    for (const id of ids.filter(id => BLOCK_PROGRAMS[id])) {
        if (check(types.includes(id), id, `its program did not make a ${id} block (got ${[...new Set(types)].join(", ")})`)) counts.blocks++;
    }
    check(/agent\.set_item\(/.test(py) && /agent\.find_nearest\(/.test(py), "every block", "Python has no snake_case agent calls");
}

async function examplesSection(page) {
    for (const example of EXAMPLES) {
        step(`example: ${example.name}`);
        const before = failures.length;
        await roundTrip(page, example.name, example.js);
        const log = await editor.run(page, example.log.length);
        check(JSON.stringify(log) === JSON.stringify(example.log), example.name,
            `robot log ${JSON.stringify(log)}, expected ${JSON.stringify(example.log)}`);
        await editor.stop(page);
        if (failures.length === before) counts.programs++;
    }
}

// Issue #215: pause holds only its own code, forever repeats, an empty forever does not hang the page, and Stop ends
// the program in the middle of a pause. Times come from the robot log's own time stamps.
const TIMING = `control.runInParallel(function () {
    for (let index = 0; index < 5; index++) {
        console.log("tick")
        loops.pause(100)
    }
})
control.runInParallel(function () {
    loops.pause(3000)
    console.log("too late")
})
agent.say("start")
loops.pause(1000)
console.log("end")
loops.forever(function () {
})
loops.forever(function () {
    console.log("loop")
    loops.pause(200)
})
`;

async function timingSection(page) {
    step("timing: pause, forever and Stop");
    await editor.toJavaScript(page, true);
    await editor.setSource(page, "ts", TIMING);
    await editor.start(page);
    const started = Date.now();
    let lines = [];
    while (Date.now() - started < 30000 && lines.filter(l => l.endsWith("say: loop")).length < 3) {
        await page.waitForTimeout(100);
        lines = await editor.robotLog(page, true);
    }
    await editor.stop(page);
    // The click reaches the simulator within a few ms; a line already on its way may still land.
    await page.waitForTimeout(200);
    const atStop = await editor.robotLog(page, true);
    // The parallel 3 s pause would have ended by now if Stop had not ended it.
    await page.waitForTimeout(Math.max(0, started + 4000 - Date.now()));
    const after = await editor.robotLog(page, true);
    const ms = line => line && line.slice(0, 12).split(/[:.]/).reduce((t, n, i) => t + Number(n) * [3600000, 60000, 1000, 1][i], 0);
    const text = atStop.map(l => l.slice(13));
    const pauseStart = ms(atStop[text.indexOf("say start: true")]), pauseEnd = ms(atStop[text.indexOf("say: end")]);
    check(pauseEnd - pauseStart >= 950 && pauseEnd - pauseStart <= 1600, "pause",
        `pause(1000) took ${pauseEnd - pauseStart} ms: ${text.join(" | ")}`);
    check(text.slice(0, text.indexOf("say: end")).filter(l => l === "say: tick").length === 5, "pause",
        `run in parallel did not tick 5 times during the pause: ${text.join(" | ")}`);
    // The empty forever runs next to this one, so lines that keep coming also show it does not hang the page.
    check(text.filter(l => l === "say: loop").length >= 3, "forever", `the forever loop did not repeat: ${text.join(" | ")}`);
    check(after.length === atStop.length && !after.some(l => l.endsWith("too late")), "stop",
        `lines after Stop: ${after.slice(atStop.length).join(" | ") || "none"}`);
}

// Issue #283: the robot log keeps its newest 1000 lines.
const LOG_LINES = 1000;
const LOG_LIMIT = `for (let index = 0; index < 1050; index++) {
    console.log("line " + index)
}
console.log("end")
`;

async function logLimitSection(page) {
    step("robot log: the newest 1000 lines stay");
    await editor.toJavaScript(page, true);
    await editor.setSource(page, "ts", LOG_LIMIT);
    await editor.start(page);
    const log = await until(page, () => editor.robotLog(page), lines => lines.includes("say: end"), "the program to log its last line");
    await editor.stop(page);
    check(log.length === LOG_LINES, "log limit", `the robot log has ${log.length} lines, expected ${LOG_LINES}`);
    check(log[0] === "say: line 51" && log[LOG_LINES - 1] === "say: end", "log limit",
        `the robot log goes from "${log[0]}" to "${log[log.length - 1]}", expected the newest lines in order`);
}

// Issue #219: known positions give known answers. pos(0, 64, 0) against a world position goes through
// positions.toWorld, which the standalone relay answers with the same numbers, so it is world 0 64 0 here.
// The relay answers findBounds with two world 0 0 0 corners: a list from the game must keep working Positions.
const POSITION_MATH = `let a = world(0, 64, 0)
let b = world(3, 68, 0)
console.log("distance " + a.distanceTo(b))
console.log("mixed " + pos(0, 64, 0).distanceTo(b))
console.log("subtract " + b.subtract(a).toString())
console.log("scale " + pos(3, -3, 1).scale(0.5).toString())
let list = [world(10, 64, 0), world(1, 64, 0), world(5, 64, 0)]
let sorted = positions.sortByDistance(list, a)
console.log("sorted " + sorted[0].toString() + ", " + sorted[1].toString() + ", " + sorted[2].toString())
console.log("list " + list[0].toString())
console.log("nearest " + positions.nearest(list, world(6, 64, 0)).toString())
let empty: Position[] = []
console.log("empty " + (positions.nearest(empty, a) ? "found" : "none") + " " + positions.sortByDistance(empty, a).length)
let bounds = agent.findBounds(8)
console.log("bounds " + bounds[1].toString() + " " + positions.nearest(bounds, b).toString())
`;
const POSITION_MATH_SAYS = ["distance 5", "mixed 5", "subtract 3 4 0", "scale ~2 ~-2 ~1",
    "sorted 1 64 0, 5 64 0, 10 64 0", "list 10 64 0", "nearest 5 64 0", "empty none 0",
    "bounds 0 0 0 0 0 0"];

async function positionMathSection(page) {
    step("position math: distance, subtract, scale, sort and nearest");
    await editor.toJavaScript(page, true);
    await editor.setSource(page, "ts", POSITION_MATH);
    const says = (await editor.run(page, 2 + POSITION_MATH_SAYS.length)).filter(l => l.startsWith("say: ")).map(l => l.slice(5));
    await editor.stop(page);
    check(JSON.stringify(says) === JSON.stringify(POSITION_MATH_SAYS), "position math",
        `said ${JSON.stringify(says)}, expected ${JSON.stringify(POSITION_MATH_SAYS)}`);
}

// Issue #26: the player calls reach the relay with the robot-less op names and use its answers.
const PLAYER = `player.say("Hi " + player.name())
let where = player.position()
let heading = player.getOrientation()
player.teleport(pos(0, 5, 0))
console.log("at " + where + " facing " + heading)
`;
const PLAYER_LOG = ["connected as standalone", "run 0 started", "player.name : standalone", "player.say Hi standalone: true",
    "player.position : 0,0,0", "player.getOrientation : 0", "positions.toWorld 1 0 5 0: 0,5,0", "player.teleport 0 5 0: true",
    "say: at 0 0 0 facing 0"];

async function playerSection(page) {
    step("player calls: say, name, position, orientation, teleport");
    await setProgram(page, "ts", PLAYER);
    const log = await editor.run(page, PLAYER_LOG.length);
    await editor.stop(page);
    check(JSON.stringify(log) === JSON.stringify(PLAYER_LOG), "player calls", `robot log ${JSON.stringify(log)}, expected ${JSON.stringify(PLAYER_LOG)}`);
}

// Issue #243: go to robot sends the target's name ("" for agent) on the moving robot's command; a named robot's position.
const GO_TO_ROBOT = `let miner = robots.get("Miner")
let met = agent.goToRobot(miner)
let back = miner.goToRobot(robots.get(""))
let minerAt = miner.getPosition()
console.log("met " + met + " " + back + " at " + minerAt)
`;
const GO_TO_ROBOT_LOG = ["connected as standalone", "run 0 started", "goToRobot Miner: true", "Miner: goToRobot : true",
    "Miner: getPosition : 0,0,0", "say: met true true at 0 0 0"];

async function goToRobotSection(page) {
    step("go to robot and a named robot's position");
    await setProgram(page, "ts", GO_TO_ROBOT);
    const log = await editor.run(page, GO_TO_ROBOT_LOG.length);
    await editor.stop(page);
    check(JSON.stringify(log) === JSON.stringify(GO_TO_ROBOT_LOG), "go to robot", `robot log ${JSON.stringify(log)}, expected ${JSON.stringify(GO_TO_ROBOT_LOG)}`);
}

// Issue #27: the standalone relay turns player.say "chat <line>" into that chat line and "die" into a death, for a
// program that subscribed to them. The tick handler keeps sending itself a chat line after the top-level code has
// ended, so the program keeps running on its handlers until Stop; "hello" matches no keyword, so no event comes.
const EVENTS = `let total = 0
player.onChat("tick", function (num1, num2, num3) {
    total += num1
    console.log("tick " + total + " " + num2 + " " + num3)
    loops.pause(300)
    player.say("chat tick 1")
})
player.onDied(function () {
    console.log("died")
})
player.say("chat hello 5")
player.say("die")
player.say("chat tick 1 x -2")
console.log("top level done")
`;
// runChatCommand runs the keyword's handlers and the "*" handlers in the editor only: the relay gets no cmd at all.
const RUN_CHAT = `player.onChat("build", function (num1, num2) {
    console.log("build " + num1 + " " + num2)
})
player.onChat("*", function (num1) {
    console.log("any " + num1)
})
player.runChatCommand("build 4 5abc")
player.runChatCommand("other 7")
console.log("done")
`;

// Issue #89: the standalone relay turns player.say "break <block code>" into a broken block, "redstone" into a signal at
// the robot and "day" into a new day. Stone (1) has no handler, so only the diamond ore (56) handler runs.
const MORE_EVENTS = `blocks.onBlockBroken(Block.DiamondOre, function () {
    console.log("diamond")
})
agent.onRedstonePowered(function () {
    console.log("powered")
})
gameplay.onDayStart(function () {
    console.log("morning")
})
player.say("break 1")
player.say("break 56")
player.say("redstone")
player.say("day")
console.log("top level done")
`;

// Issue #249: the standalone relay turns player.say "signal <name> [number]" into a signal for a program that listens
// for that name. qr-lake has no handler; lamp comes without a number, so its handler gets 0. No other mod listens to
// the standalone relay, so signals.send answers false with a message in the log.
const SIGNALS = `signals.onReceived("qr-forest", function (value) {
    console.log("forest " + value)
})
signals.onReceived("lamp", function (value) {
    console.log("lamp " + value)
})
player.say("signal qr-lake 9")
player.say("signal qr-forest 3")
player.say("signal lamp")
signals.send("lamp-red")
console.log("top level done")
`;

async function eventsSection(page, relay) {
    step("events: on chat command and on player died keep the program running until Stop");
    await setProgram(page, "ts", EVENTS);
    await editor.start(page);
    const started = Date.now();
    let says = [];
    while (Date.now() - started < 30000 && says.filter(l => l.startsWith("say: tick")).length < 3) {
        await page.waitForTimeout(100);
        says = (await editor.robotLog(page)).filter(l => l.startsWith("say: "));
    }
    await editor.stop(page);
    await page.waitForTimeout(200);
    const atStop = await editor.robotLog(page);
    await page.waitForTimeout(2000);
    const after = await editor.robotLog(page);
    const text = atStop.filter(l => l.startsWith("say: ")).map(l => l.slice(5));
    // The handler and the rest of the program run side by side, so only the order of the ticks is fixed.
    check(text.includes("died") && text.includes("top level done") && !text.some(l => l.includes("5"))
        && text.filter(l => l.startsWith("tick")).slice(0, 3).join() === "tick 1 0 -2,tick 2 0 0,tick 3 0 0", "events", `said ${JSON.stringify(text)}`);
    check(after.length === atStop.length, "events", `lines after Stop: ${after.slice(atStop.length).join(" | ") || "none"}`);

    step("events: on block broken, on agent redstone powered and on day start run their handlers");
    await setProgram(page, "ts", MORE_EVENTS);
    await editor.start(page);
    const begun = Date.now();
    let heard = [];
    while (Date.now() - begun < 30000 && heard.length < 4) {
        await page.waitForTimeout(100);
        heard = (await editor.robotLog(page)).filter(l => l.startsWith("say: ")).map(l => l.slice(5));
    }
    await page.waitForTimeout(500);
    heard = (await editor.robotLog(page)).filter(l => l.startsWith("say: ")).map(l => l.slice(5));
    await editor.stop(page);
    // The handlers and the rest of the program run side by side, so only which lines came is checked.
    check(JSON.stringify([...heard].sort()) === JSON.stringify(["diamond", "morning", "powered", "top level done"]), "more events", `said ${JSON.stringify(heard)}`);

    step("events: a signal runs its handler with its number, and signals.send answers false with no other mod");
    await setProgram(page, "ts", SIGNALS);
    await editor.start(page);
    const sent = Date.now();
    let signals = [];
    while (Date.now() - sent < 30000 && signals.filter(l => l.startsWith("say: ")).length < 3) {
        await page.waitForTimeout(100);
        signals = await editor.robotLog(page);
    }
    await page.waitForTimeout(500);
    signals = await editor.robotLog(page);
    await editor.stop(page);
    const signalSays = signals.filter(l => l.startsWith("say: ")).map(l => l.slice(5));
    check(JSON.stringify([...signalSays].sort()) === JSON.stringify(["forest 3", "lamp 0", "top level done"]), "signals", `said ${JSON.stringify(signalSays)}`);
    check(signals.includes("signals.send lamp-red: false")
        && signals.includes("No mod on this server listens for signals, so \"lamp-red\" went nowhere."), "signals", `robot log ${JSON.stringify(signals)}`);

    step("events: run chat command stays in the editor");
    const cmds = relay.cmds();
    await setProgram(page, "ts", RUN_CHAT);
    const log = await editor.run(page, 6);
    await editor.stop(page);
    const said = log.filter(l => l.startsWith("say: ")).map(l => l.slice(5));
    // The keyword's handler and the "*" handler run side by side; runChatCommand waits for both.
    check(JSON.stringify([...said.slice(0, 2)].sort().concat(said.slice(2))) === JSON.stringify(["any 4", "build 4 5", "any 7", "done"]),
        "run chat command", `robot log ${JSON.stringify(log)}`);
    check(cmds > 0 && relay.cmds() === cmds, "run chat command", `the relay got ${relay.cmds() - cmds} cmd messages`);
}

// Issues #218 and #221: the standalone relay refuses say "refuse <CODE>" with that code. A refused command throws into
// the program, a catch takes it and the program goes on; nobody catching it, STOPPED and Stop end the program. A failed
// assert, Python's assert and raise and JavaScript's throw all end the program with their message in a dialog.
const CONNECTED = ["connected as standalone", "run 0 started"];
const REFUSED = code => `say refuse ${code}: ${code}: refused on purpose by the standalone relay`;
const DEBUG_HINT = " (debug mode, the bug button, shows the block or line it came from)";
const ERRORS = [
    {
        name: "caught in JavaScript", lang: "ts",
        src: `try {
    agent.say("refuse OUT_OF_RANGE")
    console.log("not here")
} catch (e) {
    let error: string = e
    console.log("caught " + error.substr(0, error.indexOf(":")))
}
try {
    control.assert(false, "check")
} catch (e) {
    console.log("caught " + e)
}
console.log("after")
`,
        log: [...CONNECTED, REFUSED("OUT_OF_RANGE"), "say: caught OUT_OF_RANGE", "say: caught check", "say: after"],
    },
    {
        name: "caught in Python", lang: "py",
        src: `try:
    agent.say("refuse PROTECTED")
    print("not here")
except:
    print("caught")
try:
    assert 1 == 2, "check"
except:
    print("caught assert")
print("after")
`,
        log: [...CONNECTED, REFUSED("PROTECTED"), "say: caught", "say: caught assert", "say: after"],
    },
    {
        name: "caught in run in parallel", lang: "ts",
        src: `control.runInParallel(function () {
    try {
        agent.say("refuse NO_PERMISSION")
    } catch (e) {
        console.log("caught in parallel")
    }
})
console.log("main goes on")
`,
        log: ["say: main goes on", ...CONNECTED, REFUSED("NO_PERMISSION"), "say: caught in parallel"],
    },
    {
        name: "not caught", lang: "ts",
        src: `agent.move(SixDirection.Forward, 1)
agent.say("refuse OUT_OF_RANGE")
console.log("not here")
`,
        log: [...CONNECTED, "move 0 1: done", REFUSED("OUT_OF_RANGE"), "Robot error: OUT_OF_RANGE: refused on purpose by the standalone relay"],
        dialog: "Robot error OUT_OF_RANGE: refused on purpose by the standalone relay",
    },
    {
        name: "not caught in forever", lang: "ts",
        src: `loops.forever(function () {
    agent.say("refuse PROTECTED")
})
`,
        log: [...CONNECTED, REFUSED("PROTECTED"), "Robot error: PROTECTED: refused on purpose by the standalone relay"],
        dialog: "Robot error PROTECTED: refused on purpose by the standalone relay",
    },
    {
        name: "STOPPED cannot be caught", lang: "ts",
        src: `try {
    agent.say("refuse STOPPED")
} catch (e) {
    console.log("caught")
}
console.log("after")
`,
        log: [...CONNECTED, "Program stopped: The robot was stopped in the game (refused on purpose by the standalone relay)."],
        dialog: "Program stopped The robot was stopped in the game (refused on purpose by the standalone relay).",
    },
    {
        name: "failed assert", lang: "ts",
        src: `control.assert(1 + 1 == 3, "one and one is not three")
console.log("not here")
`,
        log: ["Program error: one and one is not three" + DEBUG_HINT],
        dialog: "Program error one and one is not three" + DEBUG_HINT,
    },
    {
        name: "Python assert", lang: "py",
        src: `x = 2
assert x == 3, "x is not 3"
print("not here")
`,
        log: ["Program error: x is not 3" + DEBUG_HINT],
        dialog: "Program error x is not 3" + DEBUG_HINT,
    },
    {
        name: "Python raise", lang: "py",
        src: `raise ValueError("gave up")
print("not here")
`,
        log: ["Program error: gave up" + DEBUG_HINT],
        dialog: "Program error gave up" + DEBUG_HINT,
    },
    {
        name: "JavaScript throw", lang: "ts",
        src: `throw "gave up"
console.log("not here")
`,
        log: ["Program error: gave up" + DEBUG_HINT],
        dialog: "Program error gave up" + DEBUG_HINT,
    },
];

// Puts a program in the JavaScript or Python editor. Python is reached through Blocks, as roundTrip does.
async function setProgram(page, lang, src) {
    await editor.toJavaScript(page, true);
    await editor.setSource(page, "ts", lang === "ts" ? src : "let x = 0\n");
    if (lang === "py") {
        await editor.toBlocks(page);
        await editor.toPython(page);
        await editor.setSource(page, "py", src);
    }
}

// The dialog the simulator opened (its text, spaces joined), closed again; "" when there is none.
async function closeDialog(page) {
    const dialog = page.locator(".ui.modal:visible, .common-modal:visible").first();
    if (!(await dialog.count())) return "";
    const text = (await dialog.innerText()).replace(/\s+/g, " ").replace(/ Close$/, "").trim();
    await dialog.locator("button:has-text('Close'), .closeIcon").first().click();
    return text;
}

async function errorsSection(page) {
    for (const test of ERRORS) {
        step(`errors: ${test.name}`);
        await setProgram(page, test.lang, test.src);
        const log = await editor.run(page, test.log.length);
        const dialog = await closeDialog(page);
        await editor.stop(page);
        check(JSON.stringify(log) === JSON.stringify(test.log), test.name, `robot log ${JSON.stringify(log)}, expected ${JSON.stringify(test.log)}`);
        check(dialog === (test.dialog ?? ""), test.name, `dialog "${dialog}", expected "${test.dialog ?? ""}"`);
        // Back to an empty program, so the next one starts from JavaScript.
        if (test.lang === "py") {
            await editor.setSource(page, "py", "x = 0\n");
            await editor.toBlocks(page);
        }
    }

    step("errors: Stop cannot be caught");
    await setProgram(page, "ts", `try {
    agent.say("start")
    loops.pause(2000)
    console.log("not here")
} catch (e) {
    console.log("caught")
}
`);
    const started = await editor.run(page, CONNECTED.length + 1);
    await editor.stop(page);
    await page.waitForTimeout(2500);
    check(JSON.stringify(await editor.robotLog(page)) === JSON.stringify(started), "Stop",
        `lines after Stop: ${(await editor.robotLog(page)).slice(started.length).join(" | ") || "none"}`);

    // Issue #9: the standalone relay closes the socket after say "hang up". With nothing waiting on the game, the log
    // says so and no dialog shows; the next Run connects again without a reload. A program that needs the game after
    // the close gets the dialog.
    const HUNG = [...CONNECTED, "say hang up: true", "The connection to the game closed. Press Run to connect again."];
    step("errors: the connection closes while nothing waits on the game");
    await setProgram(page, "ts", `agent.say("hang up")
`);
    const hung = await editor.run(page, HUNG.length);
    let dialog = await closeDialog(page);
    await editor.stop(page);
    check(JSON.stringify(hung) === JSON.stringify(HUNG) && dialog === "", "idle close", `robot log ${JSON.stringify(hung)}, dialog "${dialog}"`);
    step("errors: the next Run connects again");
    await setProgram(page, "ts", `agent.say("again")
`);
    const again = await editor.run(page, CONNECTED.length + 1);
    await editor.stop(page);
    check(JSON.stringify(again) === JSON.stringify([...CONNECTED, "say again: true"]), "reconnect", `robot log ${JSON.stringify(again)}`);
    step("errors: a command after the close gets the dialog");
    await setProgram(page, "ts", `agent.say("hang up")
loops.pause(1500)
agent.say("after")
`);
    const after = await editor.run(page, HUNG.length + 1);
    dialog = await closeDialog(page);
    await editor.stop(page);
    check(after.at(-1) === "Connection to the game closed: Press Run to connect again." && dialog === "Connection to the game closed Press Run to connect again.",
        "command after close", `robot log ${JSON.stringify(after)}, dialog "${dialog}"`);
}

// Issue #217: debug mode (appTheme.debugger) and the main.js patch that makes "Exit Debug Mode" stop the program.
// The breakpoint sits on the say line: the moves before it are done, the say and the turn after it are not sent.
const DEBUG = `let count = 0
for (let index = 0; index < 3; index++) {
    count += 1
    agent.move(SixDirection.Forward, 1)
}
agent.say("done " + count)
agent.turn(TurnDirection.Left)
`;
const DEBUG_START = ["connected as standalone", "run 0 started"];
const DEBUG_MOVES = [...DEBUG_START, "move 0 1: done", "move 0 1: done", "move 0 1: done"];
const DEBUG_LOG = [...DEBUG_MOVES, "say done 3: true", "turn 2: done"];

// Polls until ok(value) and returns the last value. A slow runner gets a generous limit (issue #235); when it runs
// out, the failure names the condition that was not met.
async function until(page, poll, ok, condition, ms = 60000) {
    const deadline = Date.now() + ms;
    let value = await poll();
    while (!ok(value) && Date.now() < deadline) {
        await page.waitForTimeout(100);
        value = await poll();
    }
    if (!ok(value)) fail("debug wait", `${condition}: not within ${ms / 1000} s, last ${JSON.stringify(value)}`);
    return value;
}

async function debugSection(page) {
    // Every message the page sends on the relay socket, without the hello (it holds the token).
    const sent = [];
    page.on("websocket", ws => ws.on("framesent", f => {
        const text = String(f.payload);
        if (!text.includes("\"hello\"")) sent.push(JSON.parse(text));
    }));
    const log = () => editor.robotLog(page);
    const variables = () => page.evaluate(() => document.querySelector(".debugvariables")?.innerText.replace(/\s+/g, " ").trim() ?? "");
    // The toolbar shows Continue as soon as debug mode opens, before the program has run (issue #235), and not every
    // stop highlights a block. pxt's runtime in the simulator knows when the program stands at a breakpoint.
    const stopped = async () => await page.locator(".debugtoolbar .dbg-pause-resume.play").count() > 0
        && await (page.frames().find(f => f.url().includes("simulator"))
            ?.evaluate(() => !!window.pxsim?.runtime?.pausedOnBreakpoint).catch(() => false) ?? false);
    const enter = async () => {
        // pxt restarts the program in debug mode without a new robot log, so the old lines go first.
        await editor.clearLog(page);
        await page.locator("button.debug-button").click();
        await until(page, stopped, s => s, "debug mode stops the program before its first statement");
    };
    const exit = async () => {
        await page.locator(".exit-debugmode-btn").first().click();
        await page.locator(".debugtoolbar").first().waitFor({ state: "detached" });
    };
    const resume = () => page.locator(".debugtoolbar .dbg-pause-resume").click();
    // Some time after the Blocks editor loads a program, pxt saves and type-checks it (debounced), and that save clears
    // the block the debugger marked (issue #235). pxt's tick events show when the type check is done.
    await page.evaluate(() => {
        const tick = pxt.tickEvent;
        window.halisonCodeTicks = [];
        pxt.tickEvent = (id, ...rest) => { window.halisonCodeTicks.push(id); return tick(id, ...rest); };
    });
    const toBlocks = async () => {
        await page.evaluate(() => { window.halisonCodeTicks.length = 0; });
        await editor.toBlocks(page);
        await until(page, () => page.evaluate(() => window.halisonCodeTicks.includes("typecheck.complete")), t => t,
            "the editor saves and type-checks the new blocks");
    };
    const sayBreakpoint = () => page.locator(".blocklyWorkspace g.blocklyBlock[data-id][class^=agent_say] > .blocklyIconGroup").first().click();
    // A breakpoint in the Monaco margin, on the line that starts with `text`.
    const lineBreakpoint = async text => {
        const lines = await page.locator(".monaco-editor:visible .view-line").allInnerTexts();
        const read = () => page.locator(".monaco-editor:visible .view-line").evaluateAll(ls => ls.map(l => l.getBoundingClientRect().top + l.offsetHeight / 2));
        // The editor moves while the debugger panels open; click once the lines stand still.
        let tops = await read();
        for (let last; JSON.stringify(last) !== JSON.stringify(tops); tops = await read()) {
            last = tops;
            await page.waitForTimeout(300);
        }
        const margin = await page.locator(".monaco-editor:visible .glyph-margin").first().boundingBox();
        await page.mouse.click(margin.x + margin.width / 2, tops[lines.findIndex(l => l.trim().startsWith(text))]);
    };

    step("debug mode in Blocks: breakpoint, variables, step, continue");
    await editor.toJavaScript(page, true);
    await editor.setSource(page, "ts", DEBUG);
    await toBlocks();
    await editor.start(page);
    const normal = await until(page, log, l => l.length >= DEBUG_LOG.length, "the normal run logs every line");
    await editor.stop(page);
    check(same(normal, DEBUG_LOG), "debug", `normal run logged ${JSON.stringify(normal)}, expected ${JSON.stringify(DEBUG_LOG)}`);
    await enter();
    check(await page.locator(".debugtoolbar .dbg-step").isVisible(), "debug mode", "no Step button in the debugger toolbar");
    check((await log()).length === 0, "debug mode", `the program did not stop before its first command: ${(await log()).join(" | ")}`);
    await sayBreakpoint();
    await resume();
    const atBreakpoint = await until(page, log, l => l.length >= DEBUG_MOVES.length, "the moves before the breakpoint");
    await until(page, stopped, s => s, "the program stops at the say breakpoint");
    check(same(await log(), DEBUG_MOVES), "breakpoint", `stopped before say with ${JSON.stringify(await log())}, expected ${JSON.stringify(DEBUG_MOVES)}`);
    check(/\bcount: 3\b/.test(await variables()), "variables", `the Variables panel shows "${await variables()}", expected count: 3`);
    const highlighted = await page.evaluate(() => [...document.querySelectorAll(".blocklyPath.pxtRendererHighlight")]
        .map(p => p.closest("g.blocklyBlock").getAttribute("class").split(" ")[0]));
    check(same(highlighted, ["agent_say"]), "breakpoint", `highlighted blocks ${JSON.stringify(highlighted)}, expected the say block`);
    // The heartbeat keeps the run alive while the program stands still (the game ends a run after 10 s without one).
    sent.length = 0;
    // On purpose: 3.5 s in which no command may be sent, then a heartbeat (every 3 s) is waited for if none came yet.
    await page.waitForTimeout(3500);
    await until(page, () => sent.some(m => m.op === "heartbeat"), h => h, "a heartbeat while stopped at the breakpoint");
    check(sent.some(m => m.op === "heartbeat") && !sent.some(m => m.t === "cmd"), "breakpoint",
        `sent while stopped: ${JSON.stringify(sent.map(m => m.op ?? m.t))}, expected a heartbeat and no command`);
    await page.locator(".debugtoolbar .dbg-step").click();
    await until(page, log, l => l.length > atBreakpoint.length, "the step logs the say");
    await until(page, stopped, s => s, "the program stops after one step");
    check(same(await log(), [...DEBUG_MOVES, "say done 3: true"]), "step",
        `one step logged ${JSON.stringify((await log()).slice(atBreakpoint.length))}, expected the say only`);
    await resume();
    const end = await until(page, log, l => l.length >= DEBUG_LOG.length, "continue runs to the end");
    check(same(end, DEBUG_LOG), "continue", `continue logged ${JSON.stringify(end)}, expected ${JSON.stringify(DEBUG_LOG)}`);

    step("debug mode: Exit Debug Mode and /robot stop at a breakpoint");
    await exit();
    // Leaving debug mode clears the Blocks breakpoints (as pxt does), so each session sets its own.
    await enter();
    await sayBreakpoint();
    await resume();
    await until(page, log, l => l.length >= DEBUG_MOVES.length, "the moves before the breakpoint");
    await until(page, stopped, s => s, "the program stops at the say breakpoint");
    sent.length = 0;
    await exit();
    await until(page, () => sent.some(m => m.t === "control" && m.op === "stop"), s => s, "Exit Debug Mode sends stop");
    // On purpose: 1.5 s in which pxt's restart (a start and the commands) would show.
    await page.waitForTimeout(1500);
    check(sent.some(m => m.t === "control" && m.op === "stop") && !sent.some(m => m.t === "cmd" || m.op === "start"), "stop",
        `Exit Debug Mode at a breakpoint sent ${JSON.stringify(sent.map(m => m.op ?? m.t))}, expected stop and nothing else`);
    check(same(await log(), DEBUG_MOVES), "stop", `lines after Exit Debug Mode: ${(await log()).slice(DEBUG_MOVES.length).join(" | ")}`);
    check(await page.locator("button.play-button:not(.disabled)").first().isVisible(), "stop", "Run is not enabled after Exit Debug Mode");
    // A second editor session takes the robot over: the relay sends the same control stop as /robot stop.
    await enter();
    await sayBreakpoint();
    await resume();
    await until(page, log, l => l.length >= DEBUG_MOVES.length, "the moves before the breakpoint");
    await until(page, stopped, s => s, "the program stops at the say breakpoint");
    await page.evaluate(() => new Promise(done => {
        const ws = new WebSocket(`ws://${location.host}/relay`);
        ws.onopen = () => ws.send(JSON.stringify({ t: "hello", token: localStorage.getItem("halisoncode/local_token"), client: "suite", v: 2 }));
        ws.onmessage = () => { ws.close(); done(); };
    }));
    const dialog = page.locator(".ui.modal:visible, .common-modal:visible").first();
    await dialog.waitFor();
    check(/Program stopped/.test(await dialog.innerText()), "robot stop", `dialog at a breakpoint: ${(await dialog.innerText()).replace(/\s+/g, " ")}`);
    await dialog.locator("button:has-text('Close'), .closeIcon").first().click();
    await resume();
    // On purpose: 1.5 s in which a program that went on after the stop would log its say.
    await page.waitForTimeout(1500);
    check(same(await log(), [...DEBUG_MOVES, "Program stopped: Another editor session took over the robot."]), "robot stop",
        `after the stop and Continue: ${JSON.stringify((await log()).slice(DEBUG_MOVES.length))}`);
    await exit();

    // Python and JavaScript: a breakpoint in the margin on the say line, the variables, then Exit Debug Mode.
    for (const lang of ["py", "ts"]) {
        step(`debug mode in ${lang === "py" ? "Python" : "JavaScript"}: breakpoint and variables`);
        if (lang === "py") await editor.toPython(page); else await editor.toJavaScript(page);
        await enter();
        await lineBreakpoint("agent.say");
        await resume();
        await until(page, log, l => l.length >= DEBUG_MOVES.length, `the moves before the ${lang} breakpoint`);
        await until(page, stopped, s => s, `the program stops at the ${lang} breakpoint`);
        check(same(await log(), DEBUG_MOVES), `breakpoint ${lang}`, `stopped before say with ${JSON.stringify(await log())}`);
        check(/\bcount: 3\b/.test(await variables()), `variables ${lang}`, `the Variables panel shows "${await variables()}"`);
        check(await page.locator(".monaco-editor:visible .highlight-statement").count() > 0, `breakpoint ${lang}`, "no highlighted statement");
        await exit();
    }

    step("slow motion: highlights each block and runs to the end");
    await editor.toBlocks(page);
    // New blocks from the source, so no breakpoint is left on them.
    await editor.toJavaScript(page);
    await editor.setSource(page, "ts", DEBUG);
    await toBlocks();
    await enter();
    await page.locator(".debugtoolbar .dbg-trace").click();
    const seen = [];
    const slow = await until(page, async () => {
        const now = await page.evaluate(() => [...document.querySelectorAll(".blocklyPath.pxtRendererHighlight")]
            .map(p => p.closest("g.blocklyBlock").getAttribute("class").split(" ")[0]).join());
        if (now && seen[seen.length - 1] !== now) seen.push(now);
        return log();
    }, l => l.length >= DEBUG_LOG.length, "the slow motion run logs every line");
    check(same(slow, DEBUG_LOG), "slow motion", `logged ${JSON.stringify(slow)}, expected ${JSON.stringify(DEBUG_LOG)}`);
    check(["variables_change", "agent_move", "agent_say", "agent_turn"].every(t => seen.includes(t)), "slow motion",
        `highlighted ${seen.join(" > ")}`);
    // Slow motion off runs the program again from the start at normal speed (pxt does not stop it on start here), so
    // its new log is waited for before Exit Debug Mode.
    await editor.clearLog(page);
    await page.locator(".debugtoolbar .dbg-trace").click();
    await until(page, log, l => l.length >= DEBUG_LOG.length, "slow motion off runs the program again to the end");
    await exit();

    // Issues #218 and #221: in debug mode pxt marks the block an uncaught robot error or a failed assert came from,
    // next to the dialog with its message.
    const uncaught = [
        { name: "robot error", line: `agent.say("refuse OUT_OF_RANGE")`, block: "agent_say",
            dialog: /Robot error\s+OUT_OF_RANGE: refused on purpose/,
            log: [REFUSED("OUT_OF_RANGE"), "Robot error: OUT_OF_RANGE: refused on purpose by the standalone relay"] },
        { name: "assert", line: `control.assert(1 + 1 == 3, "one and one is not three")`, block: "control_assert",
            dialog: /Program error\s+one and one is not three/, log: [`Program error: one and one is not three${DEBUG_HINT}`] },
    ];
    for (const test of uncaught) {
        step(`debug mode: an uncaught ${test.name} marks its block`);
        await editor.toJavaScript(page);
        await editor.setSource(page, "ts", `agent.move(SixDirection.Forward, 1)
${test.line}
agent.turn(TurnDirection.Left)
`);
        await toBlocks();
        await enter();
        await resume();
        const failed = page.locator(".ui.modal:visible, .common-modal:visible").first();
        await failed.waitFor();
        const text = (await failed.innerText()).replace(/\s+/g, " ");
        check(test.dialog.test(text), `debug ${test.name}`, `dialog: ${text}`);
        await failed.locator("button:has-text('Close'), .closeIcon").first().click();
        const marked = await page.evaluate(() => [...document.querySelectorAll(".blocklyPath.pxtRendererHighlight")]
            .map(p => p.closest("g.blocklyBlock").getAttribute("class").split(" ")[0]));
        check(same(marked, [test.block]), `debug ${test.name}`, `highlighted blocks ${JSON.stringify(marked)}, expected ${test.block}`);
        check(same(await log(), [...DEBUG_START, "move 0 1: done", ...test.log]), `debug ${test.name}`, `logged ${JSON.stringify(await log())}`);
        await exit();
    }
}

// Projects saved before commit d506004 have the Block dropdown as a field where the item slot is now an input.
// Each fixture is the main.blocks (and main.ts) such a project saved. It is packed into a project file as editor
// version 0.0.1 saved it (every version before the fix), so loading it runs pxt's upgrade with our blocklyPatch.
const SAVED_BY = "0.0.1";

function projectFile(name, blocks, ts) {
    const config = { name, dependencies: { core: "*" }, description: "", files: ["main.blocks", "main.ts", "README.md"] };
    const files = { "main.blocks": blocks, "main.ts": ts, "README.md": "", "pxt.json": JSON.stringify(config) };
    // pxt reads a project file that starts with "{" as plain JSON (no LZMA); cloudId names our target.
    return JSON.stringify({ meta: { cloudId: "pxt/halisoncode", targetVersions: { target: SAVED_BY }, editor: "blocksprj", name },
        source: JSON.stringify(files) });
}

async function fixturesSection(page) {
    const dir = join(here, "fixtures");
    for (const file of readdirSync(dir).filter(f => f.endsWith(".blocks"))) {
        step(`fixture: ${file}`);
        const before = failures.length;
        const expected = readFileSync(join(dir, file.replace(/[.]blocks$/, ".ts")), "utf8");
        const name = file.replace(/[.]blocks$/, "");
        await editor.dropFile(page, `${name}.mkcd`, projectFile(name, readFileSync(join(dir, file), "utf8"), expected));
        const grey = await editor.greyBlocks(page);
        check(grey.length === 0, file, `grey blocks: ${JSON.stringify(grey)}`);
        const js = await editor.toJavaScript(page);
        check(js.trim() === expected.trim(), file, changedLines(expected, js));
        if (failures.length === before) counts.fixtures++;
    }
}

// Issue #357: a browser that holds projects saved before still shows them on the home screen, and each
// opens in the language it was left in, unchanged, and runs as it did there. The same for their project files. pxt
// finds the projects by the target's id (pxtarget.json), so this fails when a rename changes it.
async function savedProjectsSection(browser, url) {
    const file = "saved-projects.json";
    const saved = JSON.parse(readFileSync(join(here, "fixtures", file), "utf8"));
    const origins = [{ origin: new URL(url).origin, localStorage: [], indexedDB: saved.indexedDB }];
    const context = await browser.newContext({ locale: "en-US", viewport: { width: 1280, height: 800 }, storageState: { cookies: [], origins } });
    const page = await context.newPage();
    page.setDefaultTimeout(60000);
    const headers = async () => {
        const { origins: [now] } = await context.storageState({ indexedDB: true });
        const stores = now.indexedDB.find(db => db.name === saved.indexedDB[0].name)?.stores ?? [];
        return Object.fromEntries((stores.find(s => s.name === "headers")?.records ?? []).map(r => [r.value.id, r.value]));
    };
    const home = async () => {
        await page.goto("about:blank");
        await page.goto(url);
        await page.locator(".newprojectcard").first().waitFor();
    };
    await home();
    const names = saved.projects.map(p => p.name).sort();
    const ids = Object.fromEntries(saved.indexedDB[0].stores.find(s => s.name === "headers").records.map(r => [r.value.name, r.value.id]));
    const shown = (await editor.projects(page)).sort();
    check(same(shown, names), file, `projects on the home screen ${JSON.stringify(shown)}, expected ${JSON.stringify(names)}`);
    for (const p of saved.projects) {
        for (const how of ["opened", "imported"]) {
            step(`saved before: ${p.name}, ${how}`);
            const before = failures.length;
            const what = `${file}: ${p.name} ${how}`;
            if (how === "imported") await home();
            const got = await editor.openSaved(page, p.name, p.view, how === "imported" ? Buffer.from(p.mkcd.base64, "base64") : undefined);
            if (p.view === "blocks") {
                // Sorted: a saved workspace lists its stacks in another order than the fresh conversion the fixture was read from.
                check(same([...got].sort(), [...p.blocks].sort()), what, `blocks ${JSON.stringify(got)}, expected ${JSON.stringify(p.blocks)}`);
                const grey = await editor.greyBlocks(page);
                check(grey.length === 0, what, `grey blocks: ${JSON.stringify(grey)}`);
            } else {
                check(got === p.text, what, changedLines(p.text, got));
            }
            const log = await editor.run(page, p.log.length);
            check(same(log, p.log), what, `logged ${JSON.stringify(log)}, expected ${JSON.stringify(p.log)}`);
            await editor.stop(page);
            // Not for the opened one: the look in JavaScript becomes the project's saved view, which is checked below.
            if (p.view === "blocks" && how === "imported") {
                const main = saved.indexedDB[0].stores.find(s => s.name === "texts").records.find(r => r.value.id === ids[p.name]).value.files["main.ts"];
                const js = await editor.toJavaScript(page);
                check(js.trim() === main.trim(), what, changedLines(main, js));
            }
            if (failures.length === before) counts.fixtures++;
        }
        await home();
    }
    const now = await headers();
    for (const { value: was } of saved.indexedDB[0].stores.find(s => s.name === "headers").records) {
        for (const key of ["name", "editor", "target", "path"]) {
            check(now[was.id]?.[key] === was[key], file, `${was.name}: ${key} is ${now[was.id]?.[key]}, was ${was[key]}`);
        }
    }
    await context.close();
}

// Issue #483: MakeCode for Minecraft projects. The file's has getItemDetail and FORWARD, calls this editor does not
// know; the link's has only calls it knows.
const MINECRAFT_JS = `player.onChat("square", function () {
    agent.getItemDetail(1)
    for (let index = 0; index < 4; index++) {
        agent.move(FORWARD, 3)
        agent.turn(TurnDirection.Right)
    }
})
`;
const MINECRAFT_KNOWN_JS = `player.onChat("square", function () {
    for (let index = 0; index < 4; index++) {
        agent.move(SixDirection.Forward, 3)
        agent.turn(TurnDirection.Right)
    }
})
`;
const SHARE_ID = "_HalisonTest1";

function minecraftFiles(name, js) {
    return {
        "pxt.json": JSON.stringify({ name, dependencies: { core: "*", builder: "*" }, files: ["main.blocks", "main.ts", "README.md"],
            targetVersions: { target: "1.5.58", pxt: "6.4.26" }, preferredEditor: "blocksprj" }),
        // A block type only MakeCode for Minecraft has: the import leaves MakeCode's blocks out.
        "main.blocks": '<xml xmlns="https://developers.google.com/blockly/xml"><block type="minecraftOnlyBlock" x="0" y="0"></block></xml>',
        "main.ts": js,
        "README.md": " ",
    };
}

async function importSection(browser, url) {
    const context = await browser.newContext({ locale: "en-US", viewport: { width: 1280, height: 800 } });
    const page = await context.newPage();
    page.setDefaultTimeout(60000);
    const asked = [];
    await context.route("https://makecode.com/api/**", route => {
        const path = new URL(route.request().url()).pathname;
        asked.push(path);
        const body = path === `/api/${SHARE_ID}` ? { kind: "script", shortid: SHARE_ID, name: "Square from a link", target: "minecraft", editor: "blocksprj" }
            : path === `/api/${SHARE_ID}/text` ? minecraftFiles("Square from a link", MINECRAFT_KNOWN_JS) : undefined;
        return body ? route.fulfill({ json: body, headers: { "Access-Control-Allow-Origin": "*" } }) : route.fulfill({ status: 404, json: {} });
    });
    const home = async () => {
        await page.goto("about:blank");
        await page.goto(url);
        await page.locator(".newprojectcard").first().waitFor();
    };
    // The report, then the project in JavaScript with a comment above each line that has an unknown call.
    const imported = async (name, how, unknown) => {
        const what = `import ${how}`;
        const report = page.locator(".halisoncode-import-report");
        await report.waitFor();
        const text = (await report.innerText()).replace(/\s+/g, " ");
        await page.screenshot({ path: join(shots, `import-${how}.png`) });
        const listed = unknown ? /agent\.getItemDetail line 2\b/.test(text) && /FORWARD line 4\b/.test(text) : /uses only calls that Halison Code knows/.test(text);
        check(listed && !/agent\.move|agent\.turn|player\.onChat/.test(text), what, `report: ${text}`);
        await report.locator("button").click();
        await editor.settle(page, () => page.locator("#fileNameInput2").first().inputValue(), n => n === name, `project ${name}`);
        await page.locator("#editortoggle .javascript-menuitem.selected").first().waitFor();
        const js = await editor.settle(page, () => editor.source(page, "ts"), t => t.trim().length > 0, `JavaScript of ${name}`);
        const marks = unknown ? ["// Halison Code does not know agent.getItemDetail", "// Halison Code does not know FORWARD", "agent.move(FORWARD, 3)"] : [];
        for (const line of [...marks, "agent.turn(TurnDirection.Right)"]) check(js.includes(line), what, `JavaScript has no "${line}":\n${js}`);
        check(unknown || !js.includes("Halison Code does not know"), what, `a known call is marked:\n${js}`);
    };

    step("import: the home screen's Import offers a file and a share link");
    await home();
    await page.locator(".import-dialog-btn").first().click();
    const cards = (await page.locator(".importdialog .ui.card, .importdialog .card").allInnerTexts()).join(" ").replace(/\s+/g, " ");
    check(/Import File/.test(cards) && /Import URL/.test(cards) && /MakeCode for Minecraft share link/.test(cards), "import dialog", `cards: ${cards}`);
    await page.keyboard.press("Escape");

    step("import: a MakeCode for Minecraft .mkcd file");
    const bytes = await page.evaluate(async files => [...await pxt.lzmaCompressAsync(JSON.stringify({
        meta: { cloudId: "pxt/minecraft", editor: "blocksprj", name: "Square from a file" }, source: JSON.stringify(files) }))],
        minecraftFiles("Square from a file", MINECRAFT_JS));
    await editor.drop(page, "Square from a file.mkcd", Buffer.from(bytes));
    await imported("Square from a file", "file", true);

    step("import: a MakeCode for Minecraft share link");
    await home();
    await page.locator(".import-dialog-btn").first().click();
    await page.getByText("Import URL...", { exact: true }).click();
    await page.locator("#selectUrlToOpenInput").fill(`https://minecraft.makecode.com/${SHARE_ID}`);
    await page.locator(".button.approve").first().click();
    await imported("Square from a link", "link", false);
    // Every call known: Blocks converts it, with no grey block.
    await editor.toBlocks(page);
    const types = await editor.blockTypes(page);
    check(types.includes("agent_move") && types.includes("player_on_chat"), "import link", `blocks ${JSON.stringify(types)}`);
    const grey = await editor.greyBlocks(page);
    check(grey.length === 0, "import link", `grey blocks: ${JSON.stringify(grey)}`);
    check(same([...asked].sort(), [`/api/${SHARE_ID}`, `/api/${SHARE_ID}/text`]), "import link", `makecode.com asked for ${JSON.stringify(asked)}`);
    await context.close();
}

// Issue #216: the home screen's Examples gallery has one card per tested program (EXAMPLES reads its programs from the
// gallery's pages), each card opens a project with that program, the Norwegian cards show with ?lang=nb, and no
// request leaves the relay. Each language gets its own context: pxt keeps the chosen language in the browser.
async function gallerySection(browser, url) {
    const cards = galleryCards();
    const nbCards = galleryCards("_locales/nb/examples.md");
    const pages = EXAMPLES.map(e => `/examples/${e.page}`);
    check(JSON.stringify(cards.map(c => c.url)) === JSON.stringify(pages), "gallery",
        `docs/examples.md cards ${JSON.stringify(cards.map(c => c.url))}, tested examples ${JSON.stringify(pages)}`);
    check(JSON.stringify(nbCards.map(c => c.url)) === JSON.stringify(pages), "gallery nb",
        `docs/_locales/nb/examples.md cards ${JSON.stringify(nbCards.map(c => c.url))}, tested examples ${JSON.stringify(pages)}`);
    const origin = new URL(url).origin;
    const foreign = [];
    const home = async (lang, shot, locale = "en-US", cookie) => {
        const context = await browser.newContext({ locale, viewport: { width: 1280, height: 800 } });
        if (cookie) await context.addCookies([{ name: "PXT_LANG", value: cookie, url: origin }]);
        context.on("request", r => { if (!/^(data|blob):/.test(r.url()) && new URL(r.url()).origin !== origin) foreign.push(r.url()); });
        const page = await context.newPage();
        page.setDefaultTimeout(60000);
        await page.goto(lang ? url.replace("/#", `/?lang=${lang}#`) : url);
        const shown = page.locator(".gallerysegment:not(.mystuff-segment) .ui.card");
        await shown.nth(cards.length - 1).waitFor();
        await page.waitForTimeout(1000);
        await page.screenshot({ path: join(shots, shot) });
        return { context, page, titles: (await shown.locator(".header").allInnerTexts()).map(t => t.trim()) };
    };

    step("examples gallery: one card per tested program, each opens its program");
    const en = await home(null, "gallery.png");
    check(JSON.stringify(en.titles) === JSON.stringify(cards.map(c => c.name)), "gallery",
        `cards on the home screen ${JSON.stringify(en.titles)}, expected ${JSON.stringify(cards.map(c => c.name))}`);
    for (const [i, example] of EXAMPLES.entries()) {
        const page = en.page;
        if (i > 0) {
            await page.goto("about:blank");
            await page.goto(url);
        }
        await page.locator(`.gallerysegment:not(.mystuff-segment) .ui.card[aria-label="${cards[i].name}"]`).click();
        await page.locator("button:visible:has-text('Open Example')").first().click();
        await page.locator(".blocks-menuitem.selected").first().waitFor();
        const js = await editor.toJavaScript(page);
        check(js.trim() === example.js.trim(), `gallery ${example.page}`, changedLines(example.js, js));
    }
    await en.context.close();

    step("examples gallery in Norwegian");
    const nb = await home("nb", "gallery-nb.png");
    check(JSON.stringify(nb.titles) === JSON.stringify(nbCards.map(c => c.name)), "gallery nb",
        `cards with ?lang=nb ${JSON.stringify(nb.titles)}, expected ${JSON.stringify(nbCards.map(c => c.name))}`);
    await nb.context.close();

    step("language from the browser (issue #315)");
    for (const [locale, lang, cookie, norwegian] of [["nb-NO", null, null, true], ["nb", null, null, true], ["nn-NO", null, null, true],
        ["no", null, null, true], ["en-US", null, "nb-NO", true], ["nb-NO", "en", null, false], ["nb-NO", null, "en", false],
        ["de-DE", null, null, false]]) {
        const shown = await home(lang, "language.png", locale, cookie);
        const expected = (norwegian ? nbCards : cards).map(c => c.name);
        const button = await shown.page.locator(".newprojectcard").first().innerText();
        const what = `browser ${locale}, ?lang=${lang}, cookie ${cookie}`;
        check(JSON.stringify(shown.titles) === JSON.stringify(expected), "language", `${what}: cards ${JSON.stringify(shown.titles)}`);
        check(button.includes(norwegian ? "Nytt prosjekt" : "New Project"), "language", `${what}: the new project card says "${button}"`);
        await shown.context.close();
    }
    check(foreign.length === 0, "gallery", `requests to other hosts: ${[...new Set(foreign)].join(", ")}`);
}

// Issue #447: in a Norwegian editor the robot's own sentences in the robot log are Norwegian. The standalone relay
// answers signals.send with the key of "No mod on this server listens for signals"; the editor's sim-strings.json
// translates it. Its own context, so the language does not carry over to the sections after it.
async function norwegianLogSection(browser, url) {
    step("robot log: the robot's own sentences in Norwegian");
    const context = await browser.newContext({ locale: "nb-NO", viewport: { width: 1280, height: 800 } });
    const page = await context.newPage();
    page.setDefaultTimeout(60000);
    await page.goto(url.replace("/#", "/?lang=nb#"));
    await editor.newProject(page);
    await setProgram(page, "ts", `signals.send("lamp-red")`);
    await editor.start(page);
    const started = Date.now();
    let log = [];
    while (Date.now() - started < 30000 && !log.some(l => l.includes("«lamp-red»") || l.includes("went nowhere"))) {
        await page.waitForTimeout(100);
        log = await editor.robotLog(page);
    }
    await editor.stop(page);
    check(log.includes("Ingen mod på denne serveren lytter etter signaler, så «lamp-red» kom ikke frem."),
        "norwegian log", `robot log ${JSON.stringify(log)}`);
    // Issue #459: a block in the robot's sentence by the editor's Norwegian name; a block without one keeps its id path.
    const texts = [];
    for (const frame of page.frames()) {
        const t = await frame.evaluate(() => typeof pxsim !== "undefined" && pxsim.robotText ? [
            pxsim.robotText({ key: "robot.halisoncode.no_items", args: ["stone"], message: "" }),
            pxsim.robotText({ key: "robot.halisoncode.no_items.after", args: ["oak planks", "3"], message: "" }),
            pxsim.robotText({ key: "robot.halisoncode.no_items", args: ["no such block"], message: "" }),
        ] : null).catch(() => null);
        if (t) texts.push(...t);
    }
    check(texts[0] === "Jeg har ingen stein i inventaret." && texts[1] === "Jeg gikk tom for eikeplanker etter 3 blokker."
        && texts[2] === "Jeg har ingen no such block i inventaret.", "norwegian block names", JSON.stringify(texts));
    // Issue #383: a block's hover text (its Blockly tooltip) is Norwegian too, with an example of what it is for.
    await setProgram(page, "ts", "agent.move(SixDirection.Forward, 1)\n");
    await editor.toBlocks(page);
    // Hover the block as a player does and read the tooltip Blockly shows.
    await page.locator(".blocklyWorkspace g.blocklyBlock.agent_move > g.blocklyLabelField").first().hover({ force: true });
    const tip = page.locator(".blocklyTooltipDiv").filter({ hasText: /\S/ }).first();
    // Blockly wraps long tooltips over lines, so compare with single spaces.
    const tooltip = await tip.waitFor({ timeout: 10000 }).then(() => tip.innerText(), () => null).then(t => t?.replace(/\s+/g, " ").trim() ?? null);
    check(/^Flytt roboten i en retning/.test(tooltip ?? "") && tooltip.includes("For eksempel: "), "norwegian hover text", JSON.stringify(tooltip));
    await context.close();
}

// Issue #450: the editor is an installable web app. The manifest names it and has icons; the service worker shows a
// "start Minecraft" page when the editor's server is gone (here: the browser offline), and nothing else is cached.
async function pwaSection(browser, url) {
    const context = await browser.newContext({ locale: "en-US", viewport: { width: 1280, height: 800 } });
    const page = await context.newPage();
    page.setDefaultTimeout(60000);
    try {
        await page.goto(url);
        await page.locator(".newprojectcard").first().waitFor();
        const manifest = await page.evaluate(async () => (await fetch(document.querySelector("link[rel=manifest]").href)).json());
        check(manifest.name === "Halison Code" && manifest.display === "standalone" && manifest.start_url === "/", "web app manifest",
            `name ${manifest.name}, display ${manifest.display}, start_url ${manifest.start_url}`);
        for (const icon of manifest.icons ?? []) {
            const type = await page.evaluate(async src => { const r = await fetch(src); return r.ok ? r.headers.get("content-type") : "HTTP " + r.status; }, icon.src);
            check(type === "image/png", "web app icon", `${icon.src}: ${type}`);
        }
        check((manifest.icons ?? []).some(i => i.sizes === "512x512") && manifest.icons.some(i => i.sizes === "192x192"), "web app icons", JSON.stringify(manifest.icons));
        const scope = await page.evaluate(async () => (await navigator.serviceWorker.ready).scope);
        check(scope === new URL(url).origin + "/", "service worker", `scope ${scope}`);
        // The worker controls the next page load; then the editor's server goes away.
        await page.reload();
        await page.locator(".newprojectcard").first().waitFor();
        await context.setOffline(true);
        await page.goto(new URL(url).origin + "/");
        const text = await page.locator("main").innerText().catch(() => "");
        check(text.includes("Start Minecraft first") && text.includes("Start Minecraft først"), "offline page", text.slice(0, 120) || "no page");
    } finally {
        await context.close();
    }
}

// Issue #16 and commit f0cdd02: our name once in the header, pxt (not Microsoft MakeCode) in About, no README panel.
async function brandingSection(page) {
    await page.goto("about:blank");
    await page.goto(page.__editorUrl);
    await editor.newProject(page);
    await page.waitForTimeout(1000);
    await page.screenshot({ path: join(shots, "new-project.png") });
    await page.locator("#mainmenu").screenshot({ path: join(shots, "header.png") });
    const names = await page.evaluate(() => [...document.querySelectorAll("#mainmenu *")]
        .filter(e => e.offsetParent !== null && [...e.childNodes].some(n => n.nodeType === 3 && /\S/.test(n.textContent)))
        .map(e => e.textContent.trim()));
    const header = names.join(" | ");
    check(names.filter(n => /halison code/i.test(n)).length === 1, "header", `"Halison Code" should show once, header texts: ${header}`);
    check(await page.title() === "Halison Code", "title", `the page title is ${await page.title()}`);
    check(!/makecode|microsoft/i.test(header), "header", `header mentions MakeCode or Microsoft: ${header}`);
    const sideDocs = await page.locator("#sidedocs:visible, #sidedocsframe:visible, #sidedocsbar:visible").count();
    check(sideDocs === 0, "new project", "the README side panel is open");

    await page.locator("#settingsmenu, .settings-menuitem, [aria-label*=Settings]").first().click();
    await page.locator("[role=menuitem]:visible:has-text('About')").first().click();
    const about = page.locator(".ui.modal:visible, .common-modal:visible").first();
    await about.waitFor();
    await page.waitForTimeout(500);
    await about.screenshot({ path: join(shots, "about.png") });
    const text = await about.innerText();
    check(/pxt editor/.test(text), "about box", `no "pxt editor" in: ${text.replace(/\s+/g, " ")}`);
    check(!/microsoft makecode/i.test(text), "about box", `says Microsoft MakeCode: ${text.replace(/\s+/g, " ")}`);
}

// The relay serves target/built/packaged, which only `npm run staticpkg` writes. An older package than the target's
// sources would test yesterday's editor against today's block programs, so stop with what to run instead.
function newest(path) {
    if (!existsSync(path)) return 0;
    const stat = statSync(path);
    if (!stat.isDirectory()) return stat.mtimeMs;
    return Math.max(0, ...readdirSync(path).map(name => newest(join(path, name))));
}

function packagedEditorIsCurrent() {
    const target = join(here, "..", "target");
    const packaged = join(target, "built", "packaged", "target.js");
    if (!existsSync(packaged)) {
        console.log("FAIL packaged editor: target/built/packaged is missing; run npm run build and npm run staticpkg in target/");
        return false;
    }
    const sources = ["sim", "libs", "locales", "editor", "theme", "pxtarget.json"].map(p => join(target, p));
    const changed = Math.max(...sources.map(newest));
    if (changed > statSync(packaged).mtimeMs) {
        console.log("FAIL packaged editor: target/built/packaged is older than the target's sources; run npm run build and npm run staticpkg in target/");
        return false;
    }
    return true;
}

async function main() {
    if (!packagedEditorIsCurrent()) process.exit(1);
    mkdirSync(shots, { recursive: true });
    step(`starting the standalone relay on port ${port}`);
    const relay = await startRelay(port);
    let browser;
    try {
        browser = await chromium.launch({ headless: true });
        // en-US so selectors and texts do not follow the OS language.
        const page = await (await browser.newContext({ locale: "en-US", viewport: { width: 1280, height: 800 } })).newPage();
        page.setDefaultTimeout(60000);
        page.__editorUrl = relay.url;
        // Issue #191: open the launcher file as /halisoncode does; it must land on the editor with the token stored.
        step("open the editor through the launcher file");
        await page.goto(pathToFileURL(relay.launcher).href);
        await page.waitForURL(u => u.origin === new URL(relay.url).origin);
        const stored = await page.waitForFunction(() => localStorage.getItem("halisoncode/local_token")).then(h => h.jsonValue());
        check(relay.url.endsWith("#local_token=" + stored), "launcher", "the editor did not store this run's token");
        step("new project");
        await editor.newProject(page);
        step("round trip of every block");
        await blocksSection(page);
        await examplesSection(page);
        await timingSection(page);
        await logLimitSection(page);
        await positionMathSection(page);
        await playerSection(page);
        await goToRobotSection(page);
        await eventsSection(page, relay);
        await errorsSection(page);
        await debugSection(page);
        await fixturesSection(page);
        await savedProjectsSection(browser, relay.url);
        await gallerySection(browser, relay.url);
        await norwegianLogSection(browser, relay.url);
        await importSection(browser, relay.url);
        step("installable web app");
        await pwaSection(browser, relay.url);
        step("header, About box, side panel");
        await brandingSection(page);
    } catch (e) {
        fail("suite", String(e?.message ?? e).split("\n")[0].replace(URL_PATTERN, "<editor url>"));
    } finally {
        if (browser) await browser.close().catch(() => {});
        relay.stop();
    }
    console.log(`editor suite: ${counts.blocks} blocks, ${counts.programs} example programs, ${counts.fixtures} fixtures, `
        + `${counts.checks} checks, ${failures.length} failed`);
    process.exit(failures.length ? 1 : 0);
}

await main();
