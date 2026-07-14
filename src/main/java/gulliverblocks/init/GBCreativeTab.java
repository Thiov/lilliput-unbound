package gulliverblocks.init;

import gulliverblocks.GulliverBlocks;
import gulliverblocks.common.ScaleMath;
import gulliverblocks.item.ScaledBlockItem;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;

/**
 * One tab with the wand plus EVERY registered block — vanilla and
 * modded alike — at all six scales, generated straight from the block
 * registry at display time so newly-installed mods appear automatically.
 */
public final class GBCreativeTab {
    private GBCreativeTab() {}

    public static final ResourceKey<CreativeModeTab> MAIN =
            ResourceKey.create(Registries.CREATIVE_MODE_TAB, GulliverBlocks.id("main"));

    public static void init() {
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, MAIN,
                FabricCreativeModeTab.builder()
                        .title(Component.translatable("itemGroup.gulliverblocks.main"))
                        .icon(() -> new ItemStack(GBItems.RESIZING_WAND))
                        .displayItems((params, output) -> {
                            output.accept(new ItemStack(GBItems.RESIZING_WAND));
                            // fluids first — they're the novelty
                            for (int step : ScaleMath.STEPS) {
                                output.accept(ScaledBlockItem.of(Blocks.WATER, step));
                            }
                            for (int step : ScaleMath.STEPS) {
                                output.accept(ScaledBlockItem.of(Blocks.LAVA, step));
                            }
                            for (Block block : BuiltInRegistries.BLOCK) {
                                if (!isScalable(block)) continue;
                                for (int step : ScaleMath.STEPS) {
                                    ItemStack stack = ScaledBlockItem.of(block, step);
                                    if (!stack.isEmpty()) output.accept(stack);
                                }
                            }
                        })
                        .build());
    }

    private static boolean isScalable(Block block) {
        if (block.defaultBlockState().isAir()) return false;
        if (block instanceof LiquidBlock) return false;              // water/lava added explicitly
        if (block == GBBlocks.MICRO_HOST || block == GBBlocks.BIG_BLOCK) return false;
        if (block.asItem() == Items.AIR) return false;               // technical blocks
        if (block.defaultDestroyTime() < 0) return false;            // bedrock-like
        return true;
    }
}
