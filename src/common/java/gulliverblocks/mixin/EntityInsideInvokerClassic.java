//#if MC < 1.21.2
//$$ package gulliverblocks.mixin;
//$$
//$$ import net.minecraft.world.entity.Entity;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.gen.Invoker;
//$$
//$$ /** Before 1.21.2: a body's contact with the blocks inside its box, outside a move (MixinLivingEntityStillBodiesClassic). */
//$$ @Mixin(Entity.class)
//$$ public interface EntityInsideInvokerClassic {
//$$     @Invoker("tryCheckInsideBlocks")
//$$     void gb$tryCheckInsideBlocks();
//$$ }
//#endif
