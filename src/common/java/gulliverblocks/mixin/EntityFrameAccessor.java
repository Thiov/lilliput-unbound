package gulliverblocks.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.entity.EntityInLevelCallback;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The fields the Scale Frame writes directly (DESIGN.md 7.3): no setters, so no section move, no tracker update, no event. */
@Mixin(Entity.class)
public interface EntityFrameAccessor {
    @Accessor("level")
    void gb$setLevel(Level level);

    @Accessor("position")
    void gb$setPosition(Vec3 position);

    @Accessor("blockPosition")
    void gb$setBlockPosition(BlockPos pos);

    @Accessor("chunkPosition")
    void gb$setChunkPosition(ChunkPos pos);

    @Accessor("deltaMovement")
    Vec3 gb$deltaMovement();

    @Accessor("deltaMovement")
    void gb$setDeltaMovement(Vec3 v);

    @Accessor("bb")
    void gb$setBb(AABB bb);

    @Accessor("dimensions")
    EntityDimensions gb$dimensions();

    @Accessor("dimensions")
    void gb$setDimensions(EntityDimensions d);

    @Accessor("eyeHeight")
    float gb$eyeHeight();

    @Accessor("eyeHeight")
    void gb$setEyeHeight(float h);

    @Accessor("nextStep")
    float gb$nextStep();

    @Accessor("nextStep")
    void gb$setNextStep(float s);

    //#if MC >= 1.21.11
    @Accessor("lastKnownPosition")
    Vec3 gb$lastKnownPosition();

    @Accessor("lastKnownPosition")
    void gb$setLastKnownPosition(Vec3 p);

    @Accessor("lastKnownSpeed")
    Vec3 gb$lastKnownSpeed();

    @Accessor("lastKnownSpeed")
    void gb$setLastKnownSpeed(Vec3 v);
    //#endif

    @Accessor("inBlockState")
    void gb$setInBlockState(BlockState state);

    @Accessor("levelCallback")
    EntityInLevelCallback gb$levelCallback();

    @Accessor("levelCallback")
    void gb$setLevelCallback(EntityInLevelCallback callback);
}
