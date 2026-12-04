# Gold hunt without a robot

```blocks
player.onChat("gold", function () {
    blocks.replace(
    Block.GoldBlock,
    Block.Air,
    pos(0, 0, 3),
    pos(0, 0, 3)
    )
    player.say("Break the gold block in front of you")
})
blocks.onBlockBroken(Block.GoldBlock, function () {
    found += 1
    player.say("Gold found: " + found)
})
let found = 0
player.runChatCommand("gold")
```
