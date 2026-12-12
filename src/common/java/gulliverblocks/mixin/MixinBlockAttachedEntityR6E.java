package gulliverblocks.mixin;

import gulliverblocks.matter.EntityItems;
import gulliverblocks.matter.Hanging;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.world.entity.decoration.BlockAttachedEntity;
import net.minecraft.world.level.storage.ValueInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Hanging things of a lattice stay attached to their lattice block (D342, matter/Hanging): their block position is a
 * lattice position, moving them maps the world point into their lattice, their survival check runs in their lattice
 * level, and their saved block position is checked against their lattice position on load.
 */
@Mixin(BlockAttachedEntity.class)
public abstract class MixinBlockAttachedEntityR6E {
    @Shadow
    protected BlockPos pos;

    @Shadow
    protected abstract void recalculateBoundingBox();

    @Inject(method = "setPos(DDD)V", at = @At("HEAD"), cancellable = true)
    private void gb$r6eSetPos(double x, double y, double z, CallbackInfo ci) {
        BlockAttachedEntity self = (BlockAttachedEntity) (Object) this;
        int k = EntityItems.home(self);
        if (k == 0 || Hanging.inLattice(self)) return;
        ci.cancel();
        // the client keeps the lattice block its add packet named (D343): position packets of a hanging thing name a world point
        if (self.level().isClientSide()) return;
        this.pos = Hanging.latticePos(k, x, y, z);
        recalculateBoundingBox();
        self.needsSync = true;
    }

    @Redirect(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/decoration/BlockAttachedEntity;survives()Z"))
    private boolean gb$r6eSurvivesInLattice(BlockAttachedEntity self) {
        return Hanging.survives(self);
    }

    @Redirect(method = "readAdditionalSaveData", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/core/BlockPos;closerThan(Lnet/minecraft/core/Vec3i;D)Z"))
    //#if MC >= 1.21.2
    private boolean gb$r6eSavedPosNear(BlockPos stored, Vec3i at, double distance) {
        BlockAttachedEntity self = (BlockAttachedEntity) (Object) this;
        int k = EntityItems.home(self);
        if (k == 0) return stored.closerThan(at, distance);
        return stored.closerThan(Hanging.latticePos(k, self.getX(), self.getY(), self.getZ()), distance);
    }
    //#else
    //$$ private boolean gb$r6eSavedPosNear(BlockPos stored, Vec3i at, double distance, net.minecraft.nbt.CompoundTag tag) {
    //$$     BlockAttachedEntity self = (BlockAttachedEntity) (Object) this;
    //$$     int k = EntityItems.home(self);
    //$$     if (k == 0) return stored.closerThan(at, distance);
    //$$     // before 1.21.2 a painting's variant is read first and moves it with its block position not yet read: the saved
    //$$     // position decides
    //$$     net.minecraft.nbt.ListTag p = tag.getList("Pos", net.minecraft.nbt.Tag.TAG_DOUBLE);
    //$$     return stored.closerThan(Hanging.latticePos(k, p.getDouble(0), p.getDouble(1), p.getDouble(2)), distance);
    //$$ }
    //#endif

    @Inject(method = "readAdditionalSaveData", at = @At("RETURN"))
    private void gb$r6eBoxAfterLoad(ValueInput input, CallbackInfo ci) {
        if (this.pos != null && EntityItems.home((BlockAttachedEntity) (Object) this) != 0) recalculateBoundingBox();
    }
}
