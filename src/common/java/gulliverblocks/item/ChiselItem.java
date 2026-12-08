package gulliverblocks.item;

import gulliverblocks.GBConfig;
import gulliverblocks.hands.Aim;
import gulliverblocks.lattice.octree.LatticeOctree;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

import java.util.List;
import java.util.function.Consumer;

/**
 * The Chisel (DESIGN.md 9.4): the tool for tiny building. Mining with it
 * (left click) knocks one piece of its cut size out of a divisible block,
 * whatever the body's size; the piece drops at its scale through vanilla's
 * loot (Silk Touch respected). Using it (right click) changes the cut size:
 * one step finer, with sneak one step coarser. Each tier has a finest cut:
 * flint 1/2, iron 1/4, diamond 1/8, netherite 1/32.
 *
 * The cut size is kept on the stack (custom data); a block is never left
 * "split but whole", because a split whose eight pieces are equal is the
 * block itself and joins again (D125).
 */
public final class ChiselItem extends Item {
    /** Custom-data key of a chisel stack's cut lattice. */
    public static final String CUT = "gulliver_blocks_cut";

    private final int finest;

    public ChiselItem(Properties properties, int finest) {
        super(properties);
        this.finest = finest;
    }

    /** The finest lattice this tier cuts (-1 = 1/2 ... -5 = 1/32). */
    public int finest() {
        return finest;
    }

    /** The tier's properties: a tool for every mineable block at the material's speed and harvest level. */
    public static Properties properties(Properties p, ToolMaterial m) {
        HolderGetter<Block> blocks = BuiltInRegistries.acquireBootstrapRegistrationLookup(BuiltInRegistries.BLOCK);
        Tool tool = new Tool(List.of(
                Tool.Rule.deniesDrops(blocks.getOrThrow(m.incorrectBlocksForDrops())),
                Tool.Rule.minesAndDrops(blocks.getOrThrow(BlockTags.MINEABLE_WITH_PICKAXE), m.speed()),
                Tool.Rule.minesAndDrops(blocks.getOrThrow(BlockTags.MINEABLE_WITH_AXE), m.speed()),
                Tool.Rule.minesAndDrops(blocks.getOrThrow(BlockTags.MINEABLE_WITH_SHOVEL), m.speed()),
                Tool.Rule.minesAndDrops(blocks.getOrThrow(BlockTags.MINEABLE_WITH_HOE), m.speed())),
                1.0F, 1, true);
        return p.durability(m.durability()).repairable(m.repairItems()).enchantable(m.enchantmentValue()).component(DataComponents.TOOL, tool);
    }

    /**
     * The lattice a chisel stack cuts at, within its tier and the enabled
     * lattices; {@link Aim#NO_CUT} for anything that isn't a chisel (or when
     * no fine lattice is enabled).
     */
    public static int cut(ItemStack stack, int minLattice) {
        if (!(stack.getItem() instanceof ChiselItem c)) return Aim.NO_CUT;
        int finest = Math.max(c.finest, minLattice);
        if (finest > -1) return Aim.NO_CUT;
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        int cut = data == null ? finest : data.copyTag().getIntOr(CUT, finest);
        return Math.max(finest, Math.min(-1, cut));
    }

    public static void setCut(ItemStack stack, int cut) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putInt(CUT, cut));
    }

    /** Right click: the next cut size (finer; with sneak coarser). */
    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        int min = GBConfig.INSTANCE.minLattice;
        int now = cut(stack, min);
        if (now == Aim.NO_CUT) return InteractionResult.PASS;
        if (!level.isClientSide()) {
            int next = Aim.nextCut(now, Math.max(finest, min), player.isSecondaryUseActive());
            setCut(stack, next);
            player.sendOverlayMessage(Component.translatable("item.gulliver_blocks.chisel.cut", LatticeOctree.scaleName(next)));
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
        int cut = cut(stack, GBConfig.INSTANCE.minLattice);
        if (cut == Aim.NO_CUT) return;
        builder.accept(Component.translatable("item.gulliver_blocks.chisel.cut", LatticeOctree.scaleName(cut)).withStyle(ChatFormatting.GRAY));
        builder.accept(Component.translatable("item.gulliver_blocks.chisel.finest", LatticeOctree.scaleName(Math.max(finest, GBConfig.INSTANCE.minLattice)))
                .withStyle(ChatFormatting.DARK_GRAY));
    }
}
