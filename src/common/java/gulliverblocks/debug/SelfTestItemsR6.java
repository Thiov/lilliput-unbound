package gulliverblocks.debug;

import com.mojang.authlib.GameProfile;
import gulliverblocks.api.Bodies;
import gulliverblocks.api.ItemScale;
import gulliverblocks.frame.GulliverFrames;
import gulliverblocks.hands.Hands;
import gulliverblocks.hands.LatticeBlockHitResult;
import gulliverblocks.init.GBItems;
import gulliverblocks.item.ItemLaws;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import gulliverblocks.matter.Carry;
import gulliverblocks.platform.Services;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.StonecutterMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * Round 6 items (owner, play-test 6; D310-D319), part index 19. One relative holding law for every size: a body
 * holds, uses and carries items up to 8 times its own size (D310); a bigger item is inert (D311: no use, placing,
 * eating, shield, bow, bucket, totem, weapon power, tool power) and can't be carried at all (D316: no pickup, no
 * taking it out of a menu, dropped when the body shrinks), creative players exempt (D317); armor and gliders fit
 * only the body's own lattice (D313); carried drops come out at the biggest size the body holds (D318); Gulliver's
 * {@code ItemScale.Holding} answers the same law (D312) when Gulliver has it.
 */
public final class SelfTestItemsR6 implements SelfTestPart {
    private static final int OX = SelfTestPart.origin(19), OY = 104, OZ = SelfTestPart.origin(19);
    private static final BlockPos CAULDRON = new BlockPos(OX + 6, OY, OZ + 2);
    private static final BlockPos FLOOR = new BlockPos(OX + 2, OY - 1, OZ + 2);

    private ServerPlayer tiny, normal, creative;

    @Override
    public String name() {
        return "R6 items";
    }

    private static void check(boolean ok, String what) {
        SelfTest.check(ok, "R6 items: " + what);
    }

    private static ServerPlayer player(MinecraftServer server, ServerLevel world, String name, boolean creative) {
        ServerPlayer p = new ServerPlayer(server, world, new GameProfile(UUID.nameUUIDFromBytes(("gulliver_blocks_" + name).getBytes()), name),
                ClientInformation.createDefault()) {
            @Override
            public void sendSystemMessage(Component message, boolean overlay) {
            }

            @Override
            public boolean isCreative() {
                return creative || super.isCreative();
            }
        };
        p.setPos(OX + 2.5D, OY, OZ + 2.5D);
        return p;
    }

    private static ItemStack at(Item item, int k) {
        return ItemScale.with(new ItemStack(item), k);
    }

    private static void hold(ServerPlayer p, ItemStack main, ItemStack off) {
        p.setItemInHand(InteractionHand.MAIN_HAND, main);
        p.setItemInHand(InteractionHand.OFF_HAND, off);
    }

    @Override
    public void place(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        if (tick == 0) {
            SelfTest.forceArea(world, OX - 16, OZ - 16, OX + 32, OZ + 32, true);
            BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
            for (int x = OX - 2; x <= OX + 14; x++)
                for (int z = OZ - 2; z <= OZ + 14; z++)
                    for (int y = OY - 1; y <= OY + 4; y++)
                        world.setBlock(m.set(x, y, z), y == OY - 1 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            world.setBlock(CAULDRON, Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3), Block.UPDATE_CLIENTS);
            tiny = player(server, world, "gb_r6i_tiny", false);
            normal = player(server, world, "gb_r6i_normal", false);
            creative = player(server, world, "gb_r6i_creative", true);
        } else if (tick == 20) {
            law();
            inert(world, w);
            armor(world);
            carry(world);
            menus(world);
            shrinking(world);
            gulliver();
            for (ServerPlayer p : new ServerPlayer[]{tiny, normal, creative}) Bodies.setTestSize(p, null);
        } else if (tick == 21) {
            for (ItemEntity e : world.getEntitiesOfClass(ItemEntity.class, new AABB(OX - 4, OY - 2, OZ - 4, OX + 16, OY + 8, OZ + 16))) e.discard();
            SelfTest.forceArea(world, OX - 16, OZ - 16, OX + 32, OZ + 32, false);
        }
    }

    @Override
    public void verify(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
    }

    // ------------------------------------------------------------------ the law (D310)

    private void law() {
        ServerPlayer p = tiny;
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        Bodies.setTestSize(p, 0.125D);
        check(ItemLaws.canHold(p, sword) && !ItemLaws.canHold(p, ItemScale.with(sword, 1)), "a 1/8 body holds a normal item, not a 2x one");
        check(ItemLaws.ratio(p, sword) == 1.0D && ItemLaws.ratio(p, ItemScale.with(sword, -2)) == 1.0D && ItemLaws.ratio(p, ItemScale.with(sword, -3)) == 1.0D,
                "between its size and 8 times it an item works at ratio 1 for a 1/8 body (1/8, 1/4, normal)");
        Bodies.setTestSize(p, 0.5D);
        check(ItemLaws.canHold(p, ItemScale.with(sword, 2)) && !ItemLaws.canHold(p, ItemScale.with(sword, 3)), "a 1/2 body holds a 4x item, not an 8x one");
        Bodies.setTestSize(p, null);
        check(ItemLaws.canHold(p, ItemScale.with(sword, 3)) && !ItemLaws.canHold(p, ItemScale.with(sword, 4)), "a normal body holds an 8x item, not a 16x one");
        check(ItemLaws.ratio(p, ItemScale.with(sword, 3)) == 1.0D && ItemLaws.ratio(p, ItemScale.with(sword, -3)) == 0.125D,
                "a normal body: an 8x item at ratio 1, a 1/8 one keeps 1/8");
        Bodies.setTestSize(p, 2.0D);
        check(ItemLaws.canHold(p, ItemScale.with(sword, 4)) && !ItemLaws.canHold(p, ItemScale.with(sword, 5)), "a 2x body holds a 16x item, not a 32x one");
        Bodies.setTestSize(p, 1.0D / 16.0D);
        check(ItemLaws.canHold(p, ItemScale.with(sword, -1)) && !ItemLaws.canHold(p, sword), "a 1/16 body holds a 1/2 item, not a normal one");
        Bodies.setTestSize(p, 0.125D);
        check(ItemLaws.canHold(p, ItemScale.with(new ItemStack(GBItems.LATTICE_WAND), 3)), "the Lattice Wand is always its holder's size (D284)");
        Bodies.setTestSize(p, null);
    }

    // ------------------------------------------------------------------ a too-big item is inert (D311)

    private void inert(ServerLevel world, LatticeWorld w) {
        ServerPlayer p = tiny;
        Bodies.setTestSize(p, 0.125D);
        BlockHitResult top = new BlockHitResult(new Vec3(FLOOR.getX() + 0.5D, OY, FLOOR.getZ() + 0.5D), Direction.UP, FLOOR, false);

        // a block: no placing, on the lattice path and on vanilla's
        ItemStack bigStone = ItemScale.with(new ItemStack(Items.STONE, 4), 1);
        hold(p, bigStone, ItemStack.EMPTY);
        InteractionResult r = Hands.place(p, InteractionHand.MAIN_HAND,
                new LatticeBlockHitResult(top.getLocation(), Direction.UP, new Cell(0, FLOOR.getX(), FLOOR.getY(), FLOOR.getZ()), false));
        InteractionResult v = p.gameMode.useItemOn(p, world, bigStone, InteractionHand.MAIN_HAND, top);
        check(!r.consumesAction() && !v.consumesAction() && p.getMainHandItem().getCount() == 4 && world.getBlockState(FLOOR.above()).isAir(),
                "a 1/8 body can't place a 2x stone (lattice " + r + ", vanilla " + v + ")");
        ItemStack stone = new ItemStack(Items.STONE, 4);
        hold(p, stone, ItemStack.EMPTY);
        check(ItemLaws.mayUse(p, stone, InteractionHand.MAIN_HAND), "... but may place a normal one");

        // food
        ItemStack bigApple = at(Items.APPLE, 1);
        hold(p, bigApple, ItemStack.EMPTY);
        check(bigApple.use(world, p, InteractionHand.MAIN_HAND) == InteractionResult.FAIL && !p.isUsingItem(), "a 1/8 body can't eat a 2x apple");
        ItemStack apple = new ItemStack(Items.APPLE);
        hold(p, apple, ItemStack.EMPTY);
        p.getFoodData().setFoodLevel(10);
        InteractionResult eat = apple.use(world, p, InteractionHand.MAIN_HAND);
        check(eat.consumesAction() && p.isUsingItem(), "... but starts eating a normal one (" + eat + ")");
        p.stopUsingItem();

        // shield, bow, throwing
        hold(p, ItemStack.EMPTY, at(Items.SHIELD, 1));
        check(p.getOffhandItem().use(world, p, InteractionHand.OFF_HAND) == InteractionResult.FAIL && !p.isUsingItem() && !p.isBlocking(),
                "a 1/8 body can't hold up a 2x shield");
        p.getInventory().add(new ItemStack(Items.ARROW, 16));
        hold(p, at(Items.BOW, 1), ItemStack.EMPTY);
        check(p.getMainHandItem().use(world, p, InteractionHand.MAIN_HAND) == InteractionResult.FAIL && !p.isUsingItem(), "... nor draw a 2x bow");
        ItemStack balls = ItemScale.with(new ItemStack(Items.SNOWBALL, 4), 1);
        hold(p, balls, ItemStack.EMPTY);
        check(balls.use(world, p, InteractionHand.MAIN_HAND) == InteractionResult.FAIL && balls.getCount() == 4, "... nor throw a 2x snowball");
        p.getInventory().clearContent();

        // buckets: no use in the air, none on a cauldron (the cauldron is used as with an empty hand)
        ItemStack bigBucket = at(Items.BUCKET, 1);
        hold(p, bigBucket, ItemStack.EMPTY);
        check(bigBucket.use(world, p, InteractionHand.MAIN_HAND) == InteractionResult.FAIL, "a 1/8 body can't use a 2x bucket");
        BlockState cauldron = world.getBlockState(CAULDRON);
        BlockHitResult cHit = new BlockHitResult(Vec3.atCenterOf(CAULDRON), Direction.UP, CAULDRON, false);
        //#if MC >= 1.21.2
        InteractionResult c = cauldron.useItemOn(bigBucket, world, p, InteractionHand.MAIN_HAND, cHit);
        check(c instanceof InteractionResult.TryEmptyHandInteraction && world.getBlockState(CAULDRON).is(Blocks.WATER_CAULDRON)
        //#elif MC < 1.20.5
        //$$ InteractionResult c = cauldron.use(world, p, InteractionHand.MAIN_HAND, cHit);
        //$$ check(!c.consumesAction() && world.getBlockState(CAULDRON).is(Blocks.WATER_CAULDRON)
        //#else
        //$$ net.minecraft.world.ItemInteractionResult c = cauldron.useItemOn(bigBucket, world, p, InteractionHand.MAIN_HAND, cHit);
        //$$ check(c == net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION && world.getBlockState(CAULDRON).is(Blocks.WATER_CAULDRON)
        //#endif
                        && p.getMainHandItem().is(Items.BUCKET),
                "... nor fill a 2x bucket from a cauldron (" + c + ")");
        ItemStack bucket = new ItemStack(Items.BUCKET);
        hold(p, bucket, ItemStack.EMPTY);
        //#if MC >= 1.21.2
        InteractionResult c2 = world.getBlockState(CAULDRON).useItemOn(bucket, world, p, InteractionHand.MAIN_HAND, cHit);
        //#elif MC < 1.20.5
        //$$ InteractionResult c2 = world.getBlockState(CAULDRON).use(world, p, InteractionHand.MAIN_HAND, cHit);
        //#else
        //$$ net.minecraft.world.ItemInteractionResult c2 = world.getBlockState(CAULDRON).useItemOn(bucket, world, p, InteractionHand.MAIN_HAND, cHit);
        //#endif
        check(c2.consumesAction() && world.getBlockState(CAULDRON).is(Blocks.CAULDRON),
                "... but fills a normal bucket from it (" + c2 + ", " + world.getBlockState(CAULDRON) + ")");
        p.getInventory().clearContent();

        // weapons and tools: the fist's attack, a hand's mining and drops
        hold(p, at(Items.DIAMOND_SWORD, 1), ItemStack.EMPTY);
        check(p.getWeaponItem().isEmpty() && Math.abs(p.getCurrentItemAttackStrengthDelay() - 5.0F) < 1e-4,
                "a 2x sword in a 1/8 hand is no weapon: the fist's attack and cooldown (" + p.getCurrentItemAttackStrengthDelay() + ")");
        hold(p, new ItemStack(Items.DIAMOND_SWORD), ItemStack.EMPTY);
        check(p.getWeaponItem().is(Items.DIAMOND_SWORD), "... a normal sword is one");
        BlockState s = Blocks.STONE.defaultBlockState();
        hold(p, ItemStack.EMPTY, ItemStack.EMPTY);
        float hand = p.getDestroySpeed(s);
        hold(p, at(Items.DIAMOND_PICKAXE, 1), ItemStack.EMPTY);
        float big = p.getDestroySpeed(s);
        boolean bigDrops = p.hasCorrectToolForDrops(s);
        hold(p, new ItemStack(Items.DIAMOND_PICKAXE), ItemStack.EMPTY);
        float fits = p.getDestroySpeed(s);
        boolean drops = p.hasCorrectToolForDrops(s);
        check(Math.abs(big - hand) < 1e-5 && !bigDrops, "a 2x pickaxe in a 1/8 hand mines stone like the hand, without drops (" + big + " vs " + hand + ")");
        check(fits > hand * 2.0F && drops, "... a normal pickaxe as a pickaxe at the body's size, with drops (" + fits + ")");

        // entities: shears
        Sheep sheep = new Sheep(EntityTypes.SHEEP, world);
        sheep.setPos(OX + 3.5D, OY, OZ + 3.5D);
        hold(p, at(Items.SHEARS, 1), ItemStack.EMPTY);
        InteractionResult shear = p.interactOn(sheep, InteractionHand.MAIN_HAND, sheep.position());
        check(!shear.consumesAction() && !sheep.isSheared(), "a 1/8 body can't shear a sheep with 2x shears (" + shear + ")");
        hold(p, new ItemStack(Items.SHEARS), ItemStack.EMPTY);
        InteractionResult shear2 = p.interactOn(sheep, InteractionHand.MAIN_HAND, sheep.position());
        check(shear2.consumesAction() && sheep.isSheared(), "... but with normal shears (" + shear2 + ")");
        sheep.discard();

        // totems, on a mob (the same LivingEntity path; a connectionless player can't die cleanly)
        check(saved(world, at(Items.TOTEM_OF_UNDYING, 1)) == Boolean.FALSE, "a 2x totem of undying doesn't save a 1/8 body");
        check(saved(world, new ItemStack(Items.TOTEM_OF_UNDYING)) == Boolean.TRUE, "... a normal one does");

        hold(p, ItemStack.EMPTY, ItemStack.EMPTY);
        Bodies.setTestSize(p, null);
    }

    /** Whether a 1/8 zombie holding this totem survives a deadly hit. */
    private static Boolean saved(ServerLevel world, ItemStack totem) {
        Zombie z = new Zombie(world);
        z.setPos(OX + 8.5D, OY, OZ + 8.5D);
        Bodies.setTestSize(z, 0.125D);
        z.setItemSlot(EquipmentSlot.MAINHAND, totem);
        z.hurtServer(world, world.damageSources().generic(), 1000.0F);
        boolean alive = z.isAlive() && !z.isDeadOrDying();
        Bodies.setTestSize(z, null);
        z.discard();
        return alive;
    }

    // ------------------------------------------------------------------ armor only at your own size (D313)

    private void armor(ServerLevel world) {
        ServerPlayer p = tiny;
        Bodies.setTestSize(p, 0.125D);
        check(!p.isEquippableInSlot(new ItemStack(Items.IRON_HELMET), EquipmentSlot.HEAD)
                        && !p.isEquippableInSlot(at(Items.IRON_HELMET, -2), EquipmentSlot.HEAD)
                        && p.isEquippableInSlot(at(Items.IRON_HELMET, -3), EquipmentSlot.HEAD),
                "a 1/8 body can't wear a normal or 1/4 helmet, only a 1/8 one");
        ItemStack helmet = new ItemStack(Items.IRON_HELMET);
        hold(p, helmet, ItemStack.EMPTY);
        InteractionResult on = helmet.use(world, p, InteractionHand.MAIN_HAND);
        check(!on.consumesAction() && p.getItemBySlot(EquipmentSlot.HEAD).isEmpty(), "putting a normal helmet on by use is refused (" + on + ")");
        ItemStack small = at(Items.IRON_HELMET, -3);
        hold(p, small, ItemStack.EMPTY);
        InteractionResult on2 = small.use(world, p, InteractionHand.MAIN_HAND);
        check(on2.consumesAction() && p.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET) && ItemScale.of(p.getItemBySlot(EquipmentSlot.HEAD)) == -3,
                "... a 1/8 one goes on (" + on2 + ")");
        check(!p.isEquippableInSlot(new ItemStack(Items.ELYTRA), EquipmentSlot.CHEST) && !p.isEquippableInSlot(at(Items.ELYTRA, -2), EquipmentSlot.CHEST)
                        && p.isEquippableInSlot(at(Items.ELYTRA, -3), EquipmentSlot.CHEST),
                "a 1/8 body can't wear a normal or 1/4 elytra, only a 1/8 one");
        p.setItemSlot(EquipmentSlot.CHEST, at(Items.ELYTRA, -2));
        ItemLaws.tickPlayer(p);
        check(p.getItemBySlot(EquipmentSlot.CHEST).isEmpty() && p.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET),
                "a worn 1/4 elytra comes off a 1/8 body, the 1/8 helmet stays");
        p.getInventory().clearContent();
        for (EquipmentSlot slot : EquipmentSlot.values()) p.setItemSlot(slot, ItemStack.EMPTY);
        Bodies.setTestSize(p, null);
    }

    // ------------------------------------------------------------------ carrying: pickup and drops (D316, D318)

    private static ItemEntity drop(ServerLevel world, ItemStack stack, double dx) {
        ItemEntity e = new ItemEntity(world, OX + 10.5D + dx, OY, OZ + 10.5D, stack);
        e.setNoPickUpDelay();
        e.setDeltaMovement(Vec3.ZERO);
        world.addFreshEntity(e);
        return e;
    }

    private void carry(ServerLevel world) {
        check(Carry.carriedLattice(1, 0.125D) == 0 && Carry.carriedLattice(3, 0.5D) == 2 && Carry.carriedLattice(3, 1.0D) == 3
                        && Carry.carriedLattice(0, 0.125D) == 0 && Carry.carriedLattice(-3, 0.125D) == -3,
                "carried drops: up to 8 times the body as they are, bigger ones at the biggest size it holds (1/8: normal, 1/2: 4x; D318)");
        ServerPlayer p = tiny;
        p.getInventory().clearContent();
        Bodies.setTestSize(p, 0.125D);
        ItemEntity big = drop(world, ItemScale.with(new ItemStack(Items.DIAMOND, 3), 1), 0.0D);
        ItemEntity fit = drop(world, new ItemStack(Items.DIAMOND, 2), 1.0D);
        big.playerTouch(p);
        fit.playerTouch(p);
        check(!big.isRemoved() && !p.getInventory().contains(ItemScale.with(new ItemStack(Items.DIAMOND), 1)),
                "a 1/8 body can't pick up a 2x item: it stays on the ground");
        check(fit.isRemoved() && p.getInventory().countItem(Items.DIAMOND) == 2, "... but picks up a normal one");
        normal.getInventory().clearContent();
        big.playerTouch(normal);
        check(big.isRemoved() && normal.getInventory().contains(ItemScale.with(new ItemStack(Items.DIAMOND), 1)), "a normal body picks the 2x item up");
        Bodies.setTestSize(creative, 0.125D);
        ItemEntity big2 = drop(world, ItemScale.with(new ItemStack(Items.EMERALD), 1), 2.0D);
        big2.playerTouch(creative);
        check(big2.isRemoved() && creative.getInventory().countItem(Items.EMERALD) == 1, "a creative 1/8 player is exempt: it picks the 2x item up (D317)");
        creative.getInventory().clearContent();
        normal.getInventory().clearContent();
        p.getInventory().clearContent();
        Bodies.setTestSize(creative, null);
        Bodies.setTestSize(p, null);
    }

    // ------------------------------------------------------------------ menus (D316)

    private void menus(ServerLevel world) {
        ServerPlayer p = tiny;
        Bodies.setTestSize(p, 0.125D);
        SimpleContainer chest = new SimpleContainer(27);
        chest.setItem(0, ItemScale.with(new ItemStack(Items.GOLD_INGOT, 2), 1));
        chest.setItem(1, new ItemStack(Items.GOLD_INGOT, 3));
        ChestMenu menu = ChestMenu.threeRows(31, p.getInventory(), chest);
        menu.clicked(0, 0, ContainerInput.PICKUP, p);
        boolean pick = menu.getCarried().isEmpty() && chest.getItem(0).getCount() == 2;
        menu.clicked(0, 0, ContainerInput.QUICK_MOVE, p);
        boolean quick = chest.getItem(0).getCount() == 2;
        menu.clicked(0, 0, ContainerInput.SWAP, p);
        boolean swap = chest.getItem(0).getCount() == 2 && p.getInventory().getItem(0).isEmpty();
        check(pick && quick && swap, "a 1/8 player can't take a 2x item out of a chest: click, shift-click or swap (" + pick + quick + swap + ")");
        menu.clicked(1, 0, ContainerInput.PICKUP, p);
        check(menu.getCarried().getCount() == 3 && ItemScale.of(menu.getCarried()) == 0, "... but takes a normal one");
        menu.setCarried(ItemStack.EMPTY);
        menu.removed(p);
        ChestMenu menu2 = ChestMenu.threeRows(32, normal.getInventory(), chest);
        menu2.clicked(0, 0, ContainerInput.PICKUP, normal);
        check(menu2.getCarried().getCount() == 2 && ItemScale.of(menu2.getCarried()) == 1, "a normal player takes the 2x item");
        menu2.setCarried(ItemStack.EMPTY);

        ContainerLevelAccess access = ContainerLevelAccess.create(world, new BlockPos(OX, OY, OZ));
        StonecutterMenu cutter = new StonecutterMenu(33, p.getInventory(), access);
        cutter.container.setItem(0, at(Items.STONE, 1));
        cutter.clickMenuButton(p, 0);
        ItemStack cut = cutter.getSlot(1).getItem();
        cutter.clicked(1, 0, ContainerInput.PICKUP, p);
        boolean took = !cutter.getCarried().isEmpty();
        cutter.clicked(1, 0, ContainerInput.QUICK_MOVE, p);
        check(!cut.isEmpty() && ItemScale.of(cut) == 1 && !took && !cutter.getSlot(1).getItem().isEmpty() && cutter.container.getItem(0).getCount() == 1,
                "a 1/8 player can't take a 2x result out of a stonecutter (" + cut + ")");
        cutter.container.setItem(0, ItemStack.EMPTY);
        p.getInventory().clearContent();
        normal.getInventory().clearContent();
        Bodies.setTestSize(p, null);
    }

    // ------------------------------------------------------------------ shrinking drops what can't be carried (D316)

    private void shrinking(ServerLevel world) {
        ServerPlayer p = tiny;
        p.getInventory().clearContent();
        Bodies.setTestSize(p, null);
        p.setPos(OX + 6.5D, OY, OZ + 10.5D);
        p.getInventory().setItem(0, at(Items.DIAMOND_SWORD, 1));
        p.getInventory().setItem(1, new ItemStack(Items.IRON_SWORD));
        p.getInventory().setSelectedSlot(0);
        p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        ItemLaws.tickPlayer(p);
        check(p.getInventory().getItem(0).is(Items.DIAMOND_SWORD) && p.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET),
                "at size 1 the player keeps a 2x sword and wears a normal helmet");
        p.setItemSlot(EquipmentSlot.CHEST, at(Items.IRON_CHESTPLATE, 1));
        Bodies.setTestSize(p, 0.125D);
        ItemLaws.tickPlayer(p);
        int bigSwords = 0, bigPlates = 0;
        for (ItemEntity e : world.getEntitiesOfClass(ItemEntity.class, new AABB(p.blockPosition()).inflate(3.0D))) {
            if (e.getItem().is(Items.DIAMOND_SWORD) && ItemScale.of(e.getItem()) == 1) bigSwords++;
            if (e.getItem().is(Items.IRON_CHESTPLATE) && ItemScale.of(e.getItem()) == 1) bigPlates++;
        }
        check(bigSwords == 1 && p.getInventory().countItem(Items.DIAMOND_SWORD) == 0,
                "shrinking from 1 to 1/8 drops the 2x sword at its feet (" + bigSwords + " on the ground)");
        check(p.getInventory().countItem(Items.IRON_SWORD) == 1, "... and keeps the normal sword");
        check(bigPlates == 1 && p.getItemBySlot(EquipmentSlot.CHEST).isEmpty(), "... the worn 2x chestplate comes off and drops too (" + bigPlates + ")");
        check(p.getItemBySlot(EquipmentSlot.HEAD).isEmpty() && p.getInventory().countItem(Items.IRON_HELMET) == 1,
                "... the normal helmet no longer fits and goes to the inventory (it can still be carried)");

        ServerPlayer c = creative;
        c.getInventory().clearContent();
        Bodies.setTestSize(c, 0.125D);
        c.getInventory().setItem(0, at(Items.DIAMOND_SWORD, 1));
        ItemLaws.tickPlayer(c);
        check(c.getInventory().getItem(0).is(Items.DIAMOND_SWORD), "a creative 1/8 player keeps a 2x sword (inert, D317)");
        c.getInventory().clearContent();
        p.getInventory().clearContent();
        for (EquipmentSlot slot : EquipmentSlot.values()) p.setItemSlot(slot, ItemStack.EMPTY);
        Bodies.setTestSize(c, null);
        Bodies.setTestSize(p, null);
    }

    // ------------------------------------------------------------------ Gulliver's ItemScale.Holding (D312)

    private void gulliver() {
        if (!Services.platform().isModLoaded("gulliver")) {
            check(GulliverFrames.holding() == null, "without Gulliver no holding provider is installed");
            return;
        }
        Class<?> type;
        try {
            type = Class.forName("gulliver.api.ItemScale$Holding");
        } catch (ClassNotFoundException e) {
            check(GulliverFrames.holding() == null, "Gulliver without ItemScale.Holding: the holding provider is skipped");
            return;
        }
        Object h = GulliverFrames.holding();
        if (h == null || !type.isInstance(h)) {
            check(false, "Gulliver has ItemScale.Holding: the holding law is installed (" + h + ")");
            return;
        }
        ServerPlayer p = tiny;
        Bodies.setTestSize(p, 0.125D);
        try {
            java.lang.reflect.Method can = type.getMethod("canHold", LivingEntity.class, ItemStack.class);
            Object small = can.invoke(h, p, new ItemStack(Items.PAPER));
            Object big = can.invoke(h, p, at(Items.PAPER, 1));
            check(Boolean.TRUE.equals(small) && Boolean.FALSE.equals(big), "Gulliver's ItemScale.Holding: a 1/8 body holds normal paper, not 2x paper ("
                    + small + ", " + big + ")");
            check(h.equals(h) && !h.equals(new Object()) && h.toString() != null && h.hashCode() == System.identityHashCode(h),
                    "the holding provider answers equals, hashCode and toString");
        } catch (ReflectiveOperationException | RuntimeException e) {
            check(false, "Gulliver's ItemScale.Holding answers (" + e + ")");
        }
        Bodies.setTestSize(p, null);
    }
}
