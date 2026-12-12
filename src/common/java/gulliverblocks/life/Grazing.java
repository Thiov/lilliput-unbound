package gulliverblocks.life;

import gulliverblocks.api.Bodies;
import gulliverblocks.block.LatticeMarkerBlock;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;

/**
 * Grazing at the grazer's size (round 12, D435; found building the showcase world: a 1/8 sheep turned the normal grass
 * block under it to dirt). Vanilla's {@code EatBlockGoal} looks at the grazer's world block: the plant there (short
 * grass) or a grass block under it, and eats it whole. A framed grazer (a sheep of another size) grazes in its frame:
 * what it stands on and in is its lattice's view, so a 1/8 sheep eats 1/8 short grass and turns a 1/8 grass block to
 * 1/8 dirt. Only blocks of its own lattice change: a coarser grass block or plant (a normal one, seen through the view
 * as a cover) is grazed, the sheep is fed and regrows its wool, but the block stays, as a 512th of a giant lawn leaves
 * no mark. A bigger grazer whose frame shows finer grass only as split cells grazes the world's grass under it, as
 * vanilla does (a 2x sheep on a normal lawn eats the normal grass block under it).
 */
public final class Grazing {
    private Grazing() {}

    /** Whether vanilla's grazing goal of this mob runs in its frame. */
    public static boolean framed(ServerLevel world, Mob mob) {
        return FrameBehaviors.framedBody(world, mob);
    }

    /** A bigger grazer: when its frame has nothing to eat it grazes the world's grass as vanilla does. */
    public static boolean grazesWorld(Mob mob) {
        return Bodies.size(mob) > 1.0D;
    }

    /** The grazing goal's check, after vanilla's chance: something to eat in the frame, or in the world for a bigger grazer. */
    public static boolean canGraze(ServerLevel world, Mob mob) {
        Boolean inFrame = FrameBehaviors.inFrame(world, mob, l -> l instanceof LatticeLevel ll ? edible(ll, mob.blockPosition()) : null);
        if (Boolean.TRUE.equals(inFrame)) return true;
        return (inFrame == null || grazesWorld(mob)) && edible(world, mob.blockPosition());
    }

    private static boolean edible(ServerLevel l, BlockPos pos) {
        return l.getBlockState(pos).is(BlockTags.EDIBLE_FOR_SHEEP) || l.getBlockState(pos.below()).is(Blocks.GRASS_BLOCK);
    }

    /** In a lattice level: its own blocks, and for a covered cell the coarser block it is part of. */
    private static boolean edible(LatticeLevel l, BlockPos pos) {
        return seen(l, pos).is(BlockTags.EDIBLE_FOR_SHEEP) || seen(l, pos.below()).is(Blocks.GRASS_BLOCK);
    }

    /** The block a frame cell belongs to: the lattice's own, or the coarser owner a cover stands for. */
    private static BlockState seen(LatticeLevel l, BlockPos pos) {
        BlockState v = l.viewState(pos);
        if (!LatticeMarkerBlock.is(v)) return v;
        LatticeWorld.At owner = LatticeWorld.of(l.parent()).ownerOf(new Cell(l.lattice(), l.toAbsX(pos.getX()), l.geometry().toAbsY(pos.getY()), l.toAbsZ(pos.getZ())));
        return owner == null ? v : owner.state();
    }

    /**
     * The bite, in the frame: 1 when the grazer ate (blocks of its lattice eaten, coarser ones left), 0 when its frame
     * had nothing to eat, -1 when it couldn't be framed (vanilla's world bite then).
     */
    public static int graze(ServerLevel world, Mob mob) {
        boolean griefing = world.getGameRules().get(GameRules.MOB_GRIEFING);
        Integer r = FrameBehaviors.inFrame(world, mob, l -> {
            if (!(l instanceof LatticeLevel ll)) return -1;
            BlockPos pos = mob.blockPosition();
            if (seen(ll, pos).is(BlockTags.EDIBLE_FOR_SHEEP)) {
                if (griefing && LatticeSpawner.own(ll, pos)) ll.destroyBlock(pos, false);
                return 1;
            }
            BlockPos below = pos.below();
            if (seen(ll, below).is(Blocks.GRASS_BLOCK)) {
                if (griefing && LatticeSpawner.own(ll, below)) {
                    ll.levelEvent(2001, below, Block.getId(Blocks.GRASS_BLOCK.defaultBlockState()));
                    ll.setBlock(below, Blocks.DIRT.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
                return 1;
            }
            return 0;
        });
        int out = r == null ? -1 : r;
        if (out == 1) mob.ate();
        return out;
    }
}
