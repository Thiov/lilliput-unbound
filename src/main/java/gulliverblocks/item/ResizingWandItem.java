package gulliverblocks.item;

import gulliverblocks.block.BigBlock;
import gulliverblocks.block.BigBlockEntity;
import gulliverblocks.block.MicroHostBlock;
import gulliverblocks.block.MicroHostBlockEntity;
import gulliverblocks.common.MicroEntry;
import gulliverblocks.common.ScaleMath;
import gulliverblocks.init.GBBlocks;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.tags.FluidTags;

/**
 * The Resizing Wand: right-click any block to HALVE its size,
 * sneak-right-click to DOUBLE it. Works on any block from any mod —
 * including block entities (a chest shrinks with its contents) and
 * water/lava sources. Repeated use steps through 1/8 ... 8x; growing a
 * half-scale block back to full restores the real block.
 */
public class ResizingWandItem extends Item {

    public ResizingWandItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("item.gulliverblocks.resizing_wand.desc1")
                .withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable("item.gulliverblocks.resizing_wand.desc2")
                .withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, context, display, tooltip, flag);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        Player player = context.getPlayer();
        if (player == null) return InteractionResult.PASS;
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        boolean grow = player.isShiftKeyDown();
        return apply(level, context.getClickedPos(), player, grow, context.getClickLocation())
                ? InteractionResult.SUCCESS_SERVER : InteractionResult.FAIL;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        // right-click in air: reach for a fluid source
        BlockHitResult hit = getPlayerPOVHitResult(level, player, ClipContext.Fluid.SOURCE_ONLY);
        if (hit.getType() != HitResult.Type.BLOCK) return InteractionResult.PASS;
        BlockPos pos = hit.getBlockPos();
        if (level.getFluidState(pos).isEmpty()) return InteractionResult.PASS;
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        return apply(level, pos, player, player.isShiftKeyDown(), hit.getLocation())
                ? InteractionResult.SUCCESS_SERVER : InteractionResult.FAIL;
    }

    // ------------------------------------------------------------ dispatch

    private boolean apply(Level level, BlockPos pos, Player player, boolean grow, Vec3 hitLocation) {
        BlockState state = level.getBlockState(pos);

        if (state.is(GBBlocks.MICRO_HOST)) {
            MicroHostBlockEntity host = MicroHostBlock.host(level, pos);
            if (host == null) return false;
            MicroEntry e = MicroHostBlock.targetEntry(host, player);
            if (e == null) {
                return fail(player, "gulliverblocks.wand.no_target");
            }
            return grow ? growEntry(level, pos, host, e, player) : shrinkEntry(level, pos, host, e, player);
        }

        if (state.is(GBBlocks.BIG_BLOCK)) {
            BigBlockEntity cellBe = BigBlock.cell(level, pos);
            BigBlockEntity master = cellBe != null ? cellBe.master() : null;
            if (master == null) return false;
            return grow ? growBig(level, master, player) : shrinkBig(level, master, player);
        }

        FluidState fluid = state.getFluidState();
        if (!fluid.isEmpty() && fluid.isSource() && state.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock) {
            return grow ? growFluid(level, pos, state, player) : shrinkFluid(level, pos, fluid, player);
        }

        if (state.isAir() || state.getDestroySpeed(level, pos) < 0) {
            return fail(player, "gulliverblocks.wand.cannot"); // air / unbreakable (bedrock etc.)
        }

        return grow ? growVanilla(level, pos, state, player) : shrinkVanilla(level, pos, state, player);
    }

    // ------------------------------------------------------------ vanilla blocks (scale 1)

    private boolean shrinkVanilla(Level level, BlockPos pos, BlockState state, Player player) {
        CompoundTag guestNbt = captureBlockEntity(level, pos);
        // SKIP_BLOCK_ENTITY_SIDEEFFECTS: the old block entity's contents are
        // already captured into guestNbt; without this flag vanilla's
        // preRemoveSideEffects also SPILLS a container's items on the floor,
        // duplicating the whole inventory.
        level.setBlock(pos, GBBlocks.MICRO_HOST.defaultBlockState(),
                Block.UPDATE_ALL | Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS);
        MicroHostBlockEntity host = MicroHostBlock.host(level, pos);
        if (host == null) return false;
        host.addEntry(2, 0, 2, 4, state, guestNbt); // 1/2 scale, centered on the floor
        chime(level, pos, player, false);
        feedback(player, "gulliverblocks.wand.shrunk", state.getBlock().getName(), "½×");
        return true;
    }

    private boolean growVanilla(Level level, BlockPos pos, BlockState state, Player player) {
        CompoundTag guestNbt = captureBlockEntity(level, pos);
        BlockState captured = state;
        // clear via AIR with SKIP_BLOCK_ENTITY_SIDEEFFECTS so a captured
        // container doesn't spill its (already-snapshotted) contents.
        level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(),
                Block.UPDATE_ALL | Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS);
        if (!BigBlock.canPlaceStructure(level, pos, 1)) {
            level.setBlock(pos, captured, 3);
            restoreBlockEntity(level, pos, guestNbt);
            return fail(player, "gulliverblocks.wand.no_room");
        }
        BigBlock.placeStructure(level, pos, captured, 1, guestNbt);
        chime(level, pos, player, true);
        feedback(player, "gulliverblocks.wand.grown", captured.getBlock().getName(), "2×");
        return true;
    }

    // ------------------------------------------------------------ micro entries

    private boolean shrinkEntry(Level level, BlockPos pos, MicroHostBlockEntity host,
                                MicroEntry e, Player player) {
        if (e.size <= 1) {
            return fail(player, "gulliverblocks.wand.min_size");
        }
        int newSize = e.size / 2;
        int off = (e.size - newSize) / 2;
        e.x = (byte) clampOrigin(e.x + off, newSize);
        e.y = (byte) clampOrigin(e.y, newSize); // keep floor contact
        e.z = (byte) clampOrigin(e.z + off, newSize);
        e.size = (byte) newSize;
        host.markUpdated();
        chime(level, pos, player, false);
        feedback(player, "gulliverblocks.wand.shrunk", e.state.getBlock().getName(),
                ScaleMath.fractionName(e.step()));
        return true;
    }

    private boolean growEntry(Level level, BlockPos pos, MicroHostBlockEntity host,
                              MicroEntry e, Player player) {
        if (e.size >= 8) return false;
        if (e.size == 4) {
            // back to a real, full-size block
            if (host.entries.size() > 1 || host.hasFluid()) {
                return fail(player, "gulliverblocks.wand.no_room");
            }
            host.snapshotGuests();
            BlockState restored = e.state;
            CompoundTag guestNbt = e.guestNbt;
            if (e.guest != null) e.guest.setRemoved();
            host.entries.clear();
            level.setBlock(pos, restored, 3);
            restoreBlockEntity(level, pos, guestNbt);
            chime(level, pos, player, true);
            feedback(player, "gulliverblocks.wand.grown", restored.getBlock().getName(), "1×");
            return true;
        }
        int newSize = e.size * 2;
        int nx = clampOrigin(e.x - e.size / 2, newSize);
        int ny = clampOrigin(e.y, newSize);
        int nz = clampOrigin(e.z - e.size / 2, newSize);
        MicroEntry probe = e;
        for (MicroEntry other : host.entries) {
            if (other != probe && other.overlaps(nx, ny, nz, newSize)) {
                return fail(player, "gulliverblocks.wand.no_room");
            }
        }
        e.x = (byte) nx;
        e.y = (byte) ny;
        e.z = (byte) nz;
        e.size = (byte) newSize;
        // displace any fluid voxels the enlarged block now occupies, exactly
        // like addEntry does — otherwise fluid is trapped inside the solid.
        for (int dy = 0; dy < newSize; dy++)
            for (int dz = 0; dz < newSize; dz++)
                for (int dx = 0; dx < newSize; dx++) {
                    int i = MicroHostBlockEntity.idx(nx + dx, ny + dy, nz + dz);
                    MicroHostBlockEntity.setBit(host.water, i, false);
                    MicroHostBlockEntity.setBit(host.lava, i, false);
                }
        host.markUpdated();
        chime(level, pos, player, true);
        feedback(player, "gulliverblocks.wand.grown", e.state.getBlock().getName(),
                ScaleMath.fractionName(e.step()));
        return true;
    }

    private static int clampOrigin(int v, int size) {
        return Math.max(0, Math.min(v, 8 - size));
    }

    // ------------------------------------------------------------ big blocks

    private boolean shrinkBig(Level level, BigBlockEntity master, Player player) {
        BlockPos minPos = master.getBlockPos();
        BlockState contained = master.contained;
        master.snapshotGuest();
        CompoundTag guestNbt = master.guestNbt;
        int step = master.step;
        BigBlock.teardown(level, master);
        if (step <= 1) {
            level.setBlock(minPos, contained, 3);
            restoreBlockEntity(level, minPos, guestNbt);
            feedback(player, "gulliverblocks.wand.shrunk", contained.getBlock().getName(), "1×");
        } else {
            BigBlock.placeStructure(level, minPos, contained, step - 1, guestNbt);
            feedback(player, "gulliverblocks.wand.shrunk", contained.getBlock().getName(),
                    ScaleMath.fractionName(step - 1));
        }
        chime(level, minPos, player, false);
        return true;
    }

    private boolean growBig(Level level, BigBlockEntity master, Player player) {
        if (master.step >= ScaleMath.MAX_STEP) {
            return fail(player, "gulliverblocks.wand.max_size");
        }
        BlockPos minPos = master.getBlockPos();
        BlockState contained = master.contained;
        master.snapshotGuest();
        CompoundTag guestNbt = master.guestNbt;
        int step = master.step;
        BigBlock.teardown(level, master);
        if (!BigBlock.canPlaceStructure(level, minPos, step + 1)) {
            BigBlock.placeStructure(level, minPos, contained, step, guestNbt);
            return fail(player, "gulliverblocks.wand.no_room");
        }
        BigBlock.placeStructure(level, minPos, contained, step + 1, guestNbt);
        chime(level, minPos, player, true);
        feedback(player, "gulliverblocks.wand.grown", contained.getBlock().getName(),
                ScaleMath.fractionName(step + 1));
        return true;
    }

    // ------------------------------------------------------------ fluids

    private boolean shrinkFluid(Level level, BlockPos pos, FluidState fluid, Player player) {
        boolean lava = fluid.is(FluidTags.LAVA);
        if (!lava && !fluid.is(FluidTags.WATER)) {
            return fail(player, "gulliverblocks.wand.cannot");
        }
        level.setBlock(pos, GBBlocks.MICRO_HOST.defaultBlockState(), 3);
        MicroHostBlockEntity host = MicroHostBlock.host(level, pos);
        if (host == null) return false;
        long[] target = lava ? host.lava : host.water;
        for (int y = 0; y < 4; y++)
            for (int z = 2; z < 6; z++)
                for (int x = 2; x < 6; x++)
                    MicroHostBlockEntity.setBit(target, MicroHostBlockEntity.idx(x, y, z), true);
        host.markUpdated();
        chime(level, pos, player, false);
        feedback(player, "gulliverblocks.wand.shrunk",
                (lava ? Blocks.LAVA : Blocks.WATER).getName(), "½×");
        return true;
    }

    private boolean growFluid(Level level, BlockPos pos, BlockState state, Player player) {
        // a bigger fluid block is simply more fluid: fill a 2^3 region with sources
        if (!BigBlock.canPlaceStructure(level, pos, 1)) {
            return fail(player, "gulliverblocks.wand.no_room");
        }
        for (int x = 0; x < 2; x++)
            for (int y = 0; y < 2; y++)
                for (int z = 0; z < 2; z++)
                    level.setBlock(pos.offset(x, y, z), state, 3);
        chime(level, pos, player, true);
        feedback(player, "gulliverblocks.wand.grown", state.getBlock().getName(), "2×");
        return true;
    }

    // ------------------------------------------------------------ helpers

    private static CompoundTag captureBlockEntity(Level level, BlockPos pos) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be == null) return null;
        try {
            TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING,
                    level.registryAccess());
            be.saveCustomOnly(out);
            return out.buildResult();
        } catch (Exception ex) {
            return null;
        }
    }

    private static void restoreBlockEntity(Level level, BlockPos pos, CompoundTag nbt) {
        if (nbt == null) return;
        BlockEntity be = level.getBlockEntity(pos);
        if (be == null) return;
        try {
            be.loadCustomOnly(TagValueInput.create(ProblemReporter.DISCARDING,
                    level.registryAccess(), nbt));
            be.setChanged();
        } catch (Exception ignored) {
        }
    }

    private static void chime(Level level, BlockPos pos, Player player, boolean grow) {
        level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS,
                1.0F, grow ? 0.6F : 1.7F);
    }

    private static void feedback(Player player, String key, Object... args) {
        player.sendOverlayMessage(Component.translatable(key, args));
    }

    private static boolean fail(Player player, String key) {
        player.sendOverlayMessage(Component.translatable(key).withStyle(ChatFormatting.RED));
        return false;
    }
}
