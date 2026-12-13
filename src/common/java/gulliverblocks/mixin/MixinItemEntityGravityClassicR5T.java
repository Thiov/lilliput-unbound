//#if MC < 1.20.5
//$$ package gulliverblocks.mixin;
//$$
//$$ import gulliverblocks.frame.Matter;
//$$ import net.minecraft.world.entity.Entity;
//$$ import net.minecraft.world.entity.item.ItemEntity;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.Constant;
//$$ import org.spongepowered.asm.mixin.injection.ModifyConstant;
//$$
//$$ /** {@code MixinItemEntityGravityR5T} before 1.20.5, where an item's gravity is a constant of its tick. */
//$$ @Mixin(ItemEntity.class)
//$$ public abstract class MixinItemEntityGravityClassicR5T {
//$$     @ModifyConstant(method = "tick", constant = @Constant(doubleValue = -0.04D))
//$$     private double gb$r5tScaledGravity(double gravity) {
//$$         Entity self = (Entity) (Object) this;
//$$         int k = self.level().isClientSide() ? Matter.lattice(self) : 0;
//$$         return k == 0 ? gravity : Math.scalb(gravity, k);
//$$     }
//$$ }
//#endif
