# Owner play-test 2 (2026-12-10 morning) — findings and fixes

Setup: the Prism instance "26.3 Gulliver Lilluputian" (Fabric 26.3), Lilliput main 46504b7
(round 5) with Gulliver 1.6.0+scaleframe-eaad5fc. Fixed the same morning (D270–D273),
verified by the player scenario and the server self-tests on both loaders.

| # | Report (owner's words, shortened) | Cause | Fix |
|---|---|---|---|
| 1 | "Movement is really weird now in Gulliver at scaled size. Why is it not like before? There was this specific movement type as tiny or giant" | Round 5 framed Gulliver players (R5 frames): inside a frame Gulliver's movement rules read a residual size of 1, so its tiny and giant movement (sqrt-size speed, tiny jumps, slow tiny falls, wall climbing, gliding) was off, and a framed tiny fell with 1/8 gravity. | **D270**: players keep Gulliver's own movement by default; config `framePlayers` (settings: "Exact movement at scale (players)", off) gives the frame. Collision stays exact (D242, zero corrections measured unframed). |
| 2 | "Scaled blocks have no sound when mining and breaking" | Lilliput takes over vanilla's client mining for lattice blocks, so vanilla's hit sounds never ran; the break sound came at block-scale volume (1/8 for a 1/8 block). | **D272**: hit sound every 4 ticks of held mining; sounds relative to the listener's size. |
| 3 | "No particle effects like normal blocks when they are broken" | Break particles of lattice blocks were never built; hit particles never ran (as 2). | **D272**: break bursts at the block's size, crack particles while mining. The scenario counts them (2–3 hit effects and 1 burst per block). |
| 4 | "As soon as you break a normal size block as tiny, it turns that block into a bunch of tiny versions of that block. Seems a bit weird. Take chisels and stuff out of this mod. You shouldn't be able to carve into normal blocks" | Chipping (9.2) and the Chisel (9.4). | **D271**: both removed. A tiny breaks a normal block whole at 1/8 of vanilla's speed and carries one 1/8 item away (D247). Measured: normal dirt by a 1/8 hand in 121 ticks, one 1/8 dirt. |
| 5 | "When you place scaled water, it appears normal-sized for a split second" | Vanilla's client prediction of the bucket placed a normal water block until the server's update. | **D273**: scaled buckets and lily pads aren't predicted on the client. |

Open (for the owner's next play): whether breaking giant blocks whole as a tiny (a giant log by
hand ~24 s for one 1/8 log) is fun, or should be tougher or give more (DESIGN 24.2).
