//#if MC < 1.21.2
//$$ package gulliverblocks.mixin;
//$$
//$$ import gulliverblocks.version.TntPower;
//$$ import net.minecraft.nbt.CompoundTag;
//$$ import net.minecraft.util.Mth;
//$$ import net.minecraft.world.entity.item.PrimedTnt;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.Unique;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.ModifyArg;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//$$
//$$ /** A primed TNT's own explosion power before 1.21.2 (version/TntPower, D449): 4 unless the exporter scaled it. */
//$$ @Mixin(PrimedTnt.class)
//$$ public abstract class MixinPrimedTntPowerClassic implements TntPower {
//$$     @Unique
//$$     private float gb$explosionPower = 4.0F;
//$$
//$$     @Override
//$$     public float gb$power() {
//$$         return gb$explosionPower;
//$$     }
//$$
//$$     @Override
//$$     public void gb$setPower(float power) {
//$$         gb$explosionPower = power;
//$$     }
//$$
    //#if MC >= 1.20.5
//$$     @ModifyArg(method = "explode", at = @At(value = "INVOKE",
//$$             target = "Lnet/minecraft/world/level/Level;explode(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;Lnet/minecraft/world/level/ExplosionDamageCalculator;DDDFZLnet/minecraft/world/level/Level$ExplosionInteraction;)Lnet/minecraft/world/level/Explosion;"),
//$$             index = 6)
    //#else
//$$     @ModifyArg(method = "explode", at = @At(value = "INVOKE",
//$$             target = "Lnet/minecraft/world/level/Level;explode(Lnet/minecraft/world/entity/Entity;DDDFLnet/minecraft/world/level/Level$ExplosionInteraction;)Lnet/minecraft/world/level/Explosion;"),
//$$             index = 4)
    //#endif
//$$     private float gb$ownPower(float power) {
//$$         return gb$explosionPower;
//$$     }
//$$
//$$     @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
//$$     private void gb$savePower(CompoundTag tag, CallbackInfo ci) {
//$$         if (gb$explosionPower != 4.0F) tag.putFloat("explosion_power", gb$explosionPower);
//$$     }
//$$
//$$     @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
//$$     private void gb$loadPower(CompoundTag tag, CallbackInfo ci) {
//$$         if (tag.contains("explosion_power", net.minecraft.nbt.Tag.TAG_ANY_NUMERIC))
//$$             gb$explosionPower = Mth.clamp(tag.getFloat("explosion_power"), 0.0F, 128.0F);
//$$     }
//$$ }
//#endif
