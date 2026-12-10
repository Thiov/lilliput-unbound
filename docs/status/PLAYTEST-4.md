# Owner play-test 4 (2026-12-10) — findings and fixes

Build: main 33dab02. Integrator fixes D284–D288; the R5 hands timing package (agent,
D290–D299, `R5-hands-timing.md`) takes reports 6, 9, 10, 11.

| # | Report (shortened) | Cause | Fix |
|---|---|---|---|
| 1 | The wand item in your hand should scale with you (D283 misunderstood the wish) | The wand is a normal-size item: huge in a tiny hand, and out of a tiny's handling window. | **D284**: the wand is always its holder's size (drawn and in the item laws). D283 (use brings blocks to your size) stays until the owner says otherwise. |
| 2 | Can't place water buckets (or blocks) as a tiny any more | D282 (no normal-size prediction for scaled items on world blocks) also caught buckets: the client stopped before the bucket's own use and its packet. | D282 now only for block items; buckets and lily pads keep vanilla's path to their use (D273). |
| 3 | Items in hand aren't scaled like Gulliver alone | D260 drew held items at item size / body size and undid Gulliver's classic factor. | **D285**: Gulliver's square-root law on the handling ratio, sqrt(item / body) (first person 0.35–2.83): a normal item looks as with Gulliver alone, an item of your size looks normal. |
| 4 | Scaled chests (and others) don't make the proper sound | Server lattice sounds came at volume x 2^k and pitch x 2^(-k/2) for everyone: a tiny heard its own-size blocks at 1/8 volume, high-pitched. | **D288**: each listener gets the sound relative to its own size (as the client does since D272). |
| 5 | Furnace sounds, animation and particles missing on scaled blocks; general | Client lattice levels never ran vanilla's random block animations (animateTick). | **D287**: they run around the camera; their particles are drawn at the lattice's scale. |
| 6 | Right-clicking a scaled chest up close often needs several clicks; generally | (R5 hands timing) | **D291**: a hit on a marker of a lattice level never wins the pick (the 1/8 block and the 1/2 and 1/4 markers around it were hit at the same point; rounding decided). 1/8 chest from 7 places: 5/7 → 7/7 opened. |
| 7 | Wand: simple recipe, e.g. 1 dirt | | One dirt, shapeless. |
| 8 | Scaled ladders don't work | Unframed players (D270) stand in world cells, where a 1/8 ladder is a split marker. | **D286**: the climbable check looks through split markers down to the body's own lattice. Scenario: a 1/2 player climbs a 1/2 ladder. |
| 9 | Moving while breaking a scaled block resets the breaking | (R5 hands timing) | **D291** (same cause): a 1/8 log mined while strafing: never broke → 1 mining start, broke after 61 ticks. |
| 10 | Scaled blocks don't drop naturally and instantly | (R5 hands timing) | **D293** pairs a drop with a framed breaker at once, **D292** client gravity of a scaled item is 0.04 × 2^k: first seen after 9 → 1 tick (vanilla 1), rise 0.038 → 0.224 (vanilla 0.224). |
| 11 | The first scaled block on a normal block appears with a delay | (R5 hands timing) | **D290**: a new lattice chunk wakes its viewers at once: 7 → 2 ticks, same as a second block. |
| 12 | As a tiny you shouldn't be able to hold items bigger than... ("above size 1") | open: asked the owner for the exact limit | |
