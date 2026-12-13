//#if MC < 1.20.5
//$$ package gulliverblocks.mixin.item;
//$$
//$$ import gulliverblocks.item.Portions;
//$$ import net.minecraft.world.effect.MobEffectInstance;
//$$ import net.minecraft.world.item.ItemStack;
//$$ import net.minecraft.world.item.PotionItem;
//$$ import net.minecraft.world.item.alchemy.PotionUtils;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Redirect;
//$$
//$$ import java.util.ArrayList;
//$$ import java.util.List;
//$$
//$$ /** {@code MixinPotionItemClassic} before 1.20.5: a sip gives its share of the effects' durations, the rest stays in the bottle (D451). */
//$$ @Mixin(PotionItem.class)
//$$ public abstract class MixinPotionItemNbtClassic {
//$$     @Redirect(method = "finishUsingItem", at = @At(value = "INVOKE",
//$$             target = "Lnet/minecraft/world/item/alchemy/PotionUtils;getMobEffects(Lnet/minecraft/world/item/ItemStack;)Ljava/util/List;"))
//$$     private List<MobEffectInstance> gb$portion(ItemStack stack) {
//$$         List<MobEffectInstance> effects = PotionUtils.getMobEffects(stack);
//$$         float scale = Portions.duration(1.0F);
//$$         if (scale == 1.0F) return effects;
//$$         List<MobEffectInstance> out = new ArrayList<>(effects.size());
//$$         for (MobEffectInstance e : effects)
//$$             out.add(e.getEffect().isInstantenous() ? e : new MobEffectInstance(e.getEffect(),
//$$                     Math.max(1, (int) (e.getDuration() * scale + 0.5F)), e.getAmplifier(), e.isAmbient(), e.isVisible(), e.showIcon()));
//$$         return out;
//$$     }
//$$
//$$     @Redirect(method = "finishUsingItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;shrink(I)V"))
//$$     private void gb$consumeRest(ItemStack stack, int amount) {
//$$         if (Portions.finish(stack)) stack.shrink(amount);
//$$         else Portions.kept(true);
//$$     }
//$$ }
//#endif
