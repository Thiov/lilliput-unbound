package gulliverblocks.debug;

import gulliverblocks.frame.ScaleFrame;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.platform.Services;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.function.Predicate;

/**
 * Round 5, fluid frames (docs/status/R5-fluid-frames.md, D274-D279; index
 * 17, only with Gulliver loaded). The server half: a 1/8 Gulliver body that
 * keeps its own movement in the world (as players do, D270) reads fluids in
 * the frame of its size. On the floor of a 1/8 pond it stands under the
 * pond's own surface (not in the world cells' aggregate water), its eyes are
 * in water and its air drains; normal water is an ocean to it; a Gulliver
 * mob outside the rule stays fully framed. The client half is the player
 * scenario's pond station (scripts/playtest.sh).
 */
public final class SelfTestR5Fluid implements SelfTestPart {
    private static final int X0 = SelfTestPart.origin(17), Z0 = SelfTestPart.origin(17), Y0 = 200;
    private static final int BUILD = 2, START = 12, END = 50;
    private static final int POND = 0, OCEAN = 1, MOB = 2;
    private final boolean gulliver = Services.platform().isModLoaded("gulliver");
    private final Pig[] pigs = new Pig[3];
    private final double[] height = new double[3];
    private final boolean[] wet = new boolean[3], eyes = new boolean[3], unframed = new boolean[3], fluidFramed = new boolean[3];
    private final int[] air = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE};
    private boolean sized = true;
    private Predicate<Entity> rule;

    @Override
    public String name() {
        return "R5 fluid frames";
    }

    @Override
    public void place(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        if (!gulliver) return;
        if (tick == BUILD) {
            SelfTest.forceArea(world, X0 - 2, Z0 - 2, X0 + 12, Z0 + 8, true);
            SelfTestP3.clear(world, new AABB(X0 - 2, Y0 - 2, Z0 - 2, X0 + 12, Y0 + 6, Z0 + 8));
            BlockState stone = Blocks.STONE.defaultBlockState(), water = Blocks.WATER.defaultBlockState();
            for (int x = 0; x < 11; x++)
                for (int z = 0; z < 4; z++) world.setBlock(new BlockPos(X0 + x, Y0, Z0 + z), stone, Block.UPDATE_ALL);
            // a 1/8 basin (lattice -3) on the floor, like the player scenario's: 8 x 4 x 8 cells, water 6 x 3 x 6 inside
            int x0 = 8 * (X0 + 1), y0 = 8 * (Y0 + 1), z0 = 8 * (Z0 + 1);
            for (int x = x0; x <= x0 + 7; x++)
                for (int z = z0; z <= z0 + 7; z++)
                    for (int y = y0; y <= y0 + 3; y++) {
                        boolean wall = y == y0 || x == x0 || z == z0 || x == x0 + 7 || z == z0 + 7;
                        w.place(-3, x, y, z, wall ? stone : water, true);
                    }
            // two columns of normal water, two blocks deep, each in stone
            for (int c = 0; c < 2; c++)
                for (int x = 0; x < 3; x++)
                    for (int z = 0; z < 3; z++)
                        for (int y = 1; y <= 2; y++)
                            world.setBlock(new BlockPos(X0 + 4 + 3 * c + x, Y0 + y, Z0 + z), x == 1 && z == 1 ? water : stone, Block.UPDATE_ALL);
        } else if (tick == START) {
            double[][] at = {{X0 + 1.5D, Y0 + 1.125D, Z0 + 1.5D}, {X0 + 5.5D, Y0 + 1.0D, Z0 + 1.5D}, {X0 + 8.5D, Y0 + 1.0D, Z0 + 1.5D}};
            for (int i = 0; i < pigs.length; i++) {
                Pig pig = EntityTypes.PIG.create(world, EntitySpawnReason.COMMAND);
                pig.snapTo(at[i][0], at[i][1], at[i][2], 0.0F, 0.0F);
                pig.setPersistenceRequired();
                pig.setSilent(true);
                pig.getGoalSelector().removeAllGoals(g -> true);
                world.addFreshEntity(pig);
                sized &= gb$r5wResize(pig, 0.125F);
                pigs[i] = pig;
            }
            // the pond and ocean bodies move by their own rules and are framed for fluids only, like a player (D274)
            rule = ScaleFrame.fluidOnly;
            Pig a = pigs[POND], b = pigs[OCEAN];
            ScaleFrame.fluidOnly = rule.or(e -> e == a || e == b);
        } else if (tick > START + 2 && tick < END) {
            for (int i = 0; i < pigs.length; i++) {
                Pig pig = pigs[i];
                ScaleFrame.State s = ScaleFrame.state(pig);
                height[i] = Math.max(height[i], pig.getFluidHeight(FluidTags.WATER));
                wet[i] |= pig.isInWater();
                eyes[i] |= pig.isEyeInFluid(FluidTags.WATER);
                air[i] = Math.min(air[i], pig.getAirSupply());
                unframed[i] |= s != null && s.lattice() == 0;
                fluidFramed[i] |= s != null && s.fluidLattice() == -3;
            }
        } else if (tick == END) {
            ScaleFrame.fluidOnly = rule;
            // The scan reads the cells the body's box touches, as vanilla's does: a body 0.9 of its blocks tall with
            // water over its head measures one full block of its own, 1/8 here, in world units after the frame (D276).
            // (Unframed it measured the world cell's aggregate water in the pond and a whole world block in the ocean.)
            //#if MC >= 26.1
            double own = 0.125D;
            //#else
            //$$ // before 26.1 vanilla measures from the box less 0.001 blocks (here 0.001 of its own)
            //$$ double own = 0.125D * (1.0D - 0.001D);
            //$$ for (int i : new int[]{POND, OCEAN}) if (Math.abs(height[i] - own) < 1.0E-9D) height[i] = own;
            //#endif
            SelfTest.check(sized && fluidFramed[POND] && unframed[POND] && wet[POND] && height[POND] == own,
                    "R5 fluid frames: a 1/8 Gulliver body moving by its own rules is under water on the floor of a 1/8 pond (water "
                            + height[POND] + " above its feet, expected " + own + "; fluid frame " + fluidFramed[POND] + ", moves in the world "
                            + unframed[POND] + ", in water " + wet[POND] + ")");
            SelfTest.check(eyes[POND] && air[POND] < pigs[POND].getMaxAirSupply(),
                    "R5 fluid frames: under the pond's surface its eyes are in water and its air drains (eyes " + eyes[POND] + ", air down to "
                            + air[POND] + " of " + pigs[POND].getMaxAirSupply() + ")");
            SelfTest.check(fluidFramed[OCEAN] && wet[OCEAN] && eyes[OCEAN] && height[OCEAN] == own && air[OCEAN] < pigs[OCEAN].getMaxAirSupply(),
                    "R5 fluid frames: normal water is an ocean to it, read in its own blocks (water " + height[OCEAN] + " above its feet, expected "
                            + own + ", eyes " + eyes[OCEAN] + ", air down to " + air[OCEAN] + ")");
            SelfTest.check(!fluidFramed[MOB] && !unframed[MOB] && wet[MOB],
                    "R5 fluid frames: a Gulliver mob outside the rule stays fully framed (fluid frame " + fluidFramed[MOB] + ", moved in the world "
                            + unframed[MOB] + ", in water " + wet[MOB] + ")");
            for (Pig pig : pigs) if (pig != null) pig.discard();
            int x0 = 8 * (X0 + 1), y0 = 8 * (Y0 + 1), z0 = 8 * (Z0 + 1);
            for (int x = x0; x <= x0 + 7; x++)
                for (int z = z0; z <= z0 + 7; z++)
                    for (int y = y0; y <= y0 + 3; y++) w.place(-3, x, y, z, Blocks.AIR.defaultBlockState(), true);
            SelfTestP3.clear(world, new AABB(X0 - 2, Y0 - 2, Z0 - 2, X0 + 12, Y0 + 6, Z0 + 8));
            SelfTest.forceArea(world, X0 - 2, Z0 - 2, X0 + 12, Z0 + 8, false);
        }
    }

    @Override
    public void verify(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
    }

    private static boolean gb$r5wResize(Entity e, float size) {
        try {
            Class.forName("gulliver.api.IResizeableLiving").getMethod("setBaseSize", float.class).invoke(e, size);
            return true;
        } catch (ReflectiveOperationException | LinkageError x) {
            return false;
        }
    }
}
