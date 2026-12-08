package gulliverblocks.mixin;

import gulliverblocks.life.FramePaths;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * A framed mob's jump decisions in frame units (P7, D134). The move control
 * runs in world units (AI, DESIGN.md 7.6), but "the next point is more than
 * a step up and close" and "the block I stand in is in my way" are about the
 * mob's own blocks: the offsets to the wanted position are taken in frame
 * blocks (so is the "arrived" threshold), the width is the frame width, and
 * the block test reads the lattice's view at the mob's frame position (a
 * world split cell is not one block in the way).
 */
@Mixin(MoveControl.class)
public abstract class MixinMoveControlP7 {
    @Shadow @Final protected Mob mob;
    @Shadow protected double wantedX;
    @Shadow protected double wantedY;
    @Shadow protected double wantedZ;

    @Unique
    private static final VoxelShape GB$P7B_IN_THE_WAY = Shapes.create(new AABB(0.0D, 0.0D, 0.0D, 1.0D, 1.0E9D, 1.0D));

    /** 2^k of the mob's frame for this tick (read once, at the first of the redirected calls). */
    @Unique
    private double gb$p7bScale = 1.0D;

    @Redirect(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Mob;getX()D"))
    private double gb$p7bFrameX(Mob m) {
        gb$p7bScale = FramePaths.frameScale(m);
        return wantedX - (wantedX - m.getX()) / gb$p7bScale;
    }

    @Redirect(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Mob;getY()D"))
    private double gb$p7bFrameY(Mob m) {
        return wantedY - (wantedY - m.getY()) / gb$p7bScale;
    }

    @Redirect(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Mob;getZ()D"))
    private double gb$p7bFrameZ(Mob m) {
        return wantedZ - (wantedZ - m.getZ()) / gb$p7bScale;
    }

    @Redirect(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Mob;getBbWidth()F"))
    private float gb$p7bFrameWidth(Mob m) {
        return (float) (m.getBbWidth() / gb$p7bScale);
    }

    @Redirect(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;getCollisionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/shapes/VoxelShape;"))
    private VoxelShape gb$p7bFrameBlock(BlockState state, BlockGetter level, BlockPos pos) {
        Boolean blocked = gb$p7bScale != 1.0D ? FramePaths.blockedInFrame(mob) : null;
        if (blocked == null) return state.getCollisionShape(level, pos);
        return blocked ? GB$P7B_IN_THE_WAY : Shapes.empty();
    }
}
