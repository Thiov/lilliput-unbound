package gulliverblocks.common;

import gulliverblocks.block.MicroHostBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import static gulliverblocks.block.MicroHostBlockEntity.amt;
import static gulliverblocks.block.MicroHostBlockEntity.idx;

/**
 * Physical effects of micro fluids on entities, proportional to how
 * much of the entity is actually in contact — a puddle of 1/8-scale
 * lava singes a full-size player instead of vanilla-lava-broiling
 * them, while a shrunken (Gulliver) player wading through the same
 * puddle gets the full experience.
 */
public final class MicroFluidEffects {
    private MicroFluidEffects() {}

    public static void apply(MicroHostBlockEntity be, Entity entity) {
        boolean anyWater = false, anyLava = false;
        double waterVolume = 0, lavaVolume = 0;
        AABB bb = entity.getBoundingBox();
        BlockPos pos = be.getBlockPos();
        double u = 1.0 / ScaleMath.GRID;
        double voxelVolume = u * u * u;

        for (int y = 0; y < 8; y++) {
            for (int z = 0; z < 8; z++) {
                for (int x = 0; x < 8; x++) {
                    int i = idx(x, y, z);
                    int wa = amt(be.water, i);
                    int la = amt(be.lava, i);
                    if (wa == 0 && la == 0) continue;
                    AABB voxel = new AABB(pos.getX() + x * u, pos.getY() + y * u, pos.getZ() + z * u,
                            pos.getX() + (x + 1) * u, pos.getY() + (y + 1) * u, pos.getZ() + (z + 1) * u);
                    if (!bb.intersects(voxel)) continue;
                    // weight by how full the voxel is, so a shallow flow is gentler
                    if (wa > 0) { anyWater = true; waterVolume += voxelVolume * (wa / 8.0); }
                    else { anyLava = true; lavaVolume += voxelVolume * (la / 8.0); }
                }
            }
        }
        if (!anyWater && !anyLava) return;

        double entityVolume = Math.max(1.0E-4,
                bb.getXsize() * bb.getYsize() * bb.getZsize());

        if (anyWater) {
            double fraction = Math.min(1.0, waterVolume / entityVolume * 4.0);
            if (entity.isOnFire()) entity.clearFire();
            // buoyancy + drag proportional to submersion
            Vec3 dm = entity.getDeltaMovement();
            entity.setDeltaMovement(dm.multiply(1.0 - 0.25 * fraction, 1.0, 1.0 - 0.25 * fraction)
                    .add(0.0, 0.045 * fraction, 0.0));
        }
        if (anyLava && !entity.fireImmune()) {
            float fraction = (float) Math.min(1.0, lavaVolume / entityVolume * 8.0);
            Vec3 dm = entity.getDeltaMovement();
            entity.setDeltaMovement(dm.multiply(1.0 - 0.3 * fraction, 1.0, 1.0 - 0.3 * fraction));
            entity.igniteForSeconds(Math.max(1.0F, 8.0F * fraction));
            entity.hurt(entity.damageSources().lava(), Math.max(0.5F, 4.0F * fraction));
        }
    }
}
