//#if MC < 1.21.2 && MC >= 1.20.5
//$$ package gulliverblocks.mixin.item;
//$$
//$$ import gulliverblocks.item.Portions;
//$$ import net.minecraft.world.effect.MobEffectInstance;
//$$ import net.minecraft.world.entity.LivingEntity;
//$$ import net.minecraft.world.item.ItemStack;
//$$ import net.minecraft.world.item.PotionItem;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.ModifyArg;
//$$ import org.spongepowered.asm.mixin.injection.Redirect;
//$$
//$$ import java.util.function.Consumer;
//$$
//$$ /**
//$$  * A sip of a potion before 1.21.2 (D451): its effects last the bite's share (same amplifier, PotionContents.onConsume's
//$$  * duration scale on the newer versions), and the potion is consumed only when nothing is left.
//$$  */
//$$ @Mixin(PotionItem.class)
//$$ public abstract class MixinPotionItemClassic {
//$$     @ModifyArg(method = "finishUsingItem", at = @At(value = "INVOKE",
//$$             target = "Lnet/minecraft/world/item/alchemy/PotionContents;forEachEffect(Ljava/util/function/Consumer;)V"))
//$$     private Consumer<MobEffectInstance> gb$portion(Consumer<MobEffectInstance> apply) {
//$$         float scale = Portions.duration(1.0F);
//$$         if (scale == 1.0F) return apply;
//$$         return e -> apply.accept(e.getEffect().value().isInstantenous() ? e : new MobEffectInstance(e.getEffect(),
//$$                 Math.max(1, (int) (e.getDuration() * scale + 0.5F)), e.getAmplifier(), e.isAmbient(), e.isVisible(), e.showIcon()));
//$$     }
//$$
//$$     @Redirect(method = "finishUsingItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;consume(ILnet/minecraft/world/entity/LivingEntity;)V"))
//$$     private void gb$consumeRest(ItemStack stack, int amount, LivingEntity owner) {
//$$         if (Portions.finish(stack)) stack.consume(amount, owner);
//$$         else Portions.kept(true);
//$$     }
//$$ }
//#endif
