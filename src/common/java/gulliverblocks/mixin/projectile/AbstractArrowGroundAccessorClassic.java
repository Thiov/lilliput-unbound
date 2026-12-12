//#if MC < 1.21.2
//$$ package gulliverblocks.mixin.projectile;
//$$
//$$ import net.minecraft.world.entity.projectile.AbstractArrow;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.gen.Accessor;
//$$
//$$ /** Before 1.21.2 an arrow at rest keeps a velocity: the self-tests read its in-ground flag instead (D452). */
//$$ @Mixin(AbstractArrow.class)
//$$ public interface AbstractArrowGroundAccessorClassic {
//$$     @Accessor("inGround")
//$$     boolean gb$inGround();
//$$ }
//#endif
