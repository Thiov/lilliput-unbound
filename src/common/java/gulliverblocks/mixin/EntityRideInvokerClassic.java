//#if MC < 1.20.5
//$$ package gulliverblocks.mixin;
//$$
//$$ import net.minecraft.world.entity.Entity;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.gen.Invoker;
//$$
//$$ /** Vanilla's own seating of a rider, for a framed vehicle (run outside its frame). */
//$$ @Mixin(Entity.class)
//$$ public interface EntityRideInvokerClassic {
//$$     @Invoker("positionRider")
//$$     void gb$positionRider(Entity passenger, Entity.MoveFunction move);
//$$ }
//#endif
