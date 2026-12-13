//#if MC < 1.20.5
//$$ package gulliverblocks.mixin.family;
//$$
//$$ import gulliverblocks.family.Targets;
//$$ import net.minecraft.core.BlockPos;
//$$ import net.minecraft.core.GlobalPos;
//$$ import net.minecraft.nbt.CompoundTag;
//$$ import net.minecraft.resources.ResourceKey;
//$$ import net.minecraft.world.item.CompassItem;
//$$ import net.minecraft.world.item.context.UseOnContext;
//$$ import net.minecraft.world.level.Level;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.Shadow;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Redirect;
//$$
//$$ /** {@code MixinCompassLodestoneR7B} before 1.20.5, where the compass writes its target into its tags (D369). */
//$$ @Mixin(CompassItem.class)
//$$ public abstract class MixinCompassLodestoneClassicR7B {
//$$     @Shadow
//$$     private void addLodestoneTags(ResourceKey<Level> dimension, BlockPos pos, CompoundTag tag) {
//$$         throw new AssertionError();
//$$     }
//$$
//$$     @Redirect(method = "useOn", at = @At(value = "INVOKE",
//$$             target = "Lnet/minecraft/world/item/CompassItem;addLodestoneTags(Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/core/BlockPos;Lnet/minecraft/nbt/CompoundTag;)V"))
//$$     private void gb$r7bLodestone(CompassItem self, ResourceKey<Level> dimension, BlockPos pos, CompoundTag tag, UseOnContext context) {
//$$         GlobalPos target = Targets.lodestone(context.getLevel(), dimension, pos);
//$$         addLodestoneTags(target.dimension(), target.pos(), tag);
//$$     }
//$$ }
//#endif
