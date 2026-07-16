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
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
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
        if (hit.getType() == HitResult.Type.BLOCK) {
            BlockPos pos = hit.getBlockPos();
            if (!level.getFluidState(pos).isEmpty()) {
                if (level.isClientSide()) return InteractionResult.SUCCESS;
                return apply(level, pos, player, player.isShiftKeyDown(), hit.getLocation())
                        ? InteractionResult.SUCCESS_SERVER : InteractionResult.FAIL;
            }
        }
        // Micro fluid has no outline (it behaves like real water), so no normal
        // ray finds it — the wand needs its own fluid raycast to stay the way to
        // remove or restore a micro puddle.
        BlockPos micro = pickMicroFluid(level, player);
        if (micro != null) {
            if (level.isClientSide()) return InteractionResult.SUCCESS;
            return applyMicroFluid(level, micro, player, player.isShiftKeyDown())
                    ? InteractionResult.SUCCESS_SERVER : InteractionResult.FAIL;
        }
        return InteractionResult.PASS;
    }

    /** Nearest micro-fluid host the player is looking at. */
    private static BlockPos pickMicroFluid(Level level, Player player) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        double reach = player.blockInteractionRange();
        Vec3 end = eye.add(look.scale(reach));
        BlockPos last = null;
        for (double d = 0.0; d <= reach; d += 0.1) {
            BlockPos bp = BlockPos.containing(eye.add(look.scale(d)));
            if (bp.equals(last)) continue;
            last = bp;
            MicroHostBlockEntity h = MicroHostBlock.host(level, bp);
            if (h != null && h.hasFluid() && h.fluidShape().clip(eye, end, bp) != null) {
                return bp.immutable();
            }
        }
        return null;
    }

    /** Wand on micro fluid: shrink = remove it, grow = restore a full-size source. */
    private boolean applyMicroFluid(Level level, BlockPos pos, Player player, boolean grow) {
        MicroHostBlockEntity host = MicroHostBlock.host(level, pos);
        if (host == null || !host.hasFluid()) return false;
        boolean lava = host.fluidCount(host.lava) > host.fluidCount(host.water);
        java.util.Arrays.fill(host.water, (byte) 0);
        java.util.Arrays.fill(host.lava, (byte) 0);
        Block fluidBlock = lava ? Blocks.LAVA : Blocks.WATER;
        if (grow && host.isEmpty()) {
            level.setBlock(pos, fluidBlock.defaultBlockState(), 3);
            chime(level, pos, player, true);
            feedback(player, "gulliverblocks.wand.grown", fluidBlock.getName(), "1×");
        } else {
            host.markUpdated();
            if (host.isEmpty()) level.removeBlock(pos, false);
            chime(level, pos, player, false);
            feedback(player, "gulliverblocks.wand.shrunk", fluidBlock.getName(), "—");
        }
        return true;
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
        if (gulliverblocks.common.DoubleBlocks.pairDirection(state) != null) {
            return shrinkDoubleBlock(level, pos, state, player);
        }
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

    /**
     * Shrink a REAL two-part block (door/bed/tall plant) to ½× — both halves
     * become stacked scaled entries in one host so it never comes out half.
     */
    private boolean shrinkDoubleBlock(Level level, BlockPos pos, BlockState state, Player player) {
        BlockPos basePos = gulliverblocks.common.DoubleBlocks.isSecondaryHalf(state)
                ? pos.relative(gulliverblocks.common.DoubleBlocks.pairDirection(state)) : pos;
        BlockState baseState = basePos.equals(pos) ? state : level.getBlockState(basePos);
        gulliverblocks.common.DoubleBlocks.Secondary sec =
                gulliverblocks.common.DoubleBlocks.secondaryHalf(baseState);
        if (sec == null) return false;
        if (level.isClientSide()) return true;
        Direction d = sec.dir();
        BlockPos secPos = basePos.relative(d);
        // Clear BOTH halves with drops + shape-cascade suppressed: clearing one
        // half of a door/bed otherwise makes vanilla destroy AND DROP the partner.
        level.setBlock(secPos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), CLEAR_HALF_FLAGS);
        level.setBlock(basePos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), CLEAR_HALF_FLAGS);
        level.setBlock(basePos, GBBlocks.MICRO_HOST.defaultBlockState(), Block.UPDATE_ALL);
        MicroHostBlockEntity host = MicroHostBlock.host(level, basePos);
        if (host == null) return false;
        int size = 4; // ½×
        int[] bo = pairBaseOffset(d, size);
        host.addEntry(bo[0], bo[1], bo[2], size, baseState, null);
        if (level instanceof ServerLevel server) {
            MicroHostBlockEntity.placeMicroScaled(server,
                    basePos.getX() * 8 + bo[0] + d.getStepX() * size,
                    basePos.getY() * 8 + bo[1] + d.getStepY() * size,
                    basePos.getZ() * 8 + bo[2] + d.getStepZ() * size, size, sec.state());
        }
        chime(level, basePos, player, false);
        feedback(player, "gulliverblocks.wand.shrunk", baseState.getBlock().getName(), "½×");
        return true;
    }

    /** Clearing one half of a door/bed makes vanilla destroy AND drop the other,
     *  and placing one half alone makes it self-destruct before its partner
     *  exists — suppress drops + the shape cascade for both. */
    private static final int CLEAR_HALF_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_SKIP_ALL_SIDEEFFECTS;
    private static final int PLACE_HALF_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    /** Floor-resting, centered base-half offset for a double-block pair of the
     *  given size (vertical doors sit on the floor; horizontal beds are centered
     *  along their shared axis) — keeps both halves inside one host cell. */
    private static int[] pairBaseOffset(Direction d, int size) {
        int perp = (8 - size) / 2;
        int dirStart = (8 - 2 * size) / 2;
        int bx = d.getStepX() != 0 ? (d.getStepX() > 0 ? dirStart : dirStart + size) : perp;
        int bz = d.getStepZ() != 0 ? (d.getStepZ() > 0 ? dirStart : dirStart + size) : perp;
        return new int[]{bx, 0, bz};
    }

    /** The paired half-entry in the same host, or null. */
    private static MicroEntry findPaired(MicroHostBlockEntity host, MicroEntry e, Direction pairDir) {
        int px = e.x + pairDir.getStepX() * e.size;
        int py = e.y + pairDir.getStepY() * e.size;
        int pz = e.z + pairDir.getStepZ() * e.size;
        for (MicroEntry o : host.entries) {
            if (o != e && o.x == px && o.y == py && o.z == pz && o.size == e.size) return o;
        }
        return null;
    }

    /** Resize both halves of a scaled double-block together (same host). */
    private boolean resizeDoublePair(Level level, BlockPos pos, MicroHostBlockEntity host,
                                     MicroEntry e, MicroEntry paired, int newSize, Player player) {
        boolean grow = newSize > e.size; // capture BEFORE mutating e.size (e aliases baseE/secE)
        MicroEntry baseE = gulliverblocks.common.DoubleBlocks.isSecondaryHalf(e.state) ? paired : e;
        MicroEntry secE = baseE == e ? paired : e;
        Direction d = gulliverblocks.common.DoubleBlocks.secondaryHalf(baseE.state).dir();
        int[] bo = pairBaseOffset(d, newSize);
        baseE.x = (byte) bo[0]; baseE.y = (byte) bo[1]; baseE.z = (byte) bo[2]; baseE.size = (byte) newSize;
        secE.x = (byte) (bo[0] + d.getStepX() * newSize);
        secE.y = (byte) (bo[1] + d.getStepY() * newSize);
        secE.z = (byte) (bo[2] + d.getStepZ() * newSize);
        secE.size = (byte) newSize;
        host.markUpdated();
        chime(level, pos, player, grow);
        feedback(player, grow ? "gulliverblocks.wand.grown" : "gulliverblocks.wand.shrunk",
                baseE.state.getBlock().getName(), ScaleMath.fractionName(baseE.step()));
        return true;
    }

    /** Grow a ½× scaled double-block back to two real full-size blocks. */
    private boolean growPairToReal(Level level, BlockPos pos, MicroHostBlockEntity host,
                                   MicroEntry e, MicroEntry paired, Player player) {
        if (host.entries.size() > 2 || host.hasFluid()) return fail(player, "gulliverblocks.wand.no_room");
        MicroEntry baseE = gulliverblocks.common.DoubleBlocks.isSecondaryHalf(e.state) ? paired : e;
        BlockState baseState = baseE.state;
        gulliverblocks.common.DoubleBlocks.Secondary sec =
                gulliverblocks.common.DoubleBlocks.secondaryHalf(baseState);
        if (sec == null) return false;
        BlockPos secPos = pos.relative(sec.dir());
        BlockState occ = level.getBlockState(secPos);
        if (!occ.isAir() && !occ.canBeReplaced()) return fail(player, "gulliverblocks.wand.no_room");
        host.entries.clear();
        // place both halves with the shape cascade suppressed so the first one
        // doesn't self-destruct before its partner exists, then settle them
        level.setBlock(pos, baseState, PLACE_HALF_FLAGS);
        level.setBlock(secPos, sec.state(), PLACE_HALF_FLAGS);
        level.updateNeighborsAt(pos, baseState.getBlock(), null);
        chime(level, pos, player, true);
        feedback(player, "gulliverblocks.wand.grown", baseState.getBlock().getName(), "1×");
        return true;
    }

    /** Grow a REAL two-part block to 2× — both halves become adjacent 2× structures. */
    private boolean growDoubleBlock(Level level, BlockPos pos, BlockState state, Player player) {
        BlockPos basePos = gulliverblocks.common.DoubleBlocks.isSecondaryHalf(state)
                ? pos.relative(gulliverblocks.common.DoubleBlocks.pairDirection(state)) : pos;
        BlockState baseState = basePos.equals(pos) ? state : level.getBlockState(basePos);
        gulliverblocks.common.DoubleBlocks.Secondary sec =
                gulliverblocks.common.DoubleBlocks.secondaryHalf(baseState);
        if (sec == null) return false;
        Direction d = sec.dir();
        BlockPos secPos = basePos.relative(d);
        BlockPos secMin = basePos.relative(d, 2); // 2x cells
        if (level.isClientSide()) return true;
        level.setBlock(secPos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), CLEAR_HALF_FLAGS);
        level.setBlock(basePos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), CLEAR_HALF_FLAGS);
        if (!BigBlock.canPlaceStructure(level, basePos, 1) || !BigBlock.canPlaceStructure(level, secMin, 1)) {
            level.setBlock(basePos, baseState, PLACE_HALF_FLAGS);
            level.setBlock(secPos, sec.state(), PLACE_HALF_FLAGS);
            return fail(player, "gulliverblocks.wand.no_room");
        }
        BigBlock.placeStructure(level, basePos, baseState, 1, null);
        BigBlock.placeStructure(level, secMin, sec.state(), 1, null);
        chime(level, basePos, player, true);
        feedback(player, "gulliverblocks.wand.grown", baseState.getBlock().getName(), "2×");
        return true;
    }

    private boolean growVanilla(Level level, BlockPos pos, BlockState state, Player player) {
        if (gulliverblocks.common.DoubleBlocks.pairDirection(state) != null) {
            return growDoubleBlock(level, pos, state, player);
        }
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
        // two-part block: shrink both halves together so it stays whole
        Direction pd = gulliverblocks.common.DoubleBlocks.pairDirection(e.state);
        MicroEntry paired = pd != null ? findPaired(host, e, pd) : null;
        if (paired != null) {
            return resizeDoublePair(level, pos, host, e, paired, e.size / 2, player);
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
        // two-part block: grow both halves together
        Direction pd = gulliverblocks.common.DoubleBlocks.pairDirection(e.state);
        MicroEntry paired = pd != null ? findPaired(host, e, pd) : null;
        if (paired != null) {
            return e.size >= 4
                    ? growPairToReal(level, pos, host, e, paired, player)
                    : resizeDoublePair(level, pos, host, e, paired, e.size * 2, player);
        }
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
        byte[] target = lava ? host.lava : host.water;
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
