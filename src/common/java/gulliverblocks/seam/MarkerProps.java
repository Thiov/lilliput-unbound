package gulliverblocks.seam;

import gulliverblocks.block.LatticeMarkerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;

/**
 * The per-state part of what a marker presents (DESIGN.md 6.1, 6.2): light
 * opacity, light emission and fluid. Shapes, signals and comparator output
 * depend on the position and are computed live by {@link Seams}.
 *
 * Fluid code: 0 none; per fluid type (water 1..16, lava 17..32) 0 = source,
 * 1..7 = flowing with that amount, 8..15 = falling with amount 1..8.
 */
public record MarkerProps(int opacity, int light, int fluid) {
    public static final MarkerProps EMPTY = new MarkerProps(0, 0, 0);
    public static final int FLUID_CODES = 33;

    public static int encode(FluidState f) {
        if (f.isEmpty()) return 0;
        int base;
        Fluid type = f.getType();
        if (type.isSame(Fluids.WATER)) base = 1;
        else if (type.isSame(Fluids.LAVA)) base = 17;
        else return 0; // modded fluids are presented by their own blocks (P5)
        if (f.isSource()) return base;
        int amount = Math.max(1, Math.min(8, f.getAmount()));
        boolean falling = f.getValue(FlowingFluid.FALLING);
        return base + (falling ? 7 + amount : Math.min(7, amount));
    }

    public static FluidState decode(int code) {
        if (code <= 0 || code >= FLUID_CODES) return Fluids.EMPTY.defaultFluidState();
        FlowingFluid type = code < 17 ? Fluids.WATER : Fluids.LAVA;
        int c = (code - 1) % 16;
        if (c == 0) return type.getSource(false);
        if (c <= 7) return type.getFlowing(c, false);
        return type.getFlowing(c - 7, true);
    }

    public BlockState apply(BlockState marker) {
        return marker.setValue(LatticeMarkerBlock.OPACITY, opacity).setValue(LatticeMarkerBlock.LIGHT, light)
                .setValue(LatticeMarkerBlock.FLUID, fluid);
    }

    public static MarkerProps of(BlockState marker) {
        return new MarkerProps(marker.getValue(LatticeMarkerBlock.OPACITY), marker.getValue(LatticeMarkerBlock.LIGHT),
                marker.getValue(LatticeMarkerBlock.FLUID));
    }
}
