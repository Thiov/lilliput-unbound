package gulliverblocks.debug;

import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.LatticePages;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.CellStore.Box;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/**
 * P8 self-test (area index 6), only when the config enables 1/32
 * (minLattice -5; scripts/selftest.sh writes it with GB_SELFTEST_MIN_LATTICE=-5):
 * 1/32 stone placed on both sides of the seam between pages 1 and 2 of the
 * Overworld (absolute 1/32 y 4096, world y 128) lands in the owning page,
 * each page's band holds the other page's border cells, the bands match
 * their owners, and everything is back after the restart; 1/32 water
 * from a walled-in source in page 2 falls through the seam into a 1/32
 * basin in page 1.
 */
public final class SelfTestPages implements SelfTestPart {
    private static final int K = -5;
    private static final int OX = SelfTestPart.origin(6) + 4, OZ = SelfTestPart.origin(6) + 4;
    /** The 1/32 column, inside world block (OX, *, OZ). */
    private static final int AX = (OX << -K) + 3, AZ = (OZ << -K) + 3;
    /** Seam between pages 1 and 2 of the Overworld at 1/32 (docs/status/P8-pages.md). */
    private static final int SEAM = 4096;
    /** Cells around the seam and one well inside each page. */
    private static final int[] YS = {3000, SEAM - 2, SEAM - 1, SEAM, SEAM + 1, 5000};
    private static final BlockState STONE = Blocks.STONE.defaultBlockState();
    /** The water: a source in page 2 (y 4097) walled in on four sides, a 3x3 basin in page 1 (floor y 4094). */
    private static final int WX = AX + 8, WATER_Y = SEAM + 1, FLOOR_Y = SEAM - 2;

    @Override
    public String name() {
        return "P8 pages";
    }

    private static void check(boolean ok, String what) {
        SelfTest.check(ok, "P8 " + what);
    }

    private static boolean enabled(LatticeWorld w) {
        return w.minLattice() <= K;
    }

    @Override
    public void place(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        if (!enabled(w)) return;
        if (tick == 0) {
            SelfTest.forceArea(world, OX - 16, OZ - 16, OX + 16, OZ + 16, true);
        } else if (tick == 1) {
            LatticePages p = w.pages(K);
            check(p != null && p.count() == 4 && p.pageOf(SEAM - 1) == 1 && p.pageOf(SEAM) == 2,
                    "the Overworld 1/32 lattice has 4 pages, the seam at y " + SEAM + " between pages 1 and 2 (" + p + ")");
            for (int y : YS) {
                String r = w.place(K, AX, y, AZ, STONE, true);
                check(r == null, "1/32 stone placed at y " + y + (r == null ? "" : ": " + r));
            }
        } else if (tick == 2) {
            SelfTest.settle(w);
            checkCells(w, "");
            LatticeLevel below = w.tileAt(K, AX, SEAM - 1, AZ), above = w.tileAt(K, AX, SEAM, AZ);
            if (below != null && above != null) {
                check(above.rawState(above.levelPos(AX, SEAM - 1, AZ)) == STONE,
                        "page 2's bottom band holds page 1's border cell");
                check(below.rawState(below.levelPos(AX, SEAM, AZ)) == STONE,
                        "page 1's top band holds page 2's border cell");
            }
            checkBands(w, "");
            boolean ok = true;
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    // The floor under the 3x3 inside, the rim one row higher around it.
                    boolean rim = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                    ok &= w.place(K, WX + dx, rim ? FLOOR_Y + 1 : FLOOR_Y, AZ + dz, STONE, true) == null;
                    if (Math.abs(dx) + Math.abs(dz) == 1) ok &= w.place(K, WX + dx, WATER_Y, AZ + dz, STONE, true) == null;
                }
            }
            String s = w.place(K, WX, WATER_Y, AZ, Blocks.WATER.defaultBlockState(), true);
            check(ok && s == null, "1/32 basin in page 1 and walled-in water source in page 2 placed (" + s + ")");
        } else if (tick == 300) {
            LatticeWorld.At fall = w.at(new Cell(K, WX, SEAM, AZ)), pool = w.at(new Cell(K, WX + 1, FLOOR_Y + 1, AZ + 1));
            check(fall != null && fall.state().getBlock() == Blocks.WATER
                            && pool != null && pool.state().getBlock() == Blocks.WATER,
                    "1/32 water fell through the page seam and spread in the basin (" + (fall == null ? null : fall.state())
                            + ", " + (pool == null ? null : pool.state()) + ")");
            SelfTest.settle(w);
            checkBands(w, " with water across the seam");
            // Band rows of a page don't tick (D176): a scheduled block tick and a fluid tick there are swallowed.
            LatticeLevel below = w.tileAt(K, AX, SEAM - 1, AZ);
            if (below != null) {
                net.minecraft.core.BlockPos band = below.levelPos(AX, SEAM, AZ), own = below.levelPos(AX, SEAM - 1, AZ);
                check(!below.shouldTickBlocksAt(band) && below.shouldTickBlocksAt(own),
                        "block entities tick in a page's own rows, not in its band rows");
                bandTicks = gulliverblocks.lattice.LatticeTicks.bandBlockTicks;
                bandFluidTicks = gulliverblocks.lattice.LatticeTicks.bandFluidTicks;
                below.scheduleTick(band, Blocks.STONE, 1);
                below.scheduleTick(band, net.minecraft.world.level.material.Fluids.WATER, 1);
            }
        } else if (tick == 310) {
            check(gulliverblocks.lattice.LatticeTicks.bandBlockTicks > bandTicks && gulliverblocks.lattice.LatticeTicks.bandFluidTicks > bandFluidTicks,
                    "scheduled block and fluid ticks in a page's band row are swallowed (" + (gulliverblocks.lattice.LatticeTicks.bandBlockTicks - bandTicks)
                            + " block, " + (gulliverblocks.lattice.LatticeTicks.bandFluidTicks - bandFluidTicks) + " fluid)");
            checkBands(w, " after ticks in a band row");
        } else if (tick == 420) {
            SelfTest.forceArea(world, OX - 16, OZ - 16, OX + 16, OZ + 16, false);
        }
    }

    private static int bandTicks, bandFluidTicks;

    @Override
    public void verify(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        if (!enabled(w)) return;
        if (tick == 0) {
            SelfTest.forceArea(world, OX - 16, OZ - 16, OX + 16, OZ + 16, true);
        } else if (tick == 5) {
            checkCells(w, " after the restart");
            checkBands(w, " after the restart");
        } else if (tick == 6) {
            SelfTest.forceArea(world, OX - 16, OZ - 16, OX + 16, OZ + 16, false);
        }
    }

    /** Every placed cell reads back as stone, from the page owning its y. */
    private static void checkCells(LatticeWorld w, String when) {
        for (int y : YS) {
            LatticeWorld.At at = w.at(new Cell(K, AX, y, AZ));
            check(at != null && at.state() == STONE, "1/32 stone at y " + y + " reads back" + when + " (" + (at == null ? null : at.state()) + ")");
            LatticeLevel l = w.tileAt(K, AX, y, AZ);
            int page = y < SEAM ? 1 : 2;
            check(l != null && l.page() == page && l.dimension().identifier().getPath().endsWith(LatticePages.idSuffix(page)),
                    "y " + y + " lives in page " + page + when + " (" + (l == null ? null : l.dimension().identifier()) + ")");
        }
    }

    private static void checkBands(LatticeWorld w, String when) {
        List<String> bands = w.verifyBands(new Box(0, 0, 0, 0, 0, 0));
        check(bands.isEmpty(), "page bands match their owners" + when + (bands.isEmpty() ? "" : ": " + bands.subList(0, Math.min(4, bands.size()))));
    }
}
