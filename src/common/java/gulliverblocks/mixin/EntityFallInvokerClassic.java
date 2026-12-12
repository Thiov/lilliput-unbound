//#if MC < 1.21.2
//$$ package gulliverblocks.mixin;
//$$
//$$ import net.minecraft.core.BlockPos;
//$$ import net.minecraft.world.entity.Entity;
//$$ import net.minecraft.world.level.block.state.BlockState;
//$$ import net.minecraft.world.phys.Vec3;
//$$ import org.jspecify.annotations.Nullable;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.gen.Invoker;
//$$
//$$ /** 1.21.2's public Entity.doCheckFallDamage before 1.21.2, for the self-tests' landings: its two protected steps. */
//$$ @Mixin(Entity.class)
//$$ public interface EntityFallInvokerClassic {
//$$     @Invoker("checkSupportingBlock")
//$$     void gb$checkSupportingBlock(boolean onGround, @Nullable Vec3 movement);
//$$
//$$     @Invoker("checkFallDamage")
//$$     void gb$checkFallDamage(double y, boolean onGround, BlockState state, BlockPos pos);
//$$ }
//#endif
