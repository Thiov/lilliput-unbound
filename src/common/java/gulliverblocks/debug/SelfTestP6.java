package gulliverblocks.debug;

import com.mojang.authlib.GameProfile;
import gulliverblocks.api.Bodies;
import gulliverblocks.api.ItemScale;
import gulliverblocks.block.GulliverPressBlock;
import gulliverblocks.init.GBBlocks;
import gulliverblocks.init.GBComponents;
import gulliverblocks.item.Boundary;
import gulliverblocks.item.HandlingLaw;
import gulliverblocks.item.ItemLaws;
import gulliverblocks.item.Portions;
import gulliverblocks.item.Press;
import gulliverblocks.item.ScaledRecipes;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.inventory.StonecutterMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * P6 self-test (area index 3): the item laws on a real (connectionless)
 * player through the hooked vanilla methods, portions through
 * {@code ItemStack.finishUsingItem}, boundary stamping with real 1/8 block
 * entities placed by the octree (a 1/8 furnace smelting into a 1/8 hopper
 * into a 1/8 chest, unmodified), hoppers and item entities at the
 * boundary, and the recipe wrapper through {@link RecipeManager}.
 */
public final class SelfTestP6 implements SelfTestPart {
    private static final int OX = SelfTestPart.origin(3), OY = 104, OZ = SelfTestPart.origin(3);
    /** The world cell holding the 1/8 furnace (top), hopper and chest (bottom). */
    private static final int MX = OX + 4, MZ = OZ + 4;
    private static final int K = -3;

    private ServerPlayer player;

    @Override
    public String name() {
        return "P6 things";
    }

    private static void check(boolean ok, String what) {
        SelfTest.check(ok, "P6 " + what);
    }

    private static Cell fine(int dy) {
        return new Cell(K, (MX << 3) + 3, (OY << 3) + dy, (MZ << 3) + 3);
    }

    private static BlockEntity fineBe(LatticeWorld w, int dy) {
        LatticeWorld.At at = w.at(fine(dy));
        return at == null ? null : at.level().getBlockEntity(at.pos());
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
            player = new ServerPlayer(server, world, new GameProfile(UUID.nameUUIDFromBytes("lilliput_unbound_p6".getBytes()), "gb_p6"), ClientInformation.createDefault());
            player.setPos(OX + 0.5D, OY, OZ + 0.5D);
            laws(world);
            portions(world);
            recipes(server, world);
        } else if (tick == 1) {
            // not at tick 0: the core test checks then that 1/8 tile 0 0 is still empty
            boundarySetup(world, w);
            pressSetup(world);
        } else if (tick == 2) {
            boundaryStart(w);
        } else if (tick == 80) {
            pressCheck(world);
        } else if (tick == 420) {
            boundaryEnd(world, w);
            Bodies.setTestSize(player, null);
            SelfTest.forceArea(world, OX - 16, OZ - 16, OX + 32, OZ + 32, false);
        }
    }

    @Override
    public void verify(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        if (tick == 0) SelfTest.forceArea(world, OX - 16, OZ - 16, OX + 32, OZ + 32, true);
        if (tick != 20) return;
        BlockEntity chest = fineBe(w, 0);
        ItemStack ingot = chest instanceof Container c ? first(c, Items.IRON_INGOT) : ItemStack.EMPTY;
        check(!ingot.isEmpty() && ItemScale.of(ingot) == 0, "the 1/8 chest still holds its unstamped iron ingot after the restart (" + ingot + ")");
        SelfTest.forceArea(world, OX - 16, OZ - 16, OX + 32, OZ + 32, false);
    }

    // ------------------------------------------------------------------ handling laws (10.2)

    private static ItemStack at(ItemStack stack, int k) {
        return ItemScale.with(stack, k);
    }

    private void laws(ServerLevel world) {
        ServerPlayer p = player;
        Bodies.setTestSize(p, null);
        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);

        // attack cooldown through Player.getCurrentItemAttackStrengthDelay
        p.setItemInHand(InteractionHand.MAIN_HAND, sword.copy());
        float vanilla = p.getCurrentItemAttackStrengthDelay();
        p.setItemInHand(InteractionHand.MAIN_HAND, at(sword, -3));
        float tiny = p.getCurrentItemAttackStrengthDelay();
        check(Math.abs(tiny / vanilla - HandlingLaw.cooldown(0.125D)) < 1e-4, "a 1/8 sword in a normal hand recovers 2.83x faster ("
                + vanilla + " -> " + tiny + " ticks)");
        p.setItemInHand(InteractionHand.MAIN_HAND, at(sword, 1));
        check(Math.abs(p.getCurrentItemAttackStrengthDelay() - vanilla) < 1e-4, "a 2x sword in a normal hand swings as vanilla (ratio 1, D310)");

        // melee damage and knockback (the helpers the attack hooks call)
        float base = (float) p.getAttributeBaseValue(Attributes.ATTACK_DAMAGE);
        p.setItemInHand(InteractionHand.MAIN_HAND, sword.copy());
        check(ItemLaws.meleeDamage(p, 8.0F) == 8.0F && ItemLaws.knockback(p, 1.0F) == 1.0F, "a normal sword hits as vanilla");
        p.setItemInHand(InteractionHand.MAIN_HAND, at(sword, -3));
        check(Math.abs(ItemLaws.meleeDamage(p, 8.0F) - (base + (8.0F - base) * 0.125F)) < 1e-4, "a 1/8 sword's weapon damage x1/8 ("
                + ItemLaws.meleeDamage(p, 8.0F) + ")");
        check(Math.abs(ItemLaws.knockback(p, 1.0F) - 0.125F) < 1e-6, "a 1/8 sword's knockback x1/8");
        p.setItemInHand(InteractionHand.MAIN_HAND, at(sword, 3));
        check(ItemLaws.meleeDamage(p, 8.0F) == 8.0F, "an 8x sword hits as vanilla in a normal hand (up to 8x, ratio 1, D310)");
        Bodies.setTestSize(p, 0.125D);
        p.setItemInHand(InteractionHand.MAIN_HAND, at(sword, 1));
        check(ItemLaws.meleeDamage(p, 8.0F) == base, "a 2x sword can't be swung by a 1/8 body: only the fist's damage (D311)");
        Bodies.setTestSize(p, null);

        // durability wear through ItemStack.hurtAndBreak
        ItemStack worn = at(sword, -3);
        worn.hurtAndBreak(1, world, p, item -> {});
        check(worn.getDamageValue() == 64, "one use of a 1/8 sword by a normal body wears it 64 points (" + worn.getDamageValue() + ")");
        ItemStack big = at(new ItemStack(Items.DIAMOND_PICKAXE), 1);
        for (int i = 0; i < 400; i++) big.hurtAndBreak(1, world, p, item -> {});
        check(big.getDamageValue() == 400, "400 uses of a 2x pickaxe in a normal hand wear 400 points, as vanilla (ratio 1, D310; "
                + big.getDamageValue() + ")");
        Zombie mob = new Zombie(world);
        mob.setPos(OX + 0.5D, OY, OZ + 0.5D);
        ItemStack mobSword = at(sword, -3);
        mob.setItemSlot(EquipmentSlot.MAINHAND, mobSword);
        mobSword.hurtAndBreak(1, mob, EquipmentSlot.MAINHAND);
        check(mobSword.getDamageValue() == 64, "a normal mob wears a 1/8 sword 64 points per use too (" + mobSword.getDamageValue() + ")");
        mob.discard();
        ItemStack normal = sword.copy();
        normal.hurtAndBreak(1, world, p, item -> {});
        check(normal.getDamageValue() == 1, "a normal sword wears as vanilla");

        // mining speed ratio law through Player.getDestroySpeed
        ItemStack pick = new ItemStack(Items.DIAMOND_PICKAXE);
        p.setItemInHand(InteractionHand.MAIN_HAND, pick.copy());
        float mineVanilla = p.getDestroySpeed(Blocks.STONE.defaultBlockState());
        p.setItemInHand(InteractionHand.MAIN_HAND, at(pick, -3));
        float mineTiny = p.getDestroySpeed(Blocks.STONE.defaultBlockState());
        check(Math.abs(mineTiny / mineVanilla - 0.125F) < 1e-4, "a 1/8 pickaxe mines normal stone at 1/8 speed (" + mineVanilla + " -> " + mineTiny + ")");
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        float hand = p.getDestroySpeed(Blocks.STONE.defaultBlockState());
        Bodies.setTestSize(p, 0.125D);
        check(Math.abs(p.getDestroySpeed(Blocks.STONE.defaultBlockState()) / hand - 0.125F) < 1e-4, "a 1/8 body's hand mines normal stone at 1/8 speed");
        Bodies.setTestSize(p, null);

        // use window through ItemStack.use
        Bodies.setTestSize(p, 0.125D);
        check(at(new ItemStack(Items.STICK), 1).use(world, p, InteractionHand.MAIN_HAND) == InteractionResult.FAIL, "a 2x stick can't be used by a 1/8 body");
        Bodies.setTestSize(p, null);
        check(new ItemStack(Items.STICK).use(world, p, InteractionHand.MAIN_HAND) != InteractionResult.FAIL, "a normal stick is used as vanilla");
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TORCH));
        check(ItemLaws.mayUse(p, at(new ItemStack(Items.STICK), 3), InteractionHand.MAIN_HAND),
                "an 8x item works in one hand with the other one full (no two-handed rule, D310)");
        p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        check(ItemLaws.mayUse(p, at(new ItemStack(Items.SHIELD), 2), InteractionHand.OFF_HAND)
                        && !ItemLaws.mayUse(p, at(new ItemStack(Items.SHIELD), -2), InteractionHand.OFF_HAND),
                "a 4x shield can be held up (ratio 1), a 1/4 shield can't (r = 1/4)");

        // crossbow charge time through CrossbowItem.getChargeDuration
        int charge = CrossbowItem.getChargeDuration(new ItemStack(Items.CROSSBOW), p);
        int charge2 = CrossbowItem.getChargeDuration(at(new ItemStack(Items.CROSSBOW), 1), p);
        // with Gulliver its draw rule goes by the holder next to the weapon (D405, owner's play-test 6 rule for Gulliver's
        // size tools): a normal body cranks a 2x crossbow as a 1/2 body cranks a normal one, twice as long
        boolean gulliver = gulliverblocks.platform.Services.platform().isModLoaded("gulliver");
        //#if MC < 1.20.5
        //$$ gulliver = false; // Gulliver's own draw rule is in the crossbow's use there, not in the charge time (D478)
        //#endif
        check(charge2 == (gulliver ? 2 * charge : charge), "a 2x crossbow charges as a normal one in a normal hand (ratio 1, D310), with Gulliver "
                + "as a 1/2 body's normal one (D405; " + charge + " -> " + charge2 + ", Gulliver " + gulliver + ")");

        // fit (the player tick hook)
        p.setItemSlot(EquipmentSlot.HEAD, at(new ItemStack(Items.DIAMOND_HELMET), -3));
        p.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.DIAMOND_BOOTS));
        p.setItemSlot(EquipmentSlot.CHEST, at(new ItemStack(Items.ELYTRA), 1));
        p.setItemInHand(InteractionHand.MAIN_HAND, at(new ItemStack(Items.STICK), 2));
        ItemLaws.tickPlayer(p);
        check(p.getItemBySlot(EquipmentSlot.HEAD).isEmpty() && p.getInventory().contains(at(new ItemStack(Items.DIAMOND_HELMET), -3)),
                "a 1/8 helmet doesn't fit a normal head and goes to the inventory");
        check(p.getItemBySlot(EquipmentSlot.FEET).is(Items.DIAMOND_BOOTS), "normal boots fit");
        check(p.getItemBySlot(EquipmentSlot.CHEST).isEmpty() && p.getInventory().contains(at(new ItemStack(Items.ELYTRA), 1)),
                "a 2x elytra doesn't fit a normal body (its own lattice only, D313) and goes to the inventory");
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        p.setItemSlot(EquipmentSlot.CHEST, at(new ItemStack(Items.ELYTRA), -1));
        ItemLaws.tickPlayer(p);
        check(p.getItemBySlot(EquipmentSlot.CHEST).isEmpty(), "a 1/2 elytra doesn't fit either");
        p.getInventory().clearContent();
        for (EquipmentSlot s : EquipmentSlot.values()) p.setItemSlot(s, ItemStack.EMPTY);

        // saddles and body armor on a normal horse
        Horse horse = new Horse(EntityTypes.HORSE, world);
        check(horse.isEquippableInSlot(new ItemStack(Items.SADDLE), EquipmentSlot.SADDLE)
                        && horse.isEquippableInSlot(at(new ItemStack(Items.SADDLE), 1), EquipmentSlot.SADDLE),
                "a normal or 2x saddle fits a normal horse");
        check(!horse.isEquippableInSlot(at(new ItemStack(Items.SADDLE), -3), EquipmentSlot.SADDLE)
                        && !horse.isEquippableInSlot(at(new ItemStack(Items.IRON_HORSE_ARMOR), 2), EquipmentSlot.BODY),
                "a 1/8 saddle and 4x horse armor don't");
        horse.discard();
    }

    // ------------------------------------------------------------------ portions (10.3)

    private void portions(ServerLevel world) {
        ServerPlayer p = player;
        p.getFoodData().setFoodLevel(0);
        p.getFoodData().setSaturation(0.0F);
        Bodies.setTestSize(p, 0.125D);
        ItemStack apple = new ItemStack(Items.APPLE);
        ItemStack left = apple.finishUsingItem(world, p);
        check(p.getFoodData().getFoodLevel() == 4, "a 1/8 body's bite of a normal apple gives one apple's food at its scale (4, got "
                + p.getFoodData().getFoodLevel() + ")");
        // D301: a tiny eats a normal item as with Gulliver alone: the apple is eaten, in vanilla's time
        check(left.getCount() == 0 || left.isEmpty(), "the apple is eaten as with Gulliver alone, D301 (" + left.getCount() + ")");
        int eatTicks = new ItemStack(Items.APPLE).getUseDuration(p);
        check(eatTicks == 32, "a tiny eats it in vanilla's time (" + eatTicks + ")");
        Bodies.setTestSize(p, null);

        p.getFoodData().setFoodLevel(0);
        ItemStack crumb = at(new ItemStack(Items.APPLE), -3);
        ItemStack after = crumb.finishUsingItem(world, p);
        check(after.isEmpty() && p.getFoodData().getFoodLevel() <= 1, "a normal body eats a 1/8 apple whole for crumbs (food "
                + p.getFoodData().getFoodLevel() + ")");

        p.getFoodData().setFoodLevel(0);
        ItemStack whole = new ItemStack(Items.APPLE, 2);
        whole.finishUsingItem(world, p);
        check(whole.getCount() == 1 && p.getFoodData().getFoodLevel() == 4 && !whole.has(GBComponents.PORTION), "a normal apple is vanilla");

        // containers of things (10.4): remainders and fillings keep the container's scale
        Bodies.setTestSize(p, 0.125D);
        ItemStack bowl = at(new ItemStack(Items.MUSHROOM_STEW), K).finishUsingItem(world, p);
        check(bowl.is(Items.BOWL) && ItemScale.of(bowl) == K, "a 1/8 body eating 1/8 stew is left with a 1/8 bowl (" + bowl + ")");
        Bodies.setTestSize(p, null);
        ItemStack filled = ItemUtils.createFilledResult(at(new ItemStack(Items.BUCKET), K), p, new ItemStack(Items.WATER_BUCKET));
        check(filled.is(Items.WATER_BUCKET) && ItemScale.of(filled) == K, "filling a 1/8 bucket gives a 1/8 water bucket (" + filled + ")");
        ItemStack normalFill = ItemUtils.createFilledResult(new ItemStack(Items.GLASS_BOTTLE), p, new ItemStack(Items.HONEY_BOTTLE));
        check(normalFill.is(Items.HONEY_BOTTLE) && ItemScale.of(normalFill) == 0, "filling a normal bottle is vanilla");
        p.getInventory().clearContent();

        // potions on a normal mob (a connectionless player can't receive effects)
        Zombie drinker = new Zombie(world);
        drinker.setPos(OX + 0.5D, OY, OZ + 0.5D);
        ItemStack potion = PotionContents.createItemStack(Items.POTION, Potions.SWIFTNESS);
        int full = 3600;
        at(potion, -3).finishUsingItem(world, drinker);
        MobEffectInstance speed = drinker.getEffect(MobEffects.SPEED);
        check(speed != null && speed.getDuration() > 0 && speed.getDuration() <= full / 512 + 1 && speed.getAmplifier() == 0,
                "a normal body's sip of a 1/8 swiftness potion lasts 1/512 as long, same amplifier (" + speed + ")");
        drinker.removeAllEffects();
        potion.finishUsingItem(world, drinker);
        speed = drinker.getEffect(MobEffects.SPEED);
        check(speed != null && speed.getDuration() == full, "a normal potion lasts as vanilla (" + speed + ")");
        drinker.discard();
    }

    // ------------------------------------------------------------------ recipes (11.1)

    private void recipes(MinecraftServer server, ServerLevel world) {
        RecipeManager rm = server.getRecipeManager();
        ItemStack log = at(new ItemStack(Items.OAK_LOG), -3);
        CraftingInput one = CraftingInput.of(1, 1, List.of(log));
        Optional<RecipeHolder<CraftingRecipe>> planks = rm.getRecipeFor(RecipeType.CRAFTING, one, world);
        ItemStack result = planks.map(r -> ScaledRecipes.stamp(ScaledRecipes.scaleOf(one), r.value().assemble(one))).orElse(ItemStack.EMPTY);
        check(result.is(Items.OAK_PLANKS) && ItemScale.of(result) == -3, "a 1/8 log crafts 1/8 planks (" + result + ")");

        ItemStack tinyPlank = at(new ItemStack(Items.OAK_PLANKS), -3);
        ItemStack plank = new ItemStack(Items.OAK_PLANKS);
        check(rm.getRecipeFor(RecipeType.CRAFTING, CraftingInput.of(1, 2, List.of(tinyPlank, tinyPlank.copy())), world).isPresent(),
                "two 1/8 planks make 1/8 sticks");
        check(rm.getRecipeFor(RecipeType.CRAFTING, CraftingInput.of(1, 2, List.of(tinyPlank, plank)), world).isEmpty(),
                "a 1/8 plank and a normal plank make nothing");
        check(rm.getRecipeFor(RecipeType.CRAFTING, CraftingInput.of(1, 2, List.of(plank, plank.copy())), world).isPresent(),
                "two normal planks make sticks (vanilla)");
        check(rm.getRecipeFor(RecipeType.SMELTING, new SingleRecipeInput(at(new ItemStack(Items.RAW_IRON), -3)), world).isPresent(),
                "1/8 raw iron has a smelting recipe");
        stations(world);
        var remainders = net.minecraft.core.NonNullList.withSize(1, new ItemStack(Items.BUCKET));
        ScaledRecipes.stampAll(-3, remainders);
        check(ItemScale.of(remainders.get(0)) == -3, "remainders keep the ingredients' scale");
    }

    /** Stations without a block entity build results at their ingredients' scale (11.2). */
    private void stations(ServerLevel world) {
        ContainerLevelAccess access = ContainerLevelAccess.create(world, new BlockPos(OX, OY, OZ));
        StonecutterMenu cutter = new StonecutterMenu(11, player.getInventory(), access);
        cutter.container.setItem(0, at(new ItemStack(Items.STONE), K));
        cutter.clickMenuButton(player, 0);
        ItemStack cut = cutter.getSlot(1).getItem();
        check(!cut.isEmpty() && ItemScale.of(cut) == K, "a stonecutter cuts 1/8 stone into a 1/8 product (" + cut + ")");
        cutter.container.setItem(0, ItemStack.EMPTY);

        SmithingMenu smith = new SmithingMenu(12, player.getInventory(), access);
        smith.getSlot(0).set(at(new ItemStack(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE), K));
        smith.getSlot(1).set(at(new ItemStack(Items.DIAMOND_SWORD), K));
        smith.getSlot(2).set(at(new ItemStack(Items.NETHERITE_INGOT), K));
        ItemStack forged = smith.getSlot(3).getItem();
        check(forged.is(Items.NETHERITE_SWORD) && ItemScale.of(forged) == K, "a smithing table upgrades a 1/8 sword with 1/8 netherite into a 1/8 netherite sword (" + forged + ")");
        smith.getSlot(2).set(new ItemStack(Items.NETHERITE_INGOT));
        check(smith.getSlot(3).getItem().isEmpty(), "... and makes nothing from a 1/8 sword and normal netherite");
        for (int i = 0; i < 3; i++) smith.getSlot(i).set(ItemStack.EMPTY);
    }

    // ------------------------------------------------------------------ boundary stamping (11.2, D29)

    private BlockPos worldChest, worldHopper, worldFurnace;

    private void boundarySetup(ServerLevel world, LatticeWorld w) {
        check(w.place(K, fine(2).x(), fine(2).y(), fine(2).z(), Blocks.FURNACE.defaultBlockState(), false) == null, "place a 1/8 furnace");
        check(w.place(K, fine(1).x(), fine(1).y(), fine(1).z(), Blocks.HOPPER.defaultBlockState(), false) == null, "place a 1/8 hopper under it");
        check(w.place(K, fine(0).x(), fine(0).y(), fine(0).z(), Blocks.CHEST.defaultBlockState(), false) == null, "place a 1/8 chest under that");
        worldChest = new BlockPos(OX + 8, OY, OZ + 8);
        worldHopper = new BlockPos(OX + 8, OY, OZ + 10);
        worldFurnace = new BlockPos(OX + 10, OY, OZ + 8);
        world.setBlockAndUpdate(worldChest, Blocks.CHEST.defaultBlockState());
        world.setBlockAndUpdate(worldHopper, Blocks.HOPPER.defaultBlockState());
        world.setBlockAndUpdate(worldFurnace, Blocks.FURNACE.defaultBlockState());
    }

    private void boundaryStart(LatticeWorld w) {
        BlockEntity furnace = fineBe(w, 2), hopper = fineBe(w, 1), chest = fineBe(w, 0);
        check(furnace instanceof AbstractFurnaceBlockEntity && hopper instanceof HopperBlockEntity && chest instanceof Container,
                "the 1/8 furnace, hopper and chest are real block entities in the 1/8 lattice (" + furnace + ", " + hopper + ", " + chest + ")");
        if (!(furnace instanceof AbstractFurnaceBlockEntity f) || !(chest instanceof Container c)) return;
        check(Boundary.latticeOf(f) == K && Boundary.latticeOf(c) == K, "their containers are of lattice -3");
        // inside the lattice: unstamped items, a completely vanilla furnace
        f.setItem(0, new ItemStack(Items.RAW_IRON));
        f.setItem(1, new ItemStack(Items.COAL));
        // a stamped stack from outside enters its own lattice stripped
        ItemStack rest = HopperBlockEntity.addItem(null, c, at(new ItemStack(Items.DIAMOND), K), null);
        ItemStack stored = first(c, Items.DIAMOND);
        check(rest.isEmpty() && !stored.isEmpty() && ItemScale.of(stored) == 0, "a 1/8 diamond entering the 1/8 chest is stored without its stamp (" + stored + ")");
        ItemStack foreign = HopperBlockEntity.addItem(null, c, at(new ItemStack(Items.EMERALD), -2), null);
        check(foreign.getCount() == 1 && first(c, Items.EMERALD).isEmpty(), "a 1/4 emerald is refused by the 1/8 chest");
    }

    private void boundaryEnd(ServerLevel world, LatticeWorld w) {
        BlockEntity furnace = fineBe(w, 2), hopper = fineBe(w, 1), chest = fineBe(w, 0);
        if (!(furnace instanceof Container f) || !(hopper instanceof Container h) || !(chest instanceof Container c)) {
            check(false, "the 1/8 block entities are still there");
            return;
        }
        ItemStack ingot = first(c, Items.IRON_INGOT);
        check(!ingot.isEmpty() && ItemScale.of(ingot) == 0, "the 1/8 furnace smelted on 1/8 coal and the 1/8 hopper moved the ingot into the 1/8 chest, unstamped ("
                + ingot + "; furnace " + f.getItem(0) + "/" + f.getItem(2) + ", hopper " + first(h, Items.IRON_INGOT) + ")");

        Container wc = (Container) world.getBlockEntity(worldChest);
        Container wh = (Container) world.getBlockEntity(worldHopper);
        Container wf = (Container) world.getBlockEntity(worldFurnace);
        // across the boundary: refused both ways
        ItemStack diamond = c.getItem(slotOf(c, Items.DIAMOND)).copy();
        ItemStack back = HopperBlockEntity.addItem(c, wc, diamond.copy(), Direction.DOWN);
        check(back.getCount() == diamond.getCount() && first(wc, Items.DIAMOND).isEmpty(), "a hopper can't move a 1/8 chest's diamond into a normal chest");
        ItemStack normal = new ItemStack(Items.GOLD_INGOT, 3);
        wc.setItem(0, normal.copy());
        ItemStack in = HopperBlockEntity.addItem(wc, c, wc.getItem(0).copy(), Direction.DOWN);
        check(in.getCount() == 3 && first(c, Items.GOLD_INGOT).isEmpty(), "... nor a normal chest's gold into the 1/8 chest");
        ItemStack same = HopperBlockEntity.addItem(wc, wh, wc.getItem(0).copy(), Direction.DOWN);
        check(same.isEmpty() && !first(wh, Items.GOLD_INGOT).isEmpty(), "a normal chest to a normal hopper is vanilla");

        // item entities sucked into a normal hopper: only scale 0
        ItemEntity tiny = new ItemEntity(world, worldHopper.getX() + 0.5D, worldHopper.getY() + 1.0D, worldHopper.getZ() + 0.5D, at(new ItemStack(Items.REDSTONE, 4), K));
        ItemEntity norm = new ItemEntity(world, worldHopper.getX() + 0.5D, worldHopper.getY() + 1.0D, worldHopper.getZ() + 0.5D, new ItemStack(Items.REDSTONE, 4));
        boolean tookTiny = HopperBlockEntity.addItem(wh, tiny);
        boolean tookNorm = HopperBlockEntity.addItem(wh, norm);
        check(!tookTiny && tiny.getItem().getCount() == 4 && ItemScale.of(tiny.getItem()) == K, "a normal hopper doesn't suck in 1/8 redstone");
        check(tookNorm && !first(wh, Items.REDSTONE).isEmpty(), "... but does suck in normal redstone");

        // fuel and menus: a normal furnace and chest take no stamped items
        check(!wf.canPlaceItem(1, at(new ItemStack(Items.COAL), K)) && wf.canPlaceItem(1, new ItemStack(Items.COAL)),
                "a 1/8 coal can't fuel a normal furnace (normal coal can)");
        check(!wc.canPlaceItem(1, at(new ItemStack(Items.COAL), K)) && wc.canPlaceItem(1, new ItemStack(Items.COAL)),
                "a normal chest refuses 1/8 coal to hoppers and transfer APIs (canPlaceItem), takes normal coal");
        check(!c.canPlaceItem(1, at(new ItemStack(Items.COAL), K)) && c.canPlaceItem(1, new ItemStack(Items.COAL)),
                "the 1/8 chest itself only takes unstamped stacks (the boundary strips first)");
        world.setBlockAndUpdate(worldFurnace.east(), Blocks.BREWING_STAND.defaultBlockState());
        if (world.getBlockEntity(worldFurnace.east()) instanceof Container brew) {
            check(!brew.canPlaceItem(4, at(new ItemStack(Items.BLAZE_POWDER), K)) && brew.canPlaceItem(4, new ItemStack(Items.BLAZE_POWDER)),
                    "a normal brewing stand refuses 1/8 blaze powder");
        } else {
            check(false, "a brewing stand block entity");
        }
        Slot ws = new Slot(wc, 1, 0, 0);
        check(ws.mayPlace(at(new ItemStack(Items.COAL), K)) && ws.mayPlace(new ItemStack(Items.COAL)) && !ws.mayPlace(at(new ItemStack(Items.COAL), 1)),
                "a normal chest's menu slot takes 1/8 coal (storage, D408) and normal coal, refuses 2x coal");
        menu(c);
        check(ItemScale.of(Boundary.out(K, new ItemStack(Items.IRON_INGOT))) == K, "items leaving the lattice are stamped");
        wc.clearContent();
        wh.clearContent();
    }

    // ------------------------------------------------------------------ the Gulliver Press (11.4)

    private BlockPos press;

    private void pressSetup(ServerLevel world) {
        // conversion rules first
        List<ItemStack> eight = Press.shrink(new ItemStack(Items.DIAMOND, 5));
        check(eight.size() == 1 && eight.get(0).getCount() == 8 && ItemScale.of(eight.get(0)) == -1, "one diamond presses into 8 half diamonds (" + eight + ")");
        ItemStack back = Press.grow(eight);
        check(back != null && back.getCount() == 1 && back.is(Items.DIAMOND) && ItemScale.of(back) == 0, "8 half diamonds press back into one diamond");
        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
        sword.setDamageValue(100);
        sword.set(DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Sting"));
        List<ItemStack> swords = Press.shrink(sword);
        check(swords.size() == 8 && swords.stream().allMatch(s -> s.getDamageValue() == 100 && ItemScale.of(s) == -1 && s.has(DataComponents.CUSTOM_NAME)),
                "a sword presses into 8 half swords with the same wear and name");
        ItemStack big = Press.grow(swords);
        check(big != null && big.getDamageValue() == 100 && ItemScale.of(big) == 0, "... and back");
        check(Press.grow(List.of(new ItemStack(Items.DIAMOND, 7))) == null, "7 items don't make one");

        press = new BlockPos(OX + 1, OY, OZ + 10);
        world.setBlockAndUpdate(press, GBBlocks.PRESS.defaultBlockState());
        world.setBlockAndUpdate(press.west(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        check(world.getBlockState(press).getValue(GulliverPressBlock.POWERED), "the Press is powered by the redstone block next to it");
        ItemEntity ingot = new ItemEntity(world, press.getX() + 0.5D, press.getY() + 1.05D, press.getZ() + 0.5D, new ItemStack(Items.IRON_INGOT, 2), 0, 0, 0);
        world.addFreshEntity(ingot);
    }

    private void pressCheck(ServerLevel world) {
        int half = 0, normal = 0;
        for (ItemEntity e : world.getEntitiesOfClass(ItemEntity.class, new net.minecraft.world.phys.AABB(press).inflate(4))) {
            if (!e.getItem().is(Items.IRON_INGOT)) continue;
            if (ItemScale.of(e.getItem()) == -1) half += e.getItem().getCount();
            else if (ItemScale.of(e.getItem()) == 0) normal += e.getItem().getCount();
        }
        check(half == 16 && normal == 0, "the powered Press pressed 2 iron ingots into 16 half ingots, one per second (" + half + " half, " + normal + " normal)");
        for (ItemEntity e : world.getEntitiesOfClass(ItemEntity.class, new net.minecraft.world.phys.AABB(press).inflate(4))) e.discard();
    }

    /** A real chest menu on the 1/8 chest: stamped out, stripped in, only 1/8 items accepted (D55). */
    private void menu(Container c) {
        ServerPlayer p = player;
        p.getInventory().clearContent();
        ChestMenu menu = ChestMenu.threeRows(7, p.getInventory(), c);
        int i = slotOf(c, Items.IRON_INGOT);
        if (i < 0) {
            check(false, "the 1/8 chest has its ingot for the menu test");
            return;
        }
        check(ItemScale.of(menu.getSlot(i).getItem()) == K, "the 1/8 chest's menu shows its ingot as a 1/8 ingot (" + menu.getSlot(i).getItem() + ")");
        menu.clicked(i, 0, ContainerInput.PICKUP, p);
        check(menu.getCarried().is(Items.IRON_INGOT) && ItemScale.of(menu.getCarried()) == K && c.getItem(i).isEmpty(),
                "taking it out of the menu gives a stamped 1/8 ingot (" + menu.getCarried() + ")");
        menu.clicked(i, 0, ContainerInput.PICKUP, p);
        check(menu.getCarried().isEmpty() && c.getItem(i).is(Items.IRON_INGOT) && ItemScale.of(c.getItem(i)) == 0,
                "putting it back stores it unstamped (" + c.getItem(i) + ")");
        menu.quickMoveStack(p, i);
        ItemStack moved = ItemStack.EMPTY;
        for (int s = 0; s < p.getInventory().getContainerSize(); s++) if (p.getInventory().getItem(s).is(Items.IRON_INGOT)) moved = p.getInventory().getItem(s);
        check(ItemScale.of(moved) == K && first(c, Items.IRON_INGOT).isEmpty(), "shift-clicking it into the inventory stamps it (" + moved + ")");
        int empty = slotOf(c, Items.AIR);
        menu.setCarried(new ItemStack(Items.GOLD_INGOT));
        menu.clicked(empty, 0, ContainerInput.PICKUP, p);
        check(menu.getCarried().is(Items.GOLD_INGOT) && c.getItem(empty).isEmpty(), "the 1/8 chest's menu refuses a normal gold ingot");
        menu.setCarried(at(new ItemStack(Items.GOLD_INGOT, 2), K));
        menu.clicked(empty, 0, ContainerInput.PICKUP, p);
        check(menu.getCarried().isEmpty() && c.getItem(empty).is(Items.GOLD_INGOT) && ItemScale.of(c.getItem(empty)) == 0 && c.getItem(empty).getCount() == 2,
                "... and takes 1/8 gold, stored unstamped");
        menu.setCarried(ItemStack.EMPTY);
        menu.removed(p);
        c.removeItemNoUpdate(empty);
        c.setItem(i, new ItemStack(Items.IRON_INGOT));
        p.getInventory().clearContent();
    }

    private static ItemStack first(Container c, net.minecraft.world.item.Item item) {
        int s = slotOf(c, item);
        return s < 0 ? ItemStack.EMPTY : c.getItem(s);
    }

    private static int slotOf(Container c, net.minecraft.world.item.Item item) {
        for (int i = 0; i < c.getContainerSize(); i++) if (c.getItem(i).is(item)) return i;
        return -1;
    }
}
