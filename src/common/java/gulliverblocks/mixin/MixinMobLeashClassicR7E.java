//#if MC < 1.20.5
//$$ package gulliverblocks.mixin;
//$$
//$$ import gulliverblocks.matter.Leads;
//$$ import net.minecraft.world.entity.Entity;
//$$ import net.minecraft.world.entity.Mob;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//$$
//$$ /** A mob's leash remembers the scale of its lead (round 7, D377), before 1.20.5 where a leash is the mob's holder field. */
//$$ @Mixin(Mob.class)
//$$ public abstract class MixinMobLeashClassicR7E {
//$$     @Inject(method = "setLeashedTo", at = @At("HEAD"))
//$$     private void gb$r7eLeadScale(Entity holder, boolean broadcast, CallbackInfo ci) {
//$$         Leads.onLeash((Mob) (Object) this, holder);
//$$     }
//$$
//$$     @Inject(method = "dropLeash", at = @At("HEAD"))
//$$     private void gb$r7eLeadDrop(boolean broadcast, boolean drop, CallbackInfo ci) {
//$$         Leads.onLeash((Mob) (Object) this, null);
//$$     }
//$$ }
//#endif
