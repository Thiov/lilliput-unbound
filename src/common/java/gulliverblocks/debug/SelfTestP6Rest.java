package gulliverblocks.debug;

import com.mojang.authlib.GameProfile;
import gulliverblocks.api.Bodies;
import gulliverblocks.api.ItemScale;
import gulliverblocks.hands.Hands;
import gulliverblocks.hands.LatticeBlockHitResult;
import gulliverblocks.item.Press;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.CartographyTableMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.LoomMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.item.BundleItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Round 4 "things" self-test (area index 11): what round 3 wrote without a
 * test (D156-D158) and shulker box items. Bundles through the inventory
 * menu's real clicks, the ammo window through {@code Player.getProjectile}
 * and a real bow shot, the loom, grindstone, cartography table and anvil
 * through their real menus, and shulker boxes of 1/8 and 2x placed and
 * broken by hand with their contents, across the restart.
 */
public final class SelfTestP6Rest implements SelfTestPart {
    private static final int OX = SelfTestPart.origin(11), OY = 104, OZ = SelfTestPart.origin(11);
    private static final int K = -3;
    /** Floor blocks the shulker boxes are placed on: A stays for the restart, B and the 2x one are broken. */
    private static final BlockPos FLOOR_A = new BlockPos(OX + 2, OY - 1, OZ + 4), FLOOR_B = new BlockPos(OX + 4, OY - 1, OZ + 4),
            FLOOR_BIG = new BlockPos(OX + 8, OY - 1, OZ + 4);
    private static final Cell BOX_A = above(FLOOR_A), BOX_B = above(FLOOR_B);
    private static final Cell BOX_BIG = new Cell(1, FLOOR_BIG.getX() >> 1, OY >> 1, FLOOR_BIG.getZ() >> 1);
    private static final BlockPos WORLD_BOX = new BlockPos(OX + 2, OY, OZ + 8), STATION = new BlockPos(OX + 6, OY, OZ + 8);
    private static final AABB AREA = new AABB(OX - 4, OY - 2, OZ - 4, OX + 16, OY + 6, OZ + 16);

    private ServerPlayer player;

    @Override
    public String name() {
        return "R4 things";
    }

    private static void check(boolean ok, String what) {
        SelfTest.check(ok, "R4T " + what);
    }

    private static ItemStack at(ItemStack stack, int k) {
        return ItemScale.with(stack, k);
    }

    /** The 1/8 cell a 1/8 block item clicked on the middle of a floor block's top lands in. */
    private static Cell above(BlockPos floor) {
        return new Cell(K, (floor.getX() << 3) + 4, OY << 3, (floor.getZ() << 3) + 4);
    }

    private static LatticeBlockHitResult onFloor(BlockPos floor) {
        return new LatticeBlockHitResult(new Vec3(floor.getX() + 4.5D / 8.0D, OY, floor.getZ() + 4.5D / 8.0D), Direction.UP,
                new Cell(0, floor.getX(), floor.getY(), floor.getZ()), false);
    }

    private static LatticeBlockHitResult top(Cell c) {
        double s = Math.scalb(1.0D, c.k());
        return new LatticeBlockHitResult(new Vec3((c.x() + 0.5D) * s, (c.y() + 1.0D) * s, (c.z() + 0.5D) * s), Direction.UP, c, false);
    }

    private static BlockState state(LatticeWorld w, Cell c) {
        LatticeWorld.At at = w.at(c);
        return at == null ? Blocks.VOID_AIR.defaultBlockState() : at.level().getBlockState(at.pos());
    }

    private static Container box(LatticeWorld w, Cell c) {
        LatticeWorld.At at = w.at(c);
        BlockEntity be = at == null ? null : at.level().getBlockEntity(at.pos());
        return be instanceof Container box ? box : null;
    }

    /** Items of one kind in a container, -1 when any of them carries a scale (inside a container they never do). */
    private static int count(Container c, Item item) {
        if (c == null) return -2;
        int n = 0;
        for (int i = 0; i < c.getContainerSize(); i++) {
            ItemStack s = c.getItem(i);
            if (!s.is(item)) continue;
            if (ItemScale.of(s) != 0) return -1;
            n += s.getCount();
        }
        return n;
    }

    private ServerPlayer newPlayer(MinecraftServer server, ServerLevel world) {
        ServerPlayer p = new ServerPlayer(server, world, new GameProfile(UUID.nameUUIDFromBytes("gulliver_blocks_r4t".getBytes()), "gb_r4t"),
                ClientInformation.createDefault()) {
            @Override
            public void sendSystemMessage(Component message, boolean overlay) {
            }
        };
        p.setPos(OX + 0.5D, OY, OZ + 0.5D);
        return p;
    }

    @Override
    public void place(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        if (tick == 0) {
            SelfTest.forceArea(world, OX - 16, OZ - 16, OX + 32, OZ + 32, true);
            BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
            for (int x = OX - 2; x <= OX + 12; x++)
                for (int z = OZ - 2; z <= OZ + 12; z++)
                    for (int y = OY - 1; y <= OY + 6; y++)
                        world.setBlock(m.set(x, y, z), y == OY - 1 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            player = newPlayer(server, world);
        } else if (tick == 1) {
            // not at tick 0: the core test checks then that 1/8 tile 0 0 is still empty
            placeBoxes(w);
        } else if (tick == 2) {
            placedBoxes(w);
        } else if (tick == 20) {
            // not at tick 0 either: entities added to the freshly forced chunks can't be found yet
            bundles(world);
            ammo(world);
            stations(world);
            worldBox(world);
        } else if (tick == 30) {
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            check(Hands.breakBlock(player, top(BOX_B)) && state(w, BOX_B).isAir(), "a 1/8 shulker box is broken by hand (" + state(w, BOX_B) + ")");
            check(Hands.breakBlock(player, top(BOX_BIG)) && state(w, BOX_BIG).isAir(), "a 2x shulker box is broken by hand (" + state(w, BOX_BIG) + ")");
        } else if (tick == 60) {
            boxDrops(world);
        } else if (tick == 80) {
            spilled(world);
        } else if (tick == 420) {
            SelfTest.forceArea(world, OX - 16, OZ - 16, OX + 32, OZ + 32, false);
        }
    }

    @Override
    public void verify(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        if (tick == 0) {
            SelfTest.forceArea(world, OX - 16, OZ - 16, OX + 32, OZ + 32, true);
            player = newPlayer(server, world);
        } else if (tick == 20) {
            Container a = box(w, BOX_A);
            check(state(w, BOX_A).is(Blocks.SHULKER_BOX) && count(a, Items.DIAMOND) == 5 && count(a, Items.EMERALD) == 2 && count(a, Items.REDSTONE) == 7,
                    "the 1/8 shulker box still holds its unstamped 5 diamonds, 2 emeralds and 7 redstone after the restart (" + state(w, BOX_A) + ", "
                            + count(a, Items.DIAMOND) + ", " + count(a, Items.EMERALD) + ", " + count(a, Items.REDSTONE) + ")");
            check(Hands.breakBlock(player, top(BOX_A)), "... and is broken by hand");
        } else if (tick == 60) {
            List<ItemStack> drops = boxItems(world, K);
            ItemStack drop = drops.isEmpty() ? ItemStack.EMPTY : drops.get(0);
            List<ItemStack> in = contents(drop);
            check(drops.size() == 1 && in.size() == 3 && in.stream().allMatch(s -> ItemScale.of(s) == 0),
                    "... dropping one 1/8 box item with its three stacks, unstamped inside (" + drops + " " + in + ")");
            clear(world);
            SelfTest.forceArea(world, OX - 16, OZ - 16, OX + 32, OZ + 32, false);
        }
    }

    // ------------------------------------------------------------------ bundles (10.4, 12.3, D156)

    private static List<ItemStack> bundled(ItemStack bundle) {
        List<ItemStack> out = new ArrayList<>();
        BundleContents c = bundle.get(DataComponents.BUNDLE_CONTENTS);
        if (c != null) c.itemCopies().forEach(out::add);
        return out;
    }

    private void bundles(ServerLevel world) {
        ServerPlayer p = player;
        // a chest menu on a loose container: the inventory menu's crafting grid needs a connection
        Container inv = new SimpleContainer(27);
        ChestMenu menu = ChestMenu.threeRows(20, p.getInventory(), inv);
        p.containerMenu = menu;
        int slot = 0, other = 1;
        inv.setItem(slot, at(new ItemStack(Items.BUNDLE), K));

        // carried items left-clicked onto the bundle
        menu.setCarried(at(new ItemStack(Items.DIAMOND, 32), K));
        menu.clicked(slot, 0, ContainerInput.PICKUP, p);
        ItemStack bundle = inv.getItem(slot);
        List<ItemStack> in = bundled(bundle);
        check(menu.getCarried().isEmpty() && in.size() == 1 && in.get(0).is(Items.DIAMOND) && in.get(0).getCount() == 32 && ItemScale.of(in.get(0)) == 0
                        && ItemScale.of(bundle) == K,
                "a 1/8 bundle takes 32 1/8 diamonds and keeps them without the scale (" + in + ", carried " + menu.getCarried() + ")");
        check(Math.abs(BundleItem.getFullnessDisplay(bundle) - 0.5F) < 1e-6, "... and is half full: a stack is a stack at its own scale ("
                + BundleItem.getFullnessDisplay(bundle) + ")");

        menu.setCarried(new ItemStack(Items.DIAMOND, 5));
        menu.clicked(slot, 0, ContainerInput.PICKUP, p);
        check(menu.getCarried().getCount() == 5 && ItemScale.of(menu.getCarried()) == 0 && bundled(inv.getItem(slot)).get(0).getCount() == 32,
                "a 1/8 bundle refuses normal diamonds (" + menu.getCarried() + ")");
        menu.setCarried(at(new ItemStack(Items.EMERALD, 5), -2));
        menu.clicked(slot, 0, ContainerInput.PICKUP, p);
        check(menu.getCarried().getCount() == 5 && ItemScale.of(menu.getCarried()) == -2 && bundled(inv.getItem(slot)).size() == 1,
                "... and 1/4 emeralds (" + menu.getCarried() + ")");

        menu.setCarried(at(new ItemStack(Items.DIAMOND, 40), K));
        menu.clicked(slot, 0, ContainerInput.PICKUP, p);
        bundle = inv.getItem(slot);
        in = bundled(bundle);
        check(menu.getCarried().getCount() == 8 && ItemScale.of(menu.getCarried()) == K && in.size() == 1 && in.get(0).getCount() == 64
                        && BundleItem.getFullnessDisplay(bundle) == 1.0F,
                "a half-full 1/8 bundle takes 32 of 40 more; the 8 left over are still 1/8 (" + menu.getCarried() + ", " + in + ")");

        // right click with an empty hand takes the stack out, stamped
        menu.setCarried(ItemStack.EMPTY);
        menu.clicked(slot, 1, ContainerInput.PICKUP, p);
        check(menu.getCarried().is(Items.DIAMOND) && menu.getCarried().getCount() == 64 && ItemScale.of(menu.getCarried()) == K
                        && bundled(inv.getItem(slot)).isEmpty(),
                "taking the diamonds out of the 1/8 bundle gives 64 1/8 diamonds (" + menu.getCarried() + ")");

        // the bundle left-clicked onto a slot's items
        inv.setItem(slot, ItemStack.EMPTY);
        inv.setItem(other, new ItemStack(Items.GOLD_INGOT, 4));
        menu.setCarried(at(new ItemStack(Items.BUNDLE), K));
        menu.clicked(other, 0, ContainerInput.PICKUP, p);
        check(inv.getItem(other).getCount() == 4 && bundled(menu.getCarried()).isEmpty(), "a 1/8 bundle picks up no normal gold from a slot");
        inv.setItem(other, at(new ItemStack(Items.GOLD_INGOT, 4), K));
        menu.clicked(other, 0, ContainerInput.PICKUP, p);
        in = bundled(menu.getCarried());
        check(inv.getItem(other).isEmpty() && in.size() == 1 && in.get(0).getCount() == 4 && ItemScale.of(in.get(0)) == 0,
                "... but picks up 1/8 gold, stored without the scale (" + in + ")");

        // dropping out of a used bundle (the first use tick throws one stack)
        ItemStack used = menu.getCarried();
        menu.setCarried(ItemStack.EMPTY);
        p.setItemInHand(InteractionHand.MAIN_HAND, used);
        used.onUseTick(world, p, used.getUseDuration(p));
        int thrown = 0;
        for (ItemEntity e : world.getEntitiesOfClass(ItemEntity.class, AREA))
            if (e.getItem().is(Items.GOLD_INGOT) && ItemScale.of(e.getItem()) == K) thrown += e.getItem().getCount();
        check(thrown == 4 && bundled(used).isEmpty(), "a 1/8 bundle throws its gold out as 1/8 gold (" + thrown + ")");
        clear(world);
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);

        // a normal bundle is vanilla and refuses scaled items
        inv.setItem(slot, new ItemStack(Items.BUNDLE));
        menu.setCarried(at(new ItemStack(Items.DIAMOND, 3), K));
        menu.clicked(slot, 0, ContainerInput.PICKUP, p);
        check(menu.getCarried().getCount() == 3 && bundled(inv.getItem(slot)).isEmpty(), "a normal bundle refuses 1/8 diamonds");
        menu.setCarried(new ItemStack(Items.DIAMOND, 3));
        menu.clicked(slot, 0, ContainerInput.PICKUP, p);
        menu.clicked(slot, 1, ContainerInput.PICKUP, p);
        check(menu.getCarried().is(Items.DIAMOND) && menu.getCarried().getCount() == 3 && ItemScale.of(menu.getCarried()) == 0,
                "... and holds normal diamonds as vanilla (" + menu.getCarried() + ")");
        menu.setCarried(ItemStack.EMPTY);
        p.containerMenu = p.inventoryMenu;

        // a destroyed bundle spills its contents at its scale; a pressed one keeps them (D156)
        ItemStack full = at(new ItemStack(Items.BUNDLE), -2);
        //#if MC >= 26.3
        full.set(DataComponents.BUNDLE_CONTENTS, new BundleContents.Mutable().toImmutable().copyWithContents(java.util.stream.Stream.of(new ItemStack(Items.IRON_INGOT, 6))));
        //#elif MC >= 26.1
        //$$ full.set(DataComponents.BUNDLE_CONTENTS, new BundleContents(List.of(new net.minecraft.world.item.ItemStackTemplate(Items.IRON_INGOT, 6))));
        //#else
        //$$ full.set(DataComponents.BUNDLE_CONTENTS, new BundleContents(List.of(new ItemStack(Items.IRON_INGOT, 6))));
        //#endif
        List<ItemStack> pressed = Press.shrink(full);
        check(pressed.size() == 8 && pressed.stream().allMatch(s -> ItemScale.of(s) == K && bundled(s).size() == 1 && bundled(s).get(0).getCount() == 6),
                "a 1/4 bundle of 6 ingots presses into eight 1/8 bundles of 6 (the same matter)");
        ItemEntity lost = new ItemEntity(world, OX + 6.5D, OY + 0.5D, OZ + 0.5D, full);
        world.addFreshEntity(lost);
        lost.hurtServer(world, world.damageSources().generic(), 100.0F);
        int spilled = 0;
        for (ItemEntity e : world.getEntitiesOfClass(ItemEntity.class, AREA))
            if (e.getItem().is(Items.IRON_INGOT) && ItemScale.of(e.getItem()) == -2) spilled += e.getItem().getCount();
        check(spilled == 6, "a destroyed 1/4 bundle spills its 6 ingots as 1/4 ingots (" + spilled + ")");
        clear(world);
    }

    private static void clear(ServerLevel world) {
        for (ItemEntity e : world.getEntitiesOfClass(ItemEntity.class, AREA)) e.discard();
    }

    // ------------------------------------------------------------------ the ammo window (10.2, D157)

    private void ammo(ServerLevel world) {
        ServerPlayer p = player;
        Bodies.setTestSize(p, null);
        ItemStack bow = new ItemStack(Items.BOW), arrow = new ItemStack(Items.ARROW, 8);
        p.setItemInHand(InteractionHand.MAIN_HAND, bow);
        p.getInventory().setItem(1, at(arrow, K));
        check(p.getProjectile(bow).isEmpty(), "a normal bow finds no ammo in 1/8 arrows alone");
        p.getInventory().setItem(2, at(arrow, -2));
        check(p.getProjectile(bow).isEmpty(), "... nor in 1/4 arrows");
        p.getInventory().setItem(3, at(arrow, -1));
        check(ItemScale.of(p.getProjectile(bow)) == -1, "... but takes the 1/2 arrows behind them (within one lattice) (" + p.getProjectile(bow) + ")");
        p.getInventory().setItem(3, at(arrow, 1));
        check(ItemScale.of(p.getProjectile(bow)) == 1, "... or 2x arrows");
        p.getInventory().setItem(3, arrow.copy());
        check(!p.getProjectile(bow).isEmpty() && ItemScale.of(p.getProjectile(bow)) == 0, "... or normal ones");
        p.setItemInHand(InteractionHand.OFF_HAND, at(arrow, K));
        check(!p.getProjectile(bow).isEmpty() && ItemScale.of(p.getProjectile(bow)) == 0, "1/8 arrows in the other hand are passed over too");
        p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);

        ItemStack tinyBow = at(bow, K);
        p.setItemInHand(InteractionHand.MAIN_HAND, tinyBow);
        check(ItemScale.of(p.getProjectile(tinyBow)) == K, "a 1/8 bow takes the 1/8 arrows first, as vanilla's order has it (" + p.getProjectile(tinyBow) + ")");
        p.getInventory().setItem(1, ItemStack.EMPTY);
        check(ItemScale.of(p.getProjectile(tinyBow)) == -2, "... then the 1/4 arrows, never the normal ones (" + p.getProjectile(tinyBow) + ")");
        p.getInventory().setItem(2, ItemStack.EMPTY);
        check(p.getProjectile(tinyBow).isEmpty(), "a 1/8 bow can't shoot normal arrows");
        ItemStack tinyCrossbow = at(new ItemStack(Items.CROSSBOW), K);
        check(p.getProjectile(tinyCrossbow).isEmpty() && !p.getProjectile(new ItemStack(Items.CROSSBOW)).isEmpty(),
                "crossbows follow the same window (1/8: nothing, normal: the normal arrows)");
        p.getAbilities().instabuild = true;
        ItemStack free = p.getProjectile(tinyBow);
        p.getAbilities().instabuild = false;
        check(free.is(Items.ARROW) && ItemScale.of(free) == K, "in creative a 1/8 bow gets a 1/8 arrow (" + free + ")");

        // a real shot: the bow uses up the fitting arrows, not the first ones
        p.setItemInHand(InteractionHand.MAIN_HAND, bow);
        p.getInventory().setItem(1, at(arrow, K));
        p.getInventory().setItem(3, at(arrow, -1));
        bow.releaseUsing(world, p, bow.getUseDuration(p) - 20);
        List<AbstractArrow> shot = world.getEntitiesOfClass(AbstractArrow.class, AREA.inflate(16.0D));
        check(shot.size() == 1 && p.getInventory().getItem(1).getCount() == 8 && p.getInventory().getItem(3).getCount() == 7,
                "a normal bow shoots one of its 1/2 arrows and leaves the 1/8 ones (" + shot.size() + " arrows, " + p.getInventory().getItem(1) + ", "
                        + p.getInventory().getItem(3) + ")");
        for (AbstractArrow a : shot) a.discard();
        p.getInventory().clearContent();
    }

    // ------------------------------------------------------------------ stations without recipes (11.1, D158)

    private void stations(ServerLevel world) {
        ServerPlayer p = player;
        ContainerLevelAccess access = ContainerLevelAccess.create(world, STATION);

        LoomMenu loom = new LoomMenu(21, p.getInventory(), access);
        ItemStack banner = new ItemStack(Items.BANNER.pick(DyeColor.WHITE)), dye = new ItemStack(Items.DYE.pick(DyeColor.RED));
        loom.getSlot(0).set(at(banner, K));
        loom.getSlot(1).set(at(dye, K));
        loom.clickMenuButton(p, 0);
        ItemStack woven = loom.getSlot(3).getItem();
        check(!woven.isEmpty() && ItemScale.of(woven) == K && woven.has(DataComponents.BANNER_PATTERNS), "a loom weaves a 1/8 banner with 1/8 dye into a 1/8 banner (" + woven + ")");
        loom.getSlot(1).set(dye.copy());
        check(loom.getSlot(3).getItem().isEmpty(), "... and nothing with normal dye (" + loom.getSlot(3).getItem() + ")");
        loom.clickMenuButton(p, 0);
        check(loom.getSlot(3).getItem().isEmpty(), "... whichever pattern is picked");
        loom.getSlot(0).set(banner.copy());
        loom.clickMenuButton(p, 0);
        check(!loom.getSlot(3).getItem().isEmpty() && ItemScale.of(loom.getSlot(3).getItem()) == 0, "a normal banner and dye weave as vanilla");
        for (int i = 0; i < 3; i++) loom.getSlot(i).set(ItemStack.EMPTY);

        GrindstoneMenu grind = new GrindstoneMenu(22, p.getInventory(), access);
        ItemStack worn = new ItemStack(Items.DIAMOND_SWORD);
        worn.setDamageValue(1000);
        grind.getSlot(0).set(at(worn, K));
        grind.getSlot(1).set(at(worn, K));
        ItemStack ground = grind.getSlot(2).getItem();
        check(ground.is(Items.DIAMOND_SWORD) && ItemScale.of(ground) == K && ground.getDamageValue() < 1000,
                "a grindstone combines two worn 1/8 swords into a 1/8 sword (" + ground + ")");
        grind.getSlot(1).set(worn.copy());
        check(grind.getSlot(2).getItem().isEmpty(), "... and not a 1/8 sword with a normal one (" + grind.getSlot(2).getItem() + ")");
        grind.getSlot(0).set(worn.copy());
        check(grind.getSlot(2).getItem().is(Items.DIAMOND_SWORD) && ItemScale.of(grind.getSlot(2).getItem()) == 0, "two normal swords combine as vanilla");
        grind.getSlot(0).set(ItemStack.EMPTY);
        grind.getSlot(1).set(ItemStack.EMPTY);
        // experience is volume (D213): vanilla gives 23..45 points for Sharpness V
        int normal = grindXp(world, 0, 0), tiny = grindXp(world, K, 4), big = grindXp(world, 1, 8);
        check(normal >= 17 && normal <= 37, "disenchanting a normal Sharpness V sword gives vanilla's experience (biggest orb " + normal + ")");
        check(tiny <= 1, "... a 1/8 one 1/512 of it (biggest orb " + tiny + ")");
        check(big >= 149 && big <= 307, "... a 2x one 8 times as much (biggest orb " + big + ")");

        CartographyTableMenu carto = new CartographyTableMenu(23, p.getInventory(), access);
        ItemStack map = MapItem.create(world, OX, OZ, (byte) 0, false, false);
        carto.getSlot(0).set(at(map, K));
        carto.getSlot(1).set(at(new ItemStack(Items.PAPER), K));
        ItemStack bigger = carto.getSlot(2).getItem();
        check(bigger.is(Items.FILLED_MAP) && ItemScale.of(bigger) == K, "a cartography table extends a 1/8 map with 1/8 paper (" + bigger + ")");
        carto.getSlot(1).set(new ItemStack(Items.PAPER));
        check(carto.getSlot(2).getItem().isEmpty(), "... and not with normal paper (" + carto.getSlot(2).getItem() + ")");
        carto.getSlot(0).set(map.copy());
        check(carto.getSlot(2).getItem().is(Items.FILLED_MAP) && ItemScale.of(carto.getSlot(2).getItem()) == 0, "a normal map and paper work as vanilla");
        carto.getSlot(0).set(ItemStack.EMPTY);
        carto.getSlot(1).set(ItemStack.EMPTY);

        AnvilMenu anvil = new AnvilMenu(24, p.getInventory(), access);
        anvil.getSlot(0).set(at(worn, K));
        anvil.getSlot(1).set(at(new ItemStack(Items.DIAMOND), K));
        ItemStack mended = anvil.getSlot(2).getItem();
        check(mended.is(Items.DIAMOND_SWORD) && ItemScale.of(mended) == K && mended.getDamageValue() < 1000,
                "an anvil mends a 1/8 sword with a 1/8 diamond (" + mended + ")");
        anvil.getSlot(1).set(new ItemStack(Items.DIAMOND));
        check(anvil.getSlot(2).getItem().isEmpty(), "... and not with a normal diamond (" + anvil.getSlot(2).getItem() + ")");
        anvil.getSlot(1).set(worn.copy());
        check(anvil.getSlot(2).getItem().isEmpty(), "... nor with a normal sword");
        anvil.getSlot(1).set(ItemStack.EMPTY);
        anvil.setItemName("Sting");
        ItemStack named = anvil.getSlot(2).getItem();
        check(named.has(DataComponents.CUSTOM_NAME) && ItemScale.of(named) == K, "renaming a 1/8 sword alone keeps it 1/8 (" + named + ")");
        anvil.getSlot(0).set(worn.copy());
        anvil.getSlot(1).set(new ItemStack(Items.DIAMOND));
        check(anvil.getSlot(2).getItem().is(Items.DIAMOND_SWORD) && ItemScale.of(anvil.getSlot(2).getItem()) == 0, "a normal sword and diamond mend as vanilla");
        anvil.getSlot(0).set(ItemStack.EMPTY);
        anvil.getSlot(1).set(ItemStack.EMPTY);
        p.getInventory().clearContent();
    }

    /** Disenchants a Sharpness V sword of lattice k at a grindstone in the world; the biggest experience orb it gave (0: none). */
    private int grindXp(ServerLevel world, int k, int dx) {
        BlockPos pos = new BlockPos(OX + dx, OY, OZ + 11);
        GrindstoneMenu grind = new GrindstoneMenu(27, player.getInventory(), ContainerLevelAccess.create(world, pos));
        ItemStack sword = at(new ItemStack(Items.DIAMOND_SWORD), k);
        sword.enchant(world.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                .getOrThrow(net.minecraft.world.item.enchantment.Enchantments.SHARPNESS), 5);
        grind.getSlot(0).set(sword);
        ItemStack result = grind.getSlot(2).getItem();
        if (result.isEmpty() || ItemScale.of(result) != k) return -1;
        grind.getSlot(2).onTake(player, result);
        int most = 0;
        for (ExperienceOrb orb : world.getEntitiesOfClass(ExperienceOrb.class, new AABB(pos).inflate(1.0D))) {
            most = Math.max(most, orb.getValue());
            orb.discard();
        }
        return most;
    }

    // ------------------------------------------------------------------ shulker boxes (10.4, 12.3)

    private static ItemStack boxItem(int k, ItemStack... contents) {
        ItemStack box = at(new ItemStack(Items.SHULKER_BOX), k);
        box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(contents)));
        return box;
    }

    private static List<ItemStack> contents(ItemStack box) {
        List<ItemStack> out = new ArrayList<>();
        ItemContainerContents c = box.get(DataComponents.CONTAINER);
        if (c != null) c.nonEmptyItemCopyStream().forEach(out::add);
        return out;
    }

    private static List<ItemStack> boxItems(ServerLevel world, int k) {
        List<ItemStack> out = new ArrayList<>();
        for (ItemEntity e : world.getEntitiesOfClass(ItemEntity.class, AREA))
            if (e.getItem().is(Items.SHULKER_BOX) && ItemScale.of(e.getItem()) == k) out.add(e.getItem());
        return out;
    }

    /** A normal shulker box in the world takes normal and smaller items in its menu, nothing bigger (storage, D408). */
    private void worldBox(ServerLevel world) {
        world.setBlockAndUpdate(WORLD_BOX, Blocks.SHULKER_BOX.defaultBlockState());
        if (!(world.getBlockEntity(WORLD_BOX) instanceof Container c)) {
            check(false, "a shulker box block entity in the world");
            return;
        }
        ShulkerBoxMenu menu = new ShulkerBoxMenu(25, player.getInventory(), c);
        check(menu.getSlot(0).mayPlace(at(new ItemStack(Items.DIAMOND), K)) && menu.getSlot(0).mayPlace(new ItemStack(Items.DIAMOND))
                        && !menu.getSlot(0).mayPlace(at(new ItemStack(Items.DIAMOND), 1)),
                "a normal shulker box's menu takes a 1/8 diamond and a normal one, refuses a 2x one (storage, D408)");
        menu.setCarried(at(new ItemStack(Items.DIAMOND, 2), 1));
        menu.clicked(0, 0, ContainerInput.PICKUP, player);
        check(menu.getCarried().getCount() == 2 && c.getItem(0).isEmpty(), "... by click too");
        menu.setCarried(at(new ItemStack(Items.DIAMOND, 2), K));
        menu.clicked(0, 0, ContainerInput.PICKUP, player);
        check(menu.getCarried().isEmpty() && ItemScale.of(c.getItem(0)) == K && c.getItem(0).getCount() == 2,
                "... and a click puts 1/8 diamonds in, kept 1/8 (" + c.getItem(0) + " scale " + ItemScale.of(c.getItem(0)) + ")");
        c.setItem(0, ItemStack.EMPTY);
        menu.setCarried(ItemStack.EMPTY);
        menu.removed(player);

        world.setBlockAndUpdate(WORLD_BOX.east(2), Blocks.BREWING_STAND.defaultBlockState());
        if (world.getBlockEntity(WORLD_BOX.east(2)) instanceof Container stand) {
            net.minecraft.world.inventory.BrewingStandMenu brew = new net.minecraft.world.inventory.BrewingStandMenu(28, player.getInventory(), stand,
                    new net.minecraft.world.inventory.SimpleContainerData(4));
            check(!brew.getSlot(4).mayPlace(at(new ItemStack(Items.BLAZE_POWDER), K)) && brew.getSlot(4).mayPlace(new ItemStack(Items.BLAZE_POWDER))
                            && !brew.getSlot(3).mayPlace(at(new ItemStack(Items.NETHER_WART), K)) && brew.getSlot(3).mayPlace(new ItemStack(Items.NETHER_WART))
                            && !brew.getSlot(0).mayPlace(at(new ItemStack(Items.GLASS_BOTTLE), K)) && brew.getSlot(0).mayPlace(new ItemStack(Items.GLASS_BOTTLE)),
                    "a normal brewing stand's menu refuses 1/8 blaze powder, nether wart and bottles and takes normal ones");
        } else {
            check(false, "a brewing stand block entity in the world");
        }

        // the tooltip of a scaled box: its contents, then the scale line that applies to them
        try {
            ItemStack box = boxItem(K, new ItemStack(Items.DIAMOND, 5));
            List<Component> lines = box.getTooltipLines(Item.TooltipContext.EMPTY, null, TooltipFlag.NORMAL);
            boolean scale = false, listed = false;
            //#if MC >= 1.21.2
            for (Component line : lines) {
                if (!(line.getContents() instanceof TranslatableContents t)) continue;
                scale |= t.getKey().equals("tooltip.gulliver_blocks.scale");
                listed |= t.getKey().equals("item.container.item_count");
            }
            //#else
            //$$ for (Component line : lines) {
            //$$     // before 1.21.2 the box lists its contents as "<name> x<count>"
            //$$     listed |= line.getString().endsWith(" x5");
            //$$     if (!(line.getContents() instanceof TranslatableContents t)) continue;
            //$$     scale |= t.getKey().equals("tooltip.gulliver_blocks.scale");
            //$$ }
            //#endif
            check(scale && listed, "a 1/8 shulker box item's tooltip lists its contents and its scale (" + lines.size() + " lines)");
        } catch (RuntimeException e) {
            check(false, "a 1/8 shulker box item's tooltip (" + e + ")");
        }
    }

    private void placeBoxes(LatticeWorld w) {
        ServerPlayer p = player;
        Bodies.setTestSize(p, null);
        p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        p.setItemInHand(InteractionHand.MAIN_HAND, boxItem(K, new ItemStack(Items.DIAMOND, 5), new ItemStack(Items.EMERALD, 2)));
        InteractionResult a = Hands.place(p, InteractionHand.MAIN_HAND, onFloor(FLOOR_A));
        check(a.consumesAction() && state(w, BOX_A).is(Blocks.SHULKER_BOX) && p.getMainHandItem().isEmpty(),
                "a 1/8 shulker box item is placed as a 1/8 shulker box (" + a + ", " + state(w, BOX_A) + ")");
        p.setItemInHand(InteractionHand.MAIN_HAND, boxItem(K, new ItemStack(Items.GOLD_INGOT, 3)));
        InteractionResult b = Hands.place(p, InteractionHand.MAIN_HAND, onFloor(FLOOR_B));
        check(b.consumesAction() && state(w, BOX_B).is(Blocks.SHULKER_BOX), "a second one beside it (" + b + ", " + state(w, BOX_B) + ")");
        p.setItemInHand(InteractionHand.MAIN_HAND, boxItem(1, new ItemStack(Items.IRON_INGOT, 4)));
        InteractionResult big = Hands.place(p, InteractionHand.MAIN_HAND,
                new LatticeBlockHitResult(new Vec3(FLOOR_BIG.getX() + 0.5D, OY, FLOOR_BIG.getZ() + 0.5D), Direction.UP,
                        new Cell(0, FLOOR_BIG.getX(), FLOOR_BIG.getY(), FLOOR_BIG.getZ()), false));
        check(big.consumesAction() && state(w, BOX_BIG).is(Blocks.SHULKER_BOX), "a 2x shulker box item is placed as a 2x shulker box (" + big + ", " + state(w, BOX_BIG) + ")");
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    }

    private void placedBoxes(LatticeWorld w) {
        ServerPlayer p = player;
        Container a = box(w, BOX_A), b = box(w, BOX_B), big = box(w, BOX_BIG);
        check(count(a, Items.DIAMOND) == 5 && count(a, Items.EMERALD) == 2 && count(b, Items.GOLD_INGOT) == 3 && count(big, Items.IRON_INGOT) == 4,
                "the placed boxes hold their items' contents, unstamped inside their lattice (" + count(a, Items.DIAMOND) + ", " + count(a, Items.EMERALD)
                        + ", " + count(b, Items.GOLD_INGOT) + ", " + count(big, Items.IRON_INGOT) + ")");
        if (a == null) return;
        ShulkerBoxMenu menu = new ShulkerBoxMenu(26, p.getInventory(), a);
        check(ItemScale.of(menu.getSlot(0).getItem()) == K && menu.getSlot(0).getItem().is(Items.DIAMOND), "the 1/8 box's menu shows its diamonds as 1/8 ("
                + menu.getSlot(0).getItem() + ")");
        check(!menu.getSlot(5).mayPlace(new ItemStack(Items.REDSTONE)) && menu.getSlot(5).mayPlace(at(new ItemStack(Items.REDSTONE), K)),
                "... refuses normal redstone and takes 1/8 redstone");
        menu.setCarried(new ItemStack(Items.REDSTONE, 7));
        menu.clicked(5, 0, ContainerInput.PICKUP, p);
        check(menu.getCarried().getCount() == 7 && count(a, Items.REDSTONE) == 0, "... by click too (no normal item turns 1/8 in a box)");
        menu.setCarried(at(new ItemStack(Items.REDSTONE, 7), K));
        menu.clicked(5, 0, ContainerInput.PICKUP, p);
        menu.setCarried(ItemStack.EMPTY);
        menu.removed(p);
        check(count(a, Items.REDSTONE) == 7, "... and stores the 1/8 redstone without the scale (" + count(a, Items.REDSTONE) + ")");
    }

    private void boxDrops(ServerLevel world) {
        List<ItemStack> fine = boxItems(world, K), big = boxItems(world, 1);
        List<ItemStack> in = fine.isEmpty() ? List.of() : contents(fine.get(0)), inBig = big.isEmpty() ? List.of() : contents(big.get(0));
        check(fine.size() == 1 && boxItems(world, 0).isEmpty() && in.size() == 1 && in.get(0).is(Items.GOLD_INGOT) && in.get(0).getCount() == 3
                        && ItemScale.of(in.get(0)) == 0,
                "the broken 1/8 box dropped one 1/8 box item holding its 3 gold ingots, unstamped inside (" + fine + " " + in + ")");
        check(big.size() == 1 && inBig.size() == 1 && inBig.get(0).is(Items.IRON_INGOT) && inBig.get(0).getCount() == 4 && ItemScale.of(inBig.get(0)) == 0,
                "the broken 2x box dropped one 2x box item holding its 4 iron ingots (" + big + " " + inBig + ")");
        // a destroyed box item spills its contents at its scale
        for (ItemEntity e : world.getEntitiesOfClass(ItemEntity.class, AREA))
            if (e.getItem().is(Items.SHULKER_BOX)) e.hurtServer(world, world.damageSources().generic(), 100.0F);
    }

    private void spilled(ServerLevel world) {
        int gold = 0, iron = 0, other = 0;
        List<ItemStack> others = new ArrayList<>();
        for (ItemEntity e : world.getEntitiesOfClass(ItemEntity.class, AREA)) {
            ItemStack s = e.getItem();
            // what decaying leaves of a tree the area preparation cut drop now and then (round 12: a sapling turned up)
            if (s.is(Items.OAK_SAPLING) || s.is(Items.STICK) || s.is(Items.APPLE)) continue;
            if (s.is(Items.GOLD_INGOT) && ItemScale.of(s) == K) gold += s.getCount();
            else if (s.is(Items.IRON_INGOT) && ItemScale.of(s) == 1) iron += s.getCount();
            else {
                other += s.getCount();
                others.add(s);
            }
        }
        check(gold == 3 && iron == 4 && other == 0, "the destroyed box items spilled 3 1/8 gold ingots and 4 2x iron ingots (" + gold + ", " + iron + ", other " + other
                + (others.isEmpty() ? "" : " " + others) + ")");
        clear(world);
    }
}
