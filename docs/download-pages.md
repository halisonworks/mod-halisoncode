# Text for the download pages

Text for issue #277. Nothing here is published. The owner approved the text for now on 2026-11-24, and approves the
final text and the pictures before publishing. Added on 2026-11-30, not yet approved: the part for teachers and
servers, the app, and H in the install steps. Added on 2026-12-01, not yet approved: the part for players who know
Minecraft Education. Modrinth and CurseForge get the same text, in English only. Change it
here before changing a page.

## Fields

| Field | Value |
|---|---|
| Title | Halison Code |
| Summary | Program Kintro, a robot in your world, with blocks, JavaScript or Python, in an editor in your browser. |
| Licence | MIT |
| Environment | Client and server |
| Loaders | Fabric, NeoForge |
| Dependencies | Fabric API (Fabric only) |
| Source, issues | https://github.com/halisonworks/mod-halisoncode |
| Icon, gallery | From #198: real pictures from the game and the editor |

## English

Halison Code puts a small robot, Kintro, in your world. You program it in your web browser, with blocks you drag together or with
JavaScript or Python. Press Run, and the robot does it in the game.

**What the robot can do**

- Walk, fly, turn, and find its own way to a place.
- Break and place blocks, and build whole shapes.
- Look around: blocks, creatures, light and distance.
- Carry items, use chests and furnaces, and craft.
- React when you type in the chat, when you break a block, or when redstone changes.
- Work together with your other robots, when the world allows more than one.

**If you know Minecraft Education**

Minecraft Education has Code Builder, where you program the Agent in MakeCode. Halison Code brings the same way of
coding to Minecraft Java Edition.

- Kintro does the job of the Agent, and the calls have the same names as in MakeCode for Minecraft: `agent.move`,
  `agent.place`, `agent.setItem` and the rest. A program from a lesson looks the same here.
- The editor works like MakeCode: blocks of the same kind, JavaScript, and Python as MakeCode writes it (`agent.set_item`).
  You can switch between them in the same project.
- Projects from MakeCode for Minecraft open in the editor, from a `.mkcd` file or a share link. A short report lists
  the calls Halison Code does not know yet, so you can see what to change.
- Allow, Deny and Border blocks work as in Minecraft Education: they decide where players without building rights,
  and their robots, may build and go.

Not everything is the same. Some MakeCode calls are still missing, and Halison Code has calls of its own, for example
for several robots. The "say" block shows the message only to you, not to everybody.

**For teachers and servers**

Ops give building rights with `/halisoncode builder add <player>`. The game rule `halisoncode:enabled` switches
Halison Code off in a world without removing the mod.

**Where your code runs**

The editor comes with the mod and opens in the browser on your own computer, or as an app you install from Chrome or
Edge. It needs no account and works without internet. Halison Code collects nothing and sends nothing by itself. Your program runs in your browser. On a server, only
the robot's commands are sent to it, and the server checks each one.

**Install**

1. Install Fabric Loader and Fabric API, or NeoForge, for your Minecraft version.
2. Put the Halison Code file for that loader and version in the `mods` folder.
3. Start the game, open a world, type `/robot spawn` in the chat, and press H to open the editor.

**Good to know**

- Minecraft Java Edition 1.21.1 to 1.21.11 and 26.1 to 26.3. The file name says which versions each file is for.
- On a server, the server and everybody who joins need Halison Code, and all need the same version of it.
- Only you can program your robot. It follows your own rules on the server, such as protected areas.
- The game commands and messages are in English. The editor's own blocks are also in Norwegian.

[Player guide](https://github.com/halisonworks/mod-halisoncode/blob/develop/docs/player/guide-en.md) ·
[Report a problem](https://github.com/halisonworks/mod-halisoncode/issues/new/choose) ·
[Report a security problem](https://github.com/halisonworks/mod-halisoncode/blob/develop/SECURITY.md)

Free and open source, under the MIT licence. The editor is built with pxt, Microsoft's open-source toolkit, under the
same licence.

## Rules of the sites

Read on 2026-11-24. Read them again before publishing.

| Site | Rule | What it means here |
|---|---|---|
| [Modrinth](https://modrinth.com/legal/rules), 2 and 5 | Say what it does, English text, title without extra words, summary without formatting or the title. | Followed above. |
| [CurseForge](https://support.curseforge.com/en/support/solutions/articles/9000197279-moderation-policies) | Names in English without the game's name or versions. English before other languages. Avatar 400 x 400, no webp. A changelog per file. No external download links. | Followed above, and there are no links to files. Avatar from #198. |
| [Minecraft](https://www.minecraft.net/en-us/usage-guidelines) | A disclaimer in a prominent place: "NOT AN OFFICIAL MINECRAFT [PRODUCT/SERVICE/EVENT/etc.]. NOT APPROVED BY OR ASSOCIATED WITH MOJANG OR MICROSOFT". Our name may not have theirs as the main part, and nothing of their brand in the logo. | The name and logo follow it. The page has no separate disclaimer line: none of the 42 most downloaded mods on Modrinth has one (checked 2026-12-01). The README and the site say it in one plain sentence. |

## Before it is published

- [ ] Trademark search (#58), icon and pictures (#198), the Norwegian pxt texts (#59).
- [ ] The claims above are tried in the test session (#55), the two about servers first.
- [ ] An account the owner controls, with one more person who can edit, and no personal email on the page.
- [ ] The owner approves the final text and the pictures.
- [ ] README and both guides link to the pages.
