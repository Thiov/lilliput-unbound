package gulliverblocks.debug;

import gulliverblocks.api.Bodies;
import gulliverblocks.frame.ScaleFrame;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.network.FrameHandshake;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Round 5, frames for players (docs/status/R5-frames.md, D250-D259; index
 * 14). The server half that needs no client: a framed body in normal world
 * water is in water (the fluid scan reads the view, D257), for a fine and a
 * coarse frame; the lattice players are framed in never is a paged one
 * (D254); nobody predicts frames without the handshake (D252). The client
 * half is scripts/framecheck.sh.
 */
public final class SelfTestR5Frames implements SelfTestPart {
    private static final int X0 = SelfTestPart.origin(14), Z0 = SelfTestPart.origin(14), Y0 = 200;
    private static final int BUILD = 2, START = 12, END = 40;
    private static final int[] LATTICES = {-3, 1};
    private final Pig[] pigs = new Pig[LATTICES.length];
    private final boolean[] framed = new boolean[LATTICES.length], wet = new boolean[LATTICES.length];

    @Override
    public String name() {
        return "R5 frames";
    }

    @Override
    public void place(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        if (tick == BUILD) {
            SelfTest.forceArea(world, X0 - 2, Z0 - 2, X0 + 10, Z0 + 10, true);
            SelfTestP3.clear(world, new AABB(X0 - 2, Y0 - 2, Z0 - 2, X0 + 10, Y0 + 8, Z0 + 10));
            BlockState stone = Blocks.STONE.defaultBlockState(), water = Blocks.WATER.defaultBlockState();
            // a basin of world blocks: 5 x 4 x 5 of water inside stone
            for (int x = 0; x < 7; x++)
                for (int y = 0; y < 5; y++)
                    for (int z = 0; z < 7; z++) {
                        boolean wall = x == 0 || x == 6 || z == 0 || z == 6 || y == 0;
                        world.setBlock(new BlockPos(X0 + x, Y0 + y, Z0 + z), wall ? stone : water, Block.UPDATE_ALL);
                    }
        } else if (tick == START) {
            for (int i = 0; i < LATTICES.length; i++) {
                Pig pig = EntityTypes.PIG.create(world, EntitySpawnReason.COMMAND);
                Bodies.setTestSize(pig, Math.scalb(1.0D, LATTICES[i]));
                pig.refreshDimensions();
                Vec3 at = new Vec3(X0 + 2.0D + 3.0D * i, Y0 + 1.5D, Z0 + 3.5D);
                pig.snapTo(at.x, at.y, at.z, 0.0F, 0.0F);
                pig.setPersistenceRequired();
                pig.setSilent(true);
                pig.setPermanentlyInvulnerable(true);
                pig.setNoGravity(true);
                pig.getGoalSelector().removeAllGoals(g -> true);
                world.addFreshEntity(pig);
                pigs[i] = pig;
            }
        } else if (tick > START && tick < END) {
            // the first ticks decide: a body without gravity drifts in water
            for (int i = 0; i < LATTICES.length && tick <= START + 5; i++) {
                Pig pig = pigs[i];
                ScaleFrame.State s = pig == null ? null : ScaleFrame.state(pig);
                framed[i] |= s != null && s.lattice() == LATTICES[i];
                wet[i] |= pig != null && pig.isInWater() && pig.getFluidHeight(net.minecraft.tags.FluidTags.WATER) > 0.0D;
            }
        } else if (tick == END) {
            for (int i = 0; i < LATTICES.length; i++) {
                Pig pig = pigs[i];
                SelfTest.check(framed[i] && wet[i],
                        "R5 frames: a body framed at lattice " + LATTICES[i] + " in normal world water is in water (framed " + framed[i]
                                + ", in water " + wet[i] + ", ends at " + (pig == null ? null : pig.position()) + ")");
                if (pig != null) {
                    Bodies.setTestSize(pig, null);
                    pig.discard();
                }
            }
            SelfTestP3.clear(world, new AABB(X0, Y0, Z0, X0 + 7, Y0 + 5, Z0 + 7));
            SelfTest.forceArea(world, X0 - 2, Z0 - 2, X0 + 10, Z0 + 10, false);
            int fits = ScaleFrame.playerMinLattice(world.dimensionType(), -5);
            SelfTest.check(fits <= -1 && gulliverblocks.lattice.LatticeGeometry.compute(world.dimensionType(), fits) != null
                            && (fits == -5 || gulliverblocks.lattice.LatticeGeometry.compute(world.dimensionType(), fits - 1) == null)
                            && ScaleFrame.playerMinLattice(world.dimensionType(), -1) == -1,
                    "R5 frames: players are framed no finer than the finest lattice that fits one level (" + fits + " here)");
            SelfTest.check(!FrameHandshake.predicts(pigs[0]) && !ScaleFrame.playerPredicts.test(pigs[0]),
                    "R5 frames: nobody predicts frames without the handshake");
        }
    }

    @Override
    public void verify(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
    }
}
