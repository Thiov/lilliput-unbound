package gulliverblocks.item;

import gulliverblocks.api.Bodies;
import gulliverblocks.api.ItemScale;
import gulliverblocks.hands.LatticeBlockHitResult;
import gulliverblocks.hands.Wand;
import gulliverblocks.init.GBComponents;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.LatticeOctree;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
//#if MC >= 1.21.2
import net.minecraft.world.item.component.TooltipDisplay;
//#else
//$$
//#endif
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * The Lattice Wand (DESIGN.md 25.1, D303): a builder's wand. In the inventory a stack of simple blocks
 * clicked onto it goes in as volume (one block type at a time); right-clicking it with an empty cursor
 * takes the volume out as items at the size dial's size (D400; at most what the holder can carry). Use on a block places one block of the loaded
 * type at the size dial's size (sneak + scroll turns the dial; unset, it is the holder's own size).
 * Sneak + use in the air moves the holder one Gulliver step toward the dial, use on a mob the mob,
 * for charges. The wand bonds to its first holder and grows with the time carried. Always the
 * holder's size (D284).
 */
public final class WandItem extends Item {
    /** Client hook kept for the targeting's init (the old grid overlay switch, no longer used). */
    public static Runnable gridSwitch = () -> {};

    public WandItem(Properties properties) {
        super(properties);
    }

    public static WandState state(ItemStack stack) {
        WandState s = stack.get(GBComponents.WAND);
        return s == null ? WandState.EMPTY : s;
    }

    /** A block the wand carries: a simple one-cell block of a block item, without a block entity. */
    public static boolean loadable(ItemStack stack) {
        if (!(stack.getItem() instanceof BlockItem item)) return false;
        Block block = item.getBlock();
        BlockState state = block.defaultBlockState();
        return !state.isAir() && !(block instanceof EntityBlock) && !state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                && !state.hasProperty(BlockStateProperties.BED_PART) && !(item instanceof net.minecraft.world.item.PlaceOnWaterBlockItem);
    }

    private static int holderLattice(Player p) {
        return Math.max(gulliverblocks.GBConfig.INSTANCE.minLattice, Math.min(gulliverblocks.GBConfig.INSTANCE.maxLattice,
                Bodies.latticeFor(Bodies.size(p))));
    }

    /**
     * The lattice unloaded items come out at (D400): the size dial's (the holder's own size when unset), as placing
     * uses it; never bigger than the holder can carry (D310, D318), except in creative (D317).
     */
    public static int unloadLattice(Player p, WandState s) {
        int dial = s.dialSet() ? Math.max(gulliverblocks.GBConfig.INSTANCE.minLattice, Math.min(gulliverblocks.GBConfig.INSTANCE.maxLattice, s.dial()))
                : holderLattice(p);
        return p.isCreative() || p.isSpectator() ? dial : gulliverblocks.matter.Carry.carriedLattice(dial, Bodies.size(p));
    }

    @Override
    public boolean overrideOtherStackedOnMe(ItemStack self, ItemStack other, Slot slot, ClickAction action, Player player, SlotAccess carried) {
        if (!slot.allowModification(player)) return false;
        WandState s = state(self);
        if (other.isEmpty()) {
            // right-click with an empty cursor: the volume comes out as items at the size dial's size (owner, D400),
            // at most the biggest size the holder can carry (8x its size, D310/D318; creative is exempt, D317)
            if (action != ClickAction.SECONDARY || s.block().isEmpty()) return false;
            int k = unloadLattice(player, s);
            long units = WandState.units(k);
            Block block = BuiltInRegistries.BLOCK.getValue(net.minecraft.resources.Identifier.parse(s.block()));
            ItemStack out = new ItemStack(block.asItem());
            int n = (int) Math.min(out.getMaxStackSize(), s.volume() / units);
            if (n <= 0 || out.isEmpty()) return false;
            out.setCount(n);
            carried.set(ItemScale.with(out, k));
            self.set(GBComponents.WAND, s.withVolume(s.block(), s.volume() - n * units));
            return true;
        }
        if (!loadable(other)) return false;
        String id = BuiltInRegistries.BLOCK.getKey(((BlockItem) other.getItem()).getBlock()).toString();
        if (!s.block().isEmpty() && !s.block().equals(id)) return false;
        long add = other.getCount() * WandState.units(ItemScale.of(other));
        self.set(GBComponents.WAND, s.withVolume(id, s.volume() + add));
        other.setCount(0);
        return true;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        if (!(level instanceof ServerLevel world) || world instanceof LatticeLevel || !(context.getPlayer() instanceof ServerPlayer p))
            return InteractionResult.PASS;
        // sneak + use resizes the holder wherever it looks, a block in view or not (owner, play-test 5)
        if (p.isSecondaryUseActive()) return Wand.resizeSelf(p, LatticeWorld.of(world), context.getItemInHand());
        BlockPos pos = context.getClickedPos();
        LatticeBlockHitResult hit = new LatticeBlockHitResult(context.getClickLocation(), context.getClickedFace(),
                new Cell(0, pos.getX(), pos.getY(), pos.getZ()), context.isInside());
        return Wand.place(p, LatticeWorld.of(world), context.getItemInHand(), hit);
    }

    //#if MC >= 1.21.2
    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (!player.isSecondaryUseActive()) return InteractionResult.PASS;
        if (!(player instanceof ServerPlayer p) || !(level instanceof ServerLevel world)) return InteractionResult.SUCCESS;
        return Wand.resizeSelf(p, LatticeWorld.of(world), player.getItemInHand(hand));
    }
    //#else
    //$$ @Override
    //$$ public net.minecraft.world.InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
    //$$     ItemStack stack = player.getItemInHand(hand);
    //$$     if (!player.isSecondaryUseActive()) return net.minecraft.world.InteractionResultHolder.pass(stack);
    //$$     if (!(player instanceof ServerPlayer p) || !(level instanceof ServerLevel world)) return net.minecraft.world.InteractionResultHolder.success(stack);
    //$$     return new net.minecraft.world.InteractionResultHolder<>(Wand.resizeSelf(p, LatticeWorld.of(world), stack), stack);
    //$$ }
    //#endif

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        if (!(player instanceof ServerPlayer p) || !(player.level() instanceof ServerLevel world)) return InteractionResult.SUCCESS;
        return Wand.resizeMob(p, LatticeWorld.of(world), player.getItemInHand(hand), target);
    }

    //#if MC >= 1.21.2
    @Override
    public void inventoryTick(ItemStack stack, ServerLevel level, Entity owner, @Nullable EquipmentSlot slot) {
        if (!(owner instanceof Player p) || level.getGameTime() % 20L != 0L) return;
    //#else
    //$$ @Override
    //$$ public void inventoryTick(ItemStack stack, Level level, Entity owner, int slot, boolean selected) {
    //$$     if (level.isClientSide() || !(owner instanceof Player p) || level.getGameTime() % 20L != 0L) return;
    //#endif
        WandState s = state(stack), t = s.carried(p.getUUID(), 20L);
        if (!t.equals(s)) stack.set(GBComponents.WAND, t);
    }

    // The wand's look (R6 wand, D360-D364) is drawn on the client from this state alone (client/WandItemModel):
    // the loaded block floating above the tip at the dial's size, the tip white while charged, grey while recharging.

    // The bond and charges change the stack every second (inventoryTick). That is the same wand: no re-equip
    // bob in the hand and no restart of a block being broken with it (owner, play-test 5). These override the
    // loaders' own item hooks where they exist (FabricItem on Fabric, IItemExtension on NeoForge).

    /** Fabric: no re-equip animation when only the wand's components changed. */
    public boolean allowComponentsUpdateAnimation(Player player, InteractionHand hand, ItemStack oldStack, ItemStack newStack) {
        return false;
    }

    /** Fabric: keep breaking a block when only the wand's components changed. */
    public boolean allowContinuingBlockBreaking(Player player, ItemStack oldStack, ItemStack newStack) {
        return true;
    }

    /** NeoForge: re-equip only for another item or slot. */
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || !newStack.is(this);
    }

    /** NeoForge: a block being broken is reset only by another item. */
    public boolean shouldCauseBlockBreakReset(ItemStack oldStack, ItemStack newStack) {
        return !newStack.is(this);
    }

    /** The charge bar shows while the wand recharges and goes away when it is full, like a mended tool. */
    @Override
    public boolean isBarVisible(ItemStack stack) {
        return state(stack).recharging();
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        WandState s = state(stack);
        return Math.round(13.0F * s.charges() / WandState.capacity(s.bond()));
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return 0x5FD9E8;
    }

    @Override
    //#if MC >= 1.21.2
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
    //#elif MC < 1.20.5
    //$$ public void appendHoverText(ItemStack stack, net.minecraft.world.level.@org.jspecify.annotations.Nullable Level level, java.util.List<Component> lines, TooltipFlag flag) {
    //$$     Consumer<Component> builder = lines::add;
    //#else
    //$$ public void appendHoverText(ItemStack stack, TooltipContext context, java.util.List<Component> lines, TooltipFlag flag) {
    //$$     Consumer<Component> builder = lines::add;
    //#endif
        WandState s = state(stack);
        if (s.block().isEmpty()) {
            builder.accept(Component.translatable("item.lilliput_unbound.lattice_wand.empty_hint").withStyle(ChatFormatting.GRAY));
        } else {
            Block block = BuiltInRegistries.BLOCK.getValue(net.minecraft.resources.Identifier.parse(s.block()));
            builder.accept(Component.translatable("item.lilliput_unbound.lattice_wand.holds", block.getName(),
                    s.volume() / WandState.units(0), s.volume() / WandState.units(-3)).withStyle(ChatFormatting.GRAY));
        }
        builder.accept(Component.translatable("item.lilliput_unbound.lattice_wand.dial_hint",
                s.dialSet() ? LatticeOctree.scaleName(s.dial()) : Component.translatable("item.lilliput_unbound.lattice_wand.your_size").getString())
                .withStyle(ChatFormatting.GRAY));
        builder.accept(Component.translatable("item.lilliput_unbound.lattice_wand.charges", (int) s.charges(), (int) WandState.capacity(s.bond()))
                .withStyle(ChatFormatting.DARK_AQUA));
        builder.accept(Component.translatable("item.lilliput_unbound.lattice_wand.use_hint").withStyle(ChatFormatting.DARK_GRAY));
    }
}
