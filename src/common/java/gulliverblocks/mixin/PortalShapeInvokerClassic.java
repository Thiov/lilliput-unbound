//#if MC < 1.20.5
//$$ package gulliverblocks.mixin;
//$$
//$$ import net.minecraft.server.level.ServerLevel;
//$$ import net.minecraft.world.entity.Entity;
//$$ import net.minecraft.world.entity.EntityDimensions;
//$$ import net.minecraft.world.level.portal.PortalShape;
//$$ import net.minecraft.world.phys.Vec3;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.gen.Invoker;
//$$
//$$ /** Vanilla's free place at a portal's exit (private before 1.20.5). */
//$$ @Mixin(PortalShape.class)
//$$ public interface PortalShapeInvokerClassic {
//$$     @Invoker("findCollisionFreePosition")
//$$     static Vec3 gb$findCollisionFree(Vec3 pos, ServerLevel level, Entity entity, EntityDimensions dimensions) {
//$$         throw new AssertionError();
//$$     }
//$$ }
//#endif
