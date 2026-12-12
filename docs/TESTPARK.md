# The survival test park

A world for the owner's own play-testing and filming, built by `debug/TestPark` on a dedicated server
(`GB_GULLIVER_JAR=/abs/gulliver.jar scripts/testpark.sh 26.3 [seed]`, world in `versions/26.3/fabric/run/testpark`)
and copied into the Prism instance "26.3 Gulliver Lilluputian" as **Lilliput Test Park**. Survival, cheats on
(`/gulliver size @s 0.125`), keepInventory on, no phantoms, clear weather, normal difficulty. You spawn north of
the park looking south at it; every station has a sign.

| Row | Station | What is there | Try |
|---|---|---|---|
| 1 | START HERE | Three chests. Normal: the Lattice Wand, the Gulliver Press, blocks, redstone, cyan and purple dye (shrink/grow), mushrooms, paper, food, tools, a bow. 1/8: bow, crossbow, trident, arrows (1/8 and 1/4), tools, armor, shield, boat, minecart and rails, fishing rod, snowballs, eggs, pearls, fireworks, food, cake. 1/8 building: chests, furnaces, crafting tables, bed, doors, torches, blocks, redstone, plates, lamps, seeds, bone meal, buckets, spawn eggs; 1/2 planks, 2x stone, a 1/2 boat | shrink with cyan dye or the command, then use the 1/8 gear |
| 1 | 1/8 HOUSE | A 1/8 room with windows, a doorway, crafting table, furnace, chest and torches | walk in at 1/8, open the 1/8 chest, craft |
| 1 | REDSTONE | Two 1/8 levers on a normal block beside a normal door: the one on the block's edge by the door opens it, the one on the far side doesn't (a source's reach counts in its own scale, D427); a 1/8 lever, 1/8 dust and a 1/8 lamp; a normal lever, dust and lamp | flip the levers |
| 1 | PLATES | A 1/8 stone plate with a 1/8 lamp, a 2x plate with a normal lamp | step on them at different sizes (you need at least 0.3 x the plate) |
| 1 | STORAGE | A normal chest holding 1/8 and 1/2 items, a 1/2 chest, furnace and barrel, a 2x chest | put smaller items in chests and barrels; machines take only their size |
| 2 | WATER & BOATS | A 1/8 pond with a 1/8 boat, a normal pond with a 1/8 boat | steer at 1/8, swim |
| 2 | FARM | 1/8 wheat on 1/8 farmland by 1/8 water; 1/8 wheat on normal farmland | bone meal, harvest |
| 2 | CONTACT | 1/8 cactus on sand, magma, cobwebs, slime, honey | walk over them at different sizes |
| 2 | ARCHERY | A hay wall with a normal target and 1/8 targets | shoot with the normal and the 1/8 bow, crossbow, trident; look at arrows stuck in you |
| 2 | BIG BLOCKS | 2x stone-brick steps and a 4x log | climb as a giant |
| 3 | 1/8 ANIMALS | A fenced pen with 1/8 cows, sheep, pigs and chickens and a normal cow | scaled loot, feeding, leads |
| 3 | PRESS & WAND | The Gulliver Press with a lever, a chest of things to press | press items one size up or down; load and place with the wand |

Rebuilding: the builder runs once per new world (`rm -rf versions/26.3/fabric/run/testpark` is done by the script);
`-PtestparkShots` (`client/TestParkShots`) opens a copy as `saves/testpark-shots` and saves six screenshots.
