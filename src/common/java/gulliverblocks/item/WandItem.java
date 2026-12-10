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
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomModelData;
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
import net.minecraft.world.item.component.TooltipDisplay;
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
 * takes the volume out as items at the holder's size. Use on a block places one block of the loaded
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

    @Override
    public boolean overrideOtherStackedOnMe(ItemStack self, ItemStack other, Slot slot, ClickAction action, Player player, SlotAccess carried) {
        if (!slot.allowModification(player)) return false;
        WandState s = state(self);
        if (other.isEmpty()) {
            // right-click with an empty cursor: the volume comes out as items at the holder's size
            if (action != ClickAction.SECONDARY || s.block().isEmpty()) return false;
            int k = holderLattice(player);
            long units = WandState.units(k);
            Block block = BuiltInRegistries.BLOCK.getValue(net.minecraft.resources.Identifier.parse(s.block()));
            ItemStack out = new ItemStack(block.asItem());
            int n = (int) Math.min(out.getMaxStackSize(), s.volume() / units);
            if (n <= 0 || out.isEmpty()) return false;
            out.setCount(n);
            carried.set(ItemScale.with(out, k));
            self.set(GBComponents.WAND, s.withVolume(s.block(), s.volume() - n * units));
            look(self);
            return true;
        }
        if (!loadable(other)) return false;
        String id = BuiltInRegistries.BLOCK.getKey(((BlockItem) other.getItem()).getBlock()).toString();
        if (!s.block().isEmpty() && !s.block().equals(id)) return false;
        long add = other.getCount() * WandState.units(ItemScale.of(other));
        self.set(GBComponents.WAND, s.withVolume(id, s.volume() + add));
        other.setCount(0);
        look(self);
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

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (!player.isSecondaryUseActive()) return InteractionResult.PASS;
        if (!(player instanceof ServerPlayer p) || !(level instanceof ServerLevel world)) return InteractionResult.SUCCESS;
        return Wand.resizeSelf(p, LatticeWorld.of(world), player.getItemInHand(hand));
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        if (!(player instanceof ServerPlayer p) || !(player.level() instanceof ServerLevel world)) return InteractionResult.SUCCESS;
        return Wand.resizeMob(p, LatticeWorld.of(world), player.getItemInHand(hand), target);
    }

    @Override
    public void inventoryTick(ItemStack stack, ServerLevel level, Entity owner, @Nullable EquipmentSlot slot) {
        if (!(owner instanceof Player p) || level.getGameTime() % 20L != 0L) return;
        WandState s = state(stack), t = s.carried(p.getUUID(), 20L);
        if (!t.equals(s)) stack.set(GBComponents.WAND, t);
        look(stack);
    }

    /** The crystal's colour when the wand is empty. */
    public static final int CRYSTAL = 0xCFF6FF;

    /**
     * What the 3D model shows (D304, items/lattice_wand.json): flag 0, full (the lattice, bond band and core
     * glow), colour 0, the core: the loaded block's own colour, a clear crystal when empty.
     */
    public static void look(ItemStack stack) {
        WandState s = state(stack);
        boolean full = s.charges() >= WandState.capacity(s.bond()) - 1e-4F;
        int color = CRYSTAL;
        if (!s.block().isEmpty()) {
            Block block = BuiltInRegistries.BLOCK.getValue(net.minecraft.resources.Identifier.parse(s.block()));
            int c = block.defaultMapColor().col;
            if (c != 0) color = c;
        }
        CustomModelData want = new CustomModelData(java.util.List.of(), java.util.List.of(full), java.util.List.of(), java.util.List.of(color));
        if (!want.equals(stack.get(DataComponents.CUSTOM_MODEL_DATA))) stack.set(DataComponents.CUSTOM_MODEL_DATA, want);
    }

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
        WandState s = state(stack);
        return s.owner().isPresent() && s.charges() < WandState.capacity(s.bond());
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
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
        WandState s = state(stack);
        if (s.block().isEmpty()) {
            builder.accept(Component.translatable("item.gulliver_blocks.lattice_wand.empty_hint").withStyle(ChatFormatting.GRAY));
        } else {
            Block block = BuiltInRegistries.BLOCK.getValue(net.minecraft.resources.Identifier.parse(s.block()));
            builder.accept(Component.translatable("item.gulliver_blocks.lattice_wand.holds", block.getName(),
                    s.volume() / WandState.units(0), s.volume() / WandState.units(-3)).withStyle(ChatFormatting.GRAY));
        }
        builder.accept(Component.translatable("item.gulliver_blocks.lattice_wand.dial_hint",
                s.dialSet() ? LatticeOctree.scaleName(s.dial()) : Component.translatable("item.gulliver_blocks.lattice_wand.your_size").getString())
                .withStyle(ChatFormatting.GRAY));
        builder.accept(Component.translatable("item.gulliver_blocks.lattice_wand.charges", (int) s.charges(), (int) WandState.capacity(s.bond()))
                .withStyle(ChatFormatting.DARK_AQUA));
        builder.accept(Component.translatable("item.gulliver_blocks.lattice_wand.use_hint").withStyle(ChatFormatting.DARK_GRAY));
    }
}
