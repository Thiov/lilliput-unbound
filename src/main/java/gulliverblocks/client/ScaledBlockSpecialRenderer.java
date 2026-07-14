package gulliverblocks.client;

import com.mojang.blaze3d.vertex.PoseStack;
import gulliverblocks.common.ScaleMath;
import gulliverblocks.item.ScaledBlockData;
import gulliverblocks.item.ScaledBlockItem;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.tags.FluidTags;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * Draws a scaled block ITEM as the real block's model at a readable
 * size — a ¼x cobblestone item is a small cobblestone cube, an 8x one
 * fills the slot. Fluids render as a tinted sprite cube.
 */
public class ScaledBlockSpecialRenderer implements SpecialModelRenderer<ScaledBlockData> {

    private static final Identifier WATER_STILL = Identifier.withDefaultNamespace("block/water_still");
    private static final Identifier LAVA_STILL = Identifier.withDefaultNamespace("block/lava_still");

    @Override
    public ScaledBlockData extractArgument(ItemStack stack) {
        return ScaledBlockItem.data(stack);
    }

    @Override
    public void submit(ScaledBlockData data, PoseStack poseStack, SubmitNodeCollector collector,
                       int light, int overlay, boolean hasFoil, int outlineColor) {
        if (data == null) return;
        BlockState state = data.block().defaultBlockState();
        float real = ScaleMath.scaleOf(data.step());
        // keep every size readable in a 1x1 slot but preserve the size ordering
        float display = real < 1.0F ? Math.max(0.3F, real * 1.3F) : Math.min(1.0F, 0.55F + 0.06F * real);

        poseStack.pushPose();
        float off = (1.0F - display) / 2.0F;
        poseStack.translate(off, off, off);
        poseStack.scale(display, display, display);

        try {
            if (state.getBlock() instanceof LiquidBlock) {
                FluidState fluid = state.getFluidState();
                boolean lava = fluid.is(FluidTags.LAVA);
                TextureAtlasSprite sprite = RenderUtil.blockSprite(lava ? LAVA_STILL : WATER_STILL);
                int color = lava ? 0xFFFFFFFF : 0xFF3F76E4;
                collector.submitCustomGeometry(poseStack, Sheets.translucentBlockSheet(),
                        (pose, consumer) -> RenderUtil.box(pose, consumer,
                                new AABB(0, 0, 0, 1, 1, 1),
                                sprite.getU(0.0F), sprite.getV(0.0F), sprite.getU(1.0F), sprite.getV(1.0F),
                                color, 0xF000F0));
            } else {
                BlockStateModel model = Minecraft.getInstance().getModelManager()
                        .getBlockStateModelSet().get(state);
                List<BlockStateModelPart> parts = new ArrayList<>();
                RandomSource random = RandomSource.create();
                random.setSeed(42L);
                model.collectParts(random, parts);
                collector.submitBlockModel(poseStack, pickRenderType(parts), parts,
                        tintsFor(state), light, overlay, outlineColor);
            }
        } catch (Exception ex) {
            // never let one odd block's model take the whole game down
            RenderUtil.logRenderProblem("scaled item " + data.blockId(), ex);
        } finally {
            poseStack.popPose();
        }
    }

    /**
     * Default (out-of-world) tint per index, so grass, leaves, ferns, vines,
     * lily pads etc. render green instead of white in the item form. 26.1
     * replaced BlockColors.getColor with a BlockTintSource per index whose
     * color(state) yields the default plains-style tint.
     */
    private static int[] tintsFor(BlockState state) {
        net.minecraft.client.color.block.BlockColors colors =
                Minecraft.getInstance().getBlockColors();
        int[] tints = new int[8];
        for (int i = 0; i < tints.length; i++) {
            int color = -1;
            try {
                net.minecraft.client.color.block.BlockTintSource src = colors.getTintSource(state, i);
                if (src != null) color = 0xFF000000 | src.color(state);
            } catch (Exception ignored) {
            }
            tints[i] = color;
        }
        return tints;
    }

    private static RenderType pickRenderType(List<BlockStateModelPart> parts) {
        for (BlockStateModelPart part : parts) {
            for (Direction dir : Direction.values()) {
                for (var quad : part.getQuads(dir)) {
                    if (quad.materialInfo().layer()
                            == net.minecraft.client.renderer.chunk.ChunkSectionLayer.TRANSLUCENT) {
                        return Sheets.translucentBlockSheet();
                    }
                }
            }
        }
        return Sheets.cutoutBlockSheet();
    }

    @Override
    public void getExtents(Consumer<Vector3fc> output) {
        for (int x = 0; x <= 1; x++)
            for (int y = 0; y <= 1; y++)
                for (int z = 0; z <= 1; z++)
                    output.accept(new Vector3f(x, y, z));
    }
}
