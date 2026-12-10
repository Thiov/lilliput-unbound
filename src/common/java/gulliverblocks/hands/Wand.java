package gulliverblocks.hands;

import gulliverblocks.block.LatticeMarkerBlock;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.LatticeOctree;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.piston.MovingPistonBlock;
import net.minecraft.world.level.block.piston.PistonHeadBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The Lattice Wand's work on the server (DESIGN.md 9.4): a placed block
 * moves to another lattice as an object. A plain use brings it to the
 * user's own size (D283: a tiny's wand makes blocks tiny, a giant's makes
 * them big), one step smaller when it already is that size; sneaking grows
 * it one step. Shrinking puts it into the cell at the clicked point;
 * growing puts it into the coarser cell that holds it, which must be empty
 * otherwise. State and
 * block entity data (a chest's contents) go with it; nothing drops and
 * nothing is updated as if the block had been broken.
 */
public final class Wand {
    private Wand() {}

    private static final int SILENT = Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS;

    /** Blocks that are one object in one cell: no second half elsewhere, not unbreakable (unless creative). */
    public static boolean movable(ServerPlayer p, BlockState state, ServerLevel level, BlockPos pos) {
        if (state.isAir() || LatticeMarkerBlock.is(state)) return false;
        if (state.getDestroySpeed(level, pos) < 0.0F && !p.isCreative()) return false;
        if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) || state.hasProperty(BlockStateProperties.BED_PART)) return false;
        if (state.hasProperty(BlockStateProperties.CHEST_TYPE) && state.getValue(BlockStateProperties.CHEST_TYPE) != ChestType.SINGLE) return false;
        if (state.hasProperty(BlockStateProperties.EXTENDED) && state.getValue(BlockStateProperties.EXTENDED)) return false;
        return !(state.getBlock() instanceof PistonHeadBlock) && !(state.getBlock() instanceof MovingPistonBlock);
    }

    /** The cell a block of {@code from} moves to in lattice {@code k}: the cell at the clicked point when finer, the coarser cell around it when coarser. */
    public static Cell destination(Cell from, int k, Vec3 inside) {
        return k > from.k() ? from.ancestor(k) : Aim.containing(k, inside.x, inside.y, inside.z);
    }

    /** The lattice a use moves a block of lattice {@code from} to (D283): the user's lattice, else one step smaller; sneaking one step bigger. */
    public static int target(int from, int user, boolean grow) {
        if (grow) return from + 1;
        return user != from ? user : from - 1;
    }

    public static InteractionResult use(ServerPlayer p, LatticeWorld w, LatticeBlockHitResult hit, boolean grow) {
        Cell from = hit.cell();
        int k = target(from.k(), Hands.bodyLattice(p, w), grow);
        if (k < w.minLattice() || k > w.maxLattice()) return refuse(p, "limit", LatticeOctree.scaleName(from.k()));
        LatticeWorld.At at = w.at(from);
        if (at == null || !p.mayBuild()) return InteractionResult.FAIL;
        ServerLevel level = at.level();
        BlockPos pos = at.pos();
        BlockState state = level.getBlockState(pos);
        if (!movable(p, state, level, pos)) return refuse(p, "cant", state.getBlock().getName());
        Vec3 inside = Hands.inside(hit.getLocation(), hit.getDirection(), from.k());
        Cell to = destination(from, k, inside);

        // the loader's events: the block leaves the world blocks it is in and arrives in those of its new cell
        ServerLevel world = w.level();
        BlockEntity be = level.getBlockEntity(pos);
        List<BlockPos> touched = new ArrayList<>(Hands.worldCells(from, inside));
        for (BlockPos q : Hands.worldCells(to, inside)) if (!touched.contains(q)) touched.add(q);
        for (BlockPos q : touched) if (!HandEvents.get().allowBreak(p, world, q, state, be)) return InteractionResult.FAIL;

        CompoundTag data = be == null ? null : be.saveWithoutMetadata(level.registryAccess());
        if (!level.setBlock(pos, Blocks.AIR.defaultBlockState(), SILENT)) return InteractionResult.FAIL;
        String problem = w.place(k, to.x(), to.y(), to.z(), state, false);
        if (problem != null) {
            // back where it was, as it was
            w.place(from.k(), from.x(), from.y(), from.z(), state, true);
            restore(w, from, data);
            return refuse(p, "room", LatticeOctree.scaleName(k));
        }
        restore(w, to, data);
        p.sendOverlayMessage(Component.translatable("item.gulliver_blocks.lattice_wand.moved", state.getBlock().getName(), LatticeOctree.scaleName(k)));
        return InteractionResult.SUCCESS_SERVER;
    }

    private static void restore(LatticeWorld w, Cell cell, @Nullable CompoundTag data) {
        if (data == null) return;
        LatticeWorld.At at = w.at(cell);
        if (at == null) return;
        BlockEntity be = at.level().getBlockEntity(at.pos());
        if (be == null) return;
        be.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, at.level().registryAccess(), data));
        be.setChanged();
    }

    private static InteractionResult refuse(ServerPlayer p, String why, Object arg) {
        p.sendOverlayMessage(Component.translatable("item.gulliver_blocks.lattice_wand." + why, arg).withStyle(ChatFormatting.RED));
        return InteractionResult.FAIL;
    }
}
