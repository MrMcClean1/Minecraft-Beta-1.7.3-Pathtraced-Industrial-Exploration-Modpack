# Test worlds

`user-world-before-new-mods.zip` is a singleplayer world saved with the pack **before** MineFactory Reloaded, Mo' Creatures,
Logistics Pipes, Nether Storage and the other newer mods were added (it holds IC2 ores and rubber trees, a BuildCraft
oil lake, chests and a player with items). The `userworld` part of the pack test opens it with today's mod set and checks
that the chunks load, every block in them is still a known block, the player is alive and the inventory came through.

To run it, unzip so the folder is `saves/UserWorld` in the game folder, then start the game with
`-Dpacktest.world=UserWorld -Dpacktest.only=userworld` (`packtest.only` can list more parts). It saves into that world,
so use a copy.

Last result (all current mods): 599,852 blocks loaded, 0 unknown blocks, 7,499 modded blocks (IC2 ores and rubber trees),
player alive, 25 inventory stacks.
