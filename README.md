# Halison Code

<!-- Issue #198: when the logo is in docs/images, it goes here.
<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/images/logo-dark.svg">
  <img alt="Halison Code" src="docs/images/logo-light.svg" width="360">
</picture>
-->

Program a robot in Minecraft with blocks, JavaScript or Python.

[Download](https://github.com/halisonworks/mod-halisoncode/releases) |
[Player guide](docs/player/guide-en.md) |
[Norsk veiledning](docs/player/guide-nb.md) |
[For servers and schools](docs/server-admin.md)

<p>
  <a href="https://github.com/halisonworks/mod-halisoncode/releases"><img alt="Release" src="https://img.shields.io/github/v/release/halisonworks/mod-halisoncode?include_prereleases"></a>
  <a href="https://github.com/halisonworks/mod-halisoncode/actions/workflows/ci.yml"><img alt="CI" src="https://img.shields.io/github/actions/workflow/status/halisonworks/mod-halisoncode/ci.yml?branch=develop&logo=github"></a>
  <img alt="Minecraft 1.21.1 to 26.3" src="https://img.shields.io/badge/Minecraft-1.21.1%20to%2026.3-62B47A">
  <img alt="Fabric and NeoForge" src="https://img.shields.io/badge/loader-Fabric%20%7C%20NeoForge-DBD0B4">
  <a href="LICENSE"><img alt="MIT licence" src="https://img.shields.io/github/license/halisonworks/mod-halisoncode"></a>
  <!-- After issue #62 (Modrinth): https://img.shields.io/modrinth/dt/<slug>?logo=modrinth -->
</p>

<!-- Issue #198: a GIF of the editor and the robot, about 10 seconds.
<p align="center">
  <img alt="Blocks in the editor on the left, the robot Kintro building a staircase in Minecraft on the right" src="docs/images/hero.gif" width="720">
  <br><em>Drag blocks in the editor, press Run, and Kintro builds in your world.</em>
</p>
-->

<p align="center">
  <img alt="Kintro, the robot, on a stone brick tower it built" src="docs/images/robot-tower.jpg" width="720">
</p>

<p align="center">
  <img alt="The editor with the program that built the tower, in Blocks" src="docs/images/editor-tower.png" width="720">
</p>

Halison Code is a Minecraft Java mod for children who are learning to program, and for the adults who help them.
You write a program for your robot, Kintro, in an editor in your browser, in the style of Microsoft MakeCode. The
robot does it in your world: it walks, builds, digs, crafts and fills chests.

## What you can do

- Code in blocks, JavaScript or Python, and switch between them in the same project.
- The robot moves, builds, digs, finds blocks, fills shapes, crafts, smelts and sorts chests.
- Several robots, with names, can work at the same time.
- Step through a program block by block, with a robot log and a speech bubble over the robot.
- Programs can react to chat commands, a player who dies, a block that breaks, redstone and daybreak.
- Robots follow claims, spawn protection, game modes and permission mods, so the mod works in classes and on servers.
- The editor is in English and Norwegian, and so is the player guide.

## Install

You need Minecraft Java Edition, a computer (Windows, macOS or Linux) and a web browser. A parent can do the install;
it takes about ten minutes.

1. Install a mod loader: [Fabric](https://fabricmc.net/use/) with [Fabric API](https://modrinth.com/mod/fabric-api),
   or [NeoForge](https://neoforged.net/).
2. Download the Halison Code `.jar` for your loader and Minecraft version from
   [the releases](https://github.com/halisonworks/mod-halisoncode/releases).
3. Put the `.jar` in your `mods` folder and start the game.

The [player guide](docs/player/guide-en.md#install) has every step, with the file for each version.

| Minecraft | Fabric | NeoForge | Java |
|---|:---:|:---:|:---:|
| 26.1 to 26.3 | Yes | Yes | 25 |
| 1.21.1 to 1.21.11 | Yes | Yes | 21 |

## Your first program

1. In a world, type `/robot spawn`. Kintro appears at your feet.
2. Type `/halisoncode`. The editor opens in your browser.
3. Drag **agent move forward by 1** into the workspace, change 1 to 3, and press Run.

```js
agent.move(SixDirection.Forward, 3)
agent.turn(TurnDirection.Right)
```

Then open one of the eight examples on the editor's start page: a staircase, a tunnel, a guard patrol, torches in the
dark, and more. The [guide](docs/player/guide-en.md) explains every block and command.

## Help

- The [player guide](docs/player/guide-en.md) ([norsk](docs/player/guide-nb.md)) covers installing, your first
  programs and every command.
- The [server and school guide](docs/server-admin.md) covers game rules, permissions and multiplayer.
- Something does not work: [report a bug](https://github.com/halisonworks/mod-halisoncode/issues/new?template=bug_report.yml).
  Something you miss: [suggest an idea](https://github.com/halisonworks/mod-halisoncode/issues/new?template=feature_request.yml).
- Security problems are reported privately, see [SECURITY.md](SECURITY.md).

## Contribute

Bug reports, ideas, texts, translations and code are welcome, in English or Norwegian.
[CONTRIBUTING.md](CONTRIBUTING.md) says how to build, test and open a pull request, and
[docs/development.md](docs/development.md) describes the code: the modules, the build, the editor and its API.

## Licence and credits

MIT, see [LICENSE](LICENSE). The editor is built on [Microsoft MakeCode (pxt)](https://github.com/microsoft/pxt) and
Blockly, both MIT; [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md) has the notices and licence texts.

Not an official Minecraft product. Not approved by or associated with Mojang or Microsoft.
