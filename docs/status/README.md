# Phase status notes (parallel work)

Each phase agent writes `docs/status/<phase>.md` (done, in progress, decisions,
how verified) instead of editing `docs/DESIGN.md`; the integrating session folds
them into DESIGN.md's Status section and decisions log on merge.

Reserved decision numbers: P3 D40–D49, P6 D50–D59, P1 D60–D69, P5 D70–D79,
P4 D80–D89, P7 D90–D99, P8 D100–D109; second round (2026-12-08): P3 gaps D110–D119, P4 rest D120–D129, P7 rest D130–D139; round 3: P3 rest D140–D149, matter/items D150–D159, client D160–D169, P8 ship D170–D179. Round 4 (2026-12-08): R4 range D180–D189 (part 9), R4 life D190–D199 (part 10), R4 client D200–D209, R4 things D210–D219 (part 11), R4 compat D220–D229 (part 12), R4 Gulliver D230–D239 (part 13). Play-test 1 hotfix: D240; owner's survival goal: D241. Round 5 (2026-12-10): R5 client D242–D249 (integrator), R5 frames D250–D259 (part 14), R5 items D260–D269 (part 15). Owner play-test 2 fixes: D270–D273 (`PLAYTEST-2.md`). Play-test 3: R5 fluid frames D274–D279 (part 17), integrator D280–D283 (`PLAYTEST-3.md`). Play-test 4: integrator D284–D288 (`PLAYTEST-4.md`), R5 hands timing D290–D299 (part 18). Wand/holding/press design: D300–D302 (DESIGN 25). One wand: D303, its look D304. Play-test 5: D305–D308 (`PLAYTEST-5.md`), the Press's look D309. Play-test 6 round (2026-12-11, `PLAYTEST-6.md`): items law D310–D319 (part 19), sounds/effects/menus D320–D329 (part 20), redstone D330–D339 (part 21), entity items and projectiles D340–D349 (part 22), block families D350–D359 (part 23), the wand's new look D360–D364. Round 7 (2026-12-11): R7 blocks D365–D369 (part 25), R7 redstone D370–D374 (part 26), R7 entities D375–D380 (part 27). Round 8 (2026-12-11): R8 redstone D381–D384 (part 28), R8 blocks D385–D389 (part 29), R8 entities D390–D394 (part 30), R8 effects D395–D399 (part 31). Next free: D400. Self-test part index 8 = P8 ship (migration/config); indices 17 (R5 fluid) and 18 (R5 hands timing) are taken; next free index 32.
Third round (2026-12-08): P8 ship D170–D179.

Reserved self-test parts (`debug/SelfTestPart`, area origin 4096 + 2048·index):
P3 index 1, P5 index 2, P6 index 3, P4 index 4, P7 index 5, P8 pages index 6, P1 index 7, P8 ship index 8; round 4: R4 range 9, R4 life 10, R4 things 11, R4 compat 12, R4 Gulliver 13; round 5: R5 frames 14, R5 items 15 (reserved, unused), R5 carry 16.
