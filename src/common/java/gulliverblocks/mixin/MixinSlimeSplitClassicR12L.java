//#if MC < 1.21.2
//$$ package gulliverblocks.mixin;
//$$
//$$ import gulliverblocks.version.Lineage;
//$$ import net.minecraft.world.entity.monster.Slime;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Redirect;
//$$
//$$ /** Before 1.21.2 a slime splits without a conversion: each child takes its parent's home tag and self-test size (D459). */
//$$ @Mixin(Slime.class)
//$$ public abstract class MixinSlimeSplitClassicR12L {
//$$     @Redirect(method = "remove", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/monster/Slime;setSize(IZ)V"))
//$$     private void gb$r12lChildOfItsParent(Slime child, int size, boolean resetHealth) {
//$$         child.setSize(size, resetHealth);
//$$         Lineage.keepBody((Slime) (Object) this, child);
//$$     }
//$$ }
//#endif
