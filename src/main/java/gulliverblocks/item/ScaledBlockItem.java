package gulliverblocks.item;

import gulliverblocks.block.MicroHostBlock;
import gulliverblocks.block.MicroHostBlockEntity;
import gulliverblocks.block.BigBlock;
import gulliverblocks.common.ScaleMath;
import gulliverblocks.init.GBBlocks;
import gulliverblocks.init.GBDataComponents;
import gulliverblocks.init.GBItems;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;

/**
 * THE scaled block item: one item id, its component says which block
 * (from any mod) at which scale. Placing a sub-1 item drops it onto
 * the 1/8 micro grid inside the targeted cell; placing a super-1 item
 * builds the multi-cell structure.
 */
public class ScaledBlockItem extends Item {

    public ScaledBlockItem(Properties properties) {
        super(properties);
    }

    public static ItemStack of(Block block, int step) {
        ItemStack stack = new ItemStack(GBItems.SCALED_BLOCK);
        stack.set(GBDataComponents.SCALED_BLOCK,
                new ScaledBlockData(BuiltInRegistries.BLOCK.getKey(block), step));
        return stack;
    }

    public static ScaledBlockData data(ItemStack stack) {
        return stack.get(GBDataComponents.SCALED_BLOCK);
    }

    @Override
    public Component getName(ItemStack stack) {
        ScaledBlockData data = data(stack);
        if (data == null) return super.getName(stack);
        return Component.translatable("item.gulliverblocks.scaled_block.named",
                ScaleMath.fractionName(data.step()), data.block().getName());
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        ScaledBlockData data = data(stack);
        if (data != null) {
            float scale = ScaleMath.scaleOf(data.step());
            tooltip.accept(Component.translatable("item.gulliverblocks.scaled_block.scale",
                    scale < 1.0F ? ScaleMath.fractionName(data.step()) : (int) scale + "×")
                    .withStyle(ChatFormatting.GRAY));
        }
        super.appendHoverText(stack, context, display, tooltip, flag);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        ItemStack stack = context.getItemInHand();
        ScaledBlockData data = data(stack);
        if (data == null) return InteractionResult.FAIL;
        Level level = context.getLevel();
        Block block = data.block();

        boolean placed = data.step() > 0
                ? placeBig(context, block, data.step())
                : placeMicro(context, block, data.step());
        if (!placed) return InteractionResult.FAIL;

        Player player = context.getPlayer();
        if (player == null || !player.getAbilities().instabuild) {
            stack.shrink(1);
        }
        return level.isClientSide() ? InteractionResult.SUCCESS : InteractionResult.SUCCESS_SERVER;
    }

    // ------------------------------------------------------------ micro

    private boolean placeMicro(UseOnContext context, Block block, int step) {
        Level level = context.getLevel();
        int size = ScaleMath.microSize(step);
        Direction face = context.getClickedFace();
        Vec3 normal = Vec3.atLowerCornerOf(face.getUnitVec3i());
        // sample the center of where the new entry should sit: half an edge
        // outward from the clicked point
        Vec3 sample = context.getClickLocation().add(normal.scale(size / 16.0));
        BlockPos cell = BlockPos.containing(sample.x, sample.y, sample.z);
        int mx = Mth.clamp((int) Math.round((sample.x - cell.getX()) * 8 - size / 2.0), 0, 8 - size);
        int my = Mth.clamp((int) Math.round((sample.y - cell.getY()) * 8 - size / 2.0), 0, 8 - size);
        int mz = Mth.clamp((int) Math.round((sample.z - cell.getZ()) * 8 - size / 2.0), 0, 8 - size);

        BlockState cellState = level.getBlockState(cell);
        MicroHostBlockEntity host = MicroHostBlock.host(level, cell);
        if (host == null) {
            if (!cellState.isAir() && !cellState.canBeReplaced()) return false;
            if (level.isClientSide()) return true;
            level.setBlock(cell, GBBlocks.MICRO_HOST.defaultBlockState(), 3);
            host = MicroHostBlock.host(level, cell);
            if (host == null) return false;
        } else if (level.isClientSide()) {
            return host.canPlace(mx, my, mz, size) || fluidFits(host, block, mx, my, mz, size);
        }
        if (!host.canPlace(mx, my, mz, size)) return false;

        if (block instanceof LiquidBlock) {
            FluidState fluid = block.defaultBlockState().getFluidState();
            byte[] target = fluid.is(FluidTags.LAVA) ? host.lava
                    : fluid.is(FluidTags.WATER) ? host.water : null;
            if (target == null) {
                // sub-block micro fluid can only model water/lava (Minecraft reads
                // fluid from a real per-block FluidState, which a sub-cell can't be).
                // Any other fluid — including modded — works at 1x and larger, where
                // it is placed as real source blocks with full native behaviour.
                Player p = context.getPlayer();
                if (p != null) {
                    p.sendOverlayMessage(Component.translatable("gulliverblocks.fluid.micro_only")
                            .withStyle(ChatFormatting.RED));
                }
                return false;
            }
            // every voxel must be free of BOTH fluids — a voxel holds at most
            // one fluid (it is 1/512 of a block of exactly one kind); allowing
            // water+lava in the same voxel breaks conservation and z-fights.
            for (int dy = 0; dy < size; dy++)
                for (int dz = 0; dz < size; dz++)
                    for (int dx = 0; dx < size; dx++) {
                        int i = MicroHostBlockEntity.idx(mx + dx, my + dy, mz + dz);
                        if (MicroHostBlockEntity.bit(host.water, i)
                                || MicroHostBlockEntity.bit(host.lava, i)) {
                            return false;
                        }
                    }
            for (int dy = 0; dy < size; dy++)
                for (int dz = 0; dz < size; dz++)
                    for (int dx = 0; dx < size; dx++)
                        MicroHostBlockEntity.setBit(target,
                                MicroHostBlockEntity.idx(mx + dx, my + dy, mz + dz), true);
            host.markUpdated();
        } else {
            BlockState placeState = stateForPlacement(context, block);
            // two-part blocks (doors/beds/tall plants): compute the other half and
            // pre-check its slot BEFORE placing, so we never leave a lone half or
            // consume the item when the second half doesn't fit.
            gulliverblocks.common.DoubleBlocks.Secondary sec =
                    gulliverblocks.common.DoubleBlocks.secondaryHalf(placeState);
            int sx = 0, sy = 0, sz = 0;
            if (sec != null) {
                Direction d = sec.dir();
                sx = cell.getX() * ScaleMath.GRID + mx + d.getStepX() * size;
                sy = cell.getY() * ScaleMath.GRID + my + d.getStepY() * size;
                sz = cell.getZ() * ScaleMath.GRID + mz + d.getStepZ() * size;
                if (!MicroHostBlockEntity.canPlaceMicroScaled(level, sx, sy, sz, size)) return false;
            }
            host.addEntry(mx, my, mz, size, placeState, null);
            playScaledSound(level, cell, placeState, size / 8.0F);
            if (sec != null && level instanceof net.minecraft.server.level.ServerLevel server) {
                MicroHostBlockEntity.placeMicroScaled(server, sx, sy, sz, size, sec.state());
            }
        }
        return true;
    }

    private static boolean fluidFits(MicroHostBlockEntity host, Block block, int x, int y, int z, int size) {
        return block instanceof LiquidBlock && host.canPlace(x, y, z, size);
    }

    // ------------------------------------------------------------ big

    private boolean placeBig(UseOnContext context, Block block, int step) {
        Level level = context.getLevel();
        BlockPos clicked = context.getClickedPos();
        Direction face = context.getClickedFace();
        BlockPos anchor = level.getBlockState(clicked).canBeReplaced()
                ? clicked : clicked.relative(face);
        int n = ScaleMath.cellSize(step);
        // grow away from the clicked face on negative axes
        BlockPos min = anchor.offset(
                face.getStepX() < 0 ? -(n - 1) : 0,
                face.getStepY() < 0 ? -(n - 1) : 0,
                face.getStepZ() < 0 ? -(n - 1) : 0);

        if (block instanceof LiquidBlock) {
            // a big fluid block IS that much fluid: fill the region with sources
            if (!BigBlock.canPlaceStructure(level, min, step)) return false;
            if (level.isClientSide()) return true;
            BlockState source = block.defaultBlockState();
            for (int x = 0; x < n; x++)
                for (int y = 0; y < n; y++)
                    for (int z = 0; z < n; z++)
                        level.setBlock(min.offset(x, y, z), source, 3);
            return true;
        }

        BlockState placeState = stateForPlacement(context, block);
        // two-part blocks (doors, beds, tall plants) place BOTH halves as their
        // own scaled structures so they don't come out "cut in half".
        gulliverblocks.common.DoubleBlocks.Secondary sec =
                gulliverblocks.common.DoubleBlocks.secondaryHalf(placeState);
        BlockPos secMin = sec != null ? min.relative(sec.dir(), n) : null;
        if (!BigBlock.canPlaceStructure(level, min, step)) return false;
        if (secMin != null && !BigBlock.canPlaceStructure(level, secMin, step)) return false;
        if (level.isClientSide()) return true;
        BigBlock.placeStructure(level, min, placeState, step, null);
        if (sec != null) BigBlock.placeStructure(level, secMin, sec.state(), step, null);
        playScaledSound(level, min, placeState, ScaleMath.scaleOf(step));
        return true;
    }

    // ------------------------------------------------------------ shared

    public static BlockState stateForPlacement(UseOnContext context, Block block) {
        try {
            BlockState state = block.getStateForPlacement(new BlockPlaceContext(context));
            if (state != null) return state;
        } catch (Exception ignored) {
        }
        return block.defaultBlockState();
    }

    public static void playScaledSound(Level level, BlockPos pos, BlockState state, float scale) {
        // Play the RAW place sound; MixinClientLevelSound scales it once by the
        // scaled block now present at pos (pre-scaling here would double it).
        SoundType sound = state.getSoundType();
        level.playSound(null, pos, sound.getPlaceSound(), SoundSource.BLOCKS,
                (sound.getVolume() + 1.0F) / 2.0F,
                sound.getPitch());
    }
}
