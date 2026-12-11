# R6 items: one holding law for every size (D310–D319, self-test part 19)

Owner decisions of play-test 6 (`PLAYTEST-6.md`, "Owner decisions", "Items and sizes") and the owner's
addition during the round (too-big items can't be carried at all). Branch `worktree-agent-ae538523898cd45e1`,
based on main 9c84e7a. `GB/` = `src/common/java/gulliverblocks/`.

## What's built

- **The law** (`item/HandlingLaw`): a body holds, uses and carries items up to 8 times its own size
  (`HOLD = 8`; 1/32 → 1/4, 1/16 → 1/2, 1/8 → normal, 1/4 → 2x, 1/2 → 4x, 1 → 8x, 2 → 16x). `effective(item, body)`
  is 1 between the body's size and 8 times it (an item in a Gulliver tiny's hand: no damage, cooldown, wear,
  eating-time or dose bonus or penalty), the plain ratio below it (use from r = 1/16), infinite above it.
  `holds`, `largestHeld`, `canHold(r)` (r ≤ 8 for plain and effective ratios), `canUse(r)`. Gone: `bothHands`,
  `movement` (D52's two-handed rule and the x0.7 slowness, the `heavy_item` modifier), `eatTime` (always 1 now)
  and its `getUseDuration` hook; the stray duplicate javadoc. Armor uses the plain ratio.
- **Inert when too big** (D311): `ItemLaws.canHold(holder, stack)`; `mayUse` refuses use/useOn/placing
  (`MixinItemStackLaws`, `Hands.place` now asks `ItemLaws.mayUse`), so eating, drinking, shields, bows, crossbows,
  tridents, throwing, buckets (also scaled ones through `ItemUse`), spawn eggs, flint and steel are refused;
  an item in use stops when it becomes too big (`tickPlayer`); a raised too-big shield blocks nothing.
  `MixinPlayerTooBigR6`: `getWeaponItem` is empty (fist attack: no enchantments, mace bonus, wear or on-hit
  effects; the damage part was already 0), `hasCorrectToolForDrops` is a hand's, `interactOn`'s entity and item
  interactions pass (no shearing, milking, leads, name tags, feeding; redirects, not a HEAD cancel: a cancel
  skipped `MixinPlayerCarry`'s `Carry.end()` and leaked a carry frame that restamped later drops, found by part 19); `ItemLaws.destroySpeed` divides the tool part out (mines like
  the hand); `ItemLaws.cooldown` is the fist's (20 / base attack speed). `MixinBlockStateTooBigR6`: a block is
  used as with an empty hand (no bucket from a cauldron, no disc into a jukebox; doors and chests still open).
  `MixinLivingEntityTotemR6`: a too-big totem has no death protection. Not drawn in the hand (`ScaledItems`).
- **Gulliver's `ItemScale.Holding`** (D312, `frame/GulliverFrames.installHolding`): a separate Proxy answering
  `canHold(LivingEntity, ItemStack)` with the law; Gulliver without the class (157e76c): logged and skipped.
  All three proxies (ScaleFrame, ItemScale, Holding) now answer equals/hashCode/toString, run interface default
  methods, and never return null for a primitive (`fallback`; `frameScale`/`size` with odd arguments answer 1).
- **Armor only at your own size** (D313, `ItemLaws.fits`): head/chest/legs/feet equippables (carved pumpkins
  and heads included) and gliders fit when 2^-1/2 ≤ item/body ≤ 2^1/2 (plain ratio); saddles, horse and wolf
  armor keep within one lattice (plain ratio). Putting armor on by use checks the fit (`MixinEquippableFitR6`).
- **Can't be carried** (D316, `item/Carrying`): no pickup by players (`MixinItemEntityCarryR6`) or mobs
  (`MixinMobCarryR6`, vanilla's pickup loop); no taking out of any menu slot (`MixinContainerMenuCarryR6`:
  every `Slot.mayPickup` in `AbstractContainerMenu.doClick`: click, shift-click, hotbar swap, double-click
  gather; chests, result slots, modded menus that use the vanilla click handler; the player's own inventory
  slots stay free); every player tick, armor that doesn't fit comes off (dropped if also too big), then every
  stack the player can no longer carry falls at its feet (hands, hotbar, inventory, offhand). Bundles and
  shulker boxes count by their own scale. Creative and spectator players are exempt (D317).
- **Feedback** (D315): a red shade over the slot of a too-big item (hotbar, inventories, containers; also with
  badges off) and a red badge ("1" for a normal item); tooltip line "Too big to hold at your size"; action-bar
  lines when a too-big item is selected or tried, picked up (at most every 3 s), taken (every 1 s), dropped by
  shrinking, and when armor doesn't fit. 5 keys, translated in all 15 language files.
- **Carried drops** (D318, `matter/Carry.carriedLattice`): up to 8 times the body as they are, bigger ones at
  the biggest lattice it holds (1/8: normal, 1/2: 4x, 1: 8x), count unchanged, within the enabled lattices.
- **The wand** (D319): `ItemLaws.canHold`/`ratio` keep answering "its holder's size" (D284).
- **Player scenario** (`client/LatticePlayerScenario`, not run here): paper stations now expect 1/8 with 1/8 or
  1/4 paper: no glide; with normal or 1/2 paper: glide; with 2x paper (creative, so it stays in the hand): no
  glide. Lanes 200, 208, 216. Needs the Gulliver jar with the relative paper threshold and `Holding`.
- **Store text**: holding, armor and carried drops corrected to the law.

## Decisions

| # | Decision | Why |
|---|---|---|
| D310 | One holding law for every size: a body holds, uses and carries items up to 8x its own size; between its size and 8x an item works at ratio 1, smaller items keep their ratio (use from 1/16), bigger ones can't be held. Replaces D301's "up to normal" and 10.2/12.1's r ≤ 4 window; D52's two-handed rule, the x0.7 slowness and the eating-time clamp go (no held item has r > 1) | owner, play-test 6: "a 1/8 player can hold size 1 items/blocks, nothing more than that; take that as a general rule for everything" |
| D311 | An item more than 8x its holder is inert: no use, useOn, placing (world and lattice), eating/drinking, shield, draw or throw, bucket (also on a cauldron), entity interaction, totem, weapon item (fist attack and cooldown), tool power (hand mining speed and drops), not drawn | owner: "an item bigger than that is inert"; one `canHold` answers every hook |
| D312 | Gulliver asks the same law through `gulliver.api.ItemScale.Holding` (installed reflectively; skipped when Gulliver lacks it); every provider proxy answers Object's methods and never null for a primitive | Gulliver's passive tiny tools (paper, raft, umbrella, ropes) ignored D301; a null Boolean would crash Gulliver |
| D313 | Armor and gliders fit only the body's own lattice by the plain ratio (no ratio-1 exception); saddles, horse and wolf armor keep within one lattice, also by the plain ratio; equipping by use checks the fit | owner: "armor only at your own size"; D301's effective ratio let a 1/8 player wear normal armor, defeating crafted 1/8 armor (24, D241) |
| D314 | With a too-big item a block is used as with an empty hand (`TRY_WITH_EMPTY_HAND`) and an entity interaction passes (the other hand gets its turn) | inert must not mean "can't open a door while holding it"; one hook on `BlockStateBase.useItemOn` covers vanilla's and the lattice path |
| D315 | Feedback: a red shade and red badge on the slot, a tooltip line, rate-limited action-bar lines (selected/tried, pickup every 3 s, menu take every 1 s, dropped, doesn't fit) | owner: a visible cue instead of a silently invisible item; no spam on contact |
| D316 | A too-big item can't be carried: no pickup (players, mobs), no taking it out of any menu slot (one choke point: `doClick`'s `Slot.mayPickup`; own inventory slots free), and every player tick what can't be carried falls at its feet (armor that doesn't fit first, dropped too if too big) | owner addition: "can't be carried at all, not only not held"; a per-tick scan also catches /give and menu leftovers |
| D317 | Creative and spectator players are exempt from D316: the item stays carried, inert as before | owner addition |
| D318 | Carried drops (D247, D307) come out at the biggest lattice the body holds when they are more than 8x its size, count unchanged | D307's "bigger ones as normal ones" generalised by D310 |
| D319 | The Lattice Wand stays its holder's size under the law (always held, ratio 1) | D284 |

## How verified

- `scripts/quickcheck.sh`: OK on both loaders (build, JUnit: `HandlingLawTest` rewritten for the law — the
  relative rows 1/32..2x, effective ratios, `largestHeld`, armor by plain ratio, portions at ratio 1;
  `ItemDrawLawTest` the red badge; static mixin checker).
- Self-test part 19 (`debug/SelfTestItemsR6`, index 19, 47 checks: the law at 1/16..2x, a too-big block,
  food, shield, bow, snowball, bucket and cauldron, sword, pickaxe, shears, totem inert at 1/8 with their
  normal-size controls, armor and elytra fit at 1/8, pickup, chest and stonecutter takes, shrinking 1 → 1/8,
  creative exemption, Gulliver's `Holding` when present) and updated P6/R5-carry checks.
- `scripts/selftest.sh 26.3 fabric`: place 943 ok / 0 FAIL, verify 65 / 0 (both phases PASS).
- `scripts/selftest.sh 26.3 neoforge`: place 943 ok / 0 FAIL, verify 65 / 0 (the first run had only the known P5
  round 3 bone-meal flake; rerun green).
- With Gulliver 157e76c (`GB_SELFTEST_GULLIVER_JAR`, Fabric): place 984 / 0, verify 65 / 0; the log says
  "Gulliver has no ItemScale.Holding API" and part 19 checks that the provider is skipped. With a Gulliver that
  has `Holding`, part 19 checks the installed proxy (1/8 body: normal paper yes, 2x no; equals/hashCode/toString).
- Not run (integrator, one client at a time, new Gulliver jar): `playtest.sh` (paper stations), golden,
  itemcheck, framecheck.

## Open

- Mobs: a mob's own use of a too-big item (a skeleton's bow, a pillager's crossbow, a mob's weapon attribute)
  is not gated; mobs only can't pick them up.
- An inert item's attribute modifiers (a sword's attack damage/speed in the attribute) stay applied; the hooks
  replace their effect (fist damage part, fist cooldown) instead. Sweep attacks with a too-big sword use the
  fist's damage but still sweep.
- Store text still claims the pre-D303 wand and scaled mob loot (not this package's items; see PLAYTEST-6).
- DESIGN.md 10.2, 12.1, 25.2 and Appendix C still describe the old window; the integrator folds D310–D319 in.
