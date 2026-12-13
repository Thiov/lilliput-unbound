package gulliverblocks.mixin;

import gulliverblocks.matter.Explosions;
import net.minecraft.core.Holder;
//#if MC >= 1.21.2
import net.minecraft.core.particles.ExplosionParticleInfo;
//#else
//$$
//#endif
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
//#if MC >= 1.21.2
import net.minecraft.util.random.WeightedList;
//#else
//$$
//#endif
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** An explosion runs once per lattice with content in reach, at power / 2^k (DESIGN.md 8.5). */
@Mixin(ServerLevel.class)
public abstract class MixinServerLevelExplode {
    //#if MC >= 1.21.2
    @Inject(method = "explode(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;Lnet/minecraft/world/level/ExplosionDamageCalculator;DDDFZLnet/minecraft/world/level/Level$ExplosionInteraction;Lnet/minecraft/core/particles/ParticleOptions;Lnet/minecraft/core/particles/ParticleOptions;Lnet/minecraft/util/random/WeightedList;Lnet/minecraft/core/Holder;)V",
            at = @At("TAIL"))
    private void gb$latticePasses(Entity source, DamageSource damage, ExplosionDamageCalculator calc, double x, double y, double z, float r,
                                  boolean fire, Level.ExplosionInteraction interaction, ParticleOptions small, ParticleOptions large,
                                  WeightedList<ExplosionParticleInfo> particles, Holder<SoundEvent> sound, CallbackInfo ci) {
        Explosions.after((ServerLevel) (Object) this, source, damage, calc, x, y, z, r, fire, interaction, small, large, particles, sound);
    }
    //#elif MC < 1.20.5
    //$$ /** Before 1.20.5 an explosion has no particles or sound of its own: the client picks them by size. */
    //$$ @Inject(method = "explode(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;Lnet/minecraft/world/level/ExplosionDamageCalculator;DDDFZLnet/minecraft/world/level/Level$ExplosionInteraction;)Lnet/minecraft/world/level/Explosion;", at = @At("TAIL"))
    //$$ private void gb$latticePasses(Entity source, DamageSource damage, ExplosionDamageCalculator calc, double x, double y, double z, float r, boolean fire, Level.ExplosionInteraction interaction,
    //$$                               org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<net.minecraft.world.level.Explosion> cir) {
    //$$     Explosions.after((ServerLevel) (Object) this, source, damage, calc, x, y, z, r, fire, interaction, net.minecraft.core.particles.ParticleTypes.EXPLOSION, net.minecraft.core.particles.ParticleTypes.EXPLOSION_EMITTER,
    //$$             net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.wrapAsHolder(net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE));
    //$$ }
    //#else
    //$$ @Inject(method = "explode(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;Lnet/minecraft/world/level/ExplosionDamageCalculator;DDDFZLnet/minecraft/world/level/Level$ExplosionInteraction;Lnet/minecraft/core/particles/ParticleOptions;Lnet/minecraft/core/particles/ParticleOptions;Lnet/minecraft/core/Holder;)Lnet/minecraft/world/level/Explosion;",
    //$$         at = @At("TAIL"))
    //$$ private void gb$latticePasses(Entity source, DamageSource damage, ExplosionDamageCalculator calc, double x, double y, double z, float r,
    //$$                               boolean fire, Level.ExplosionInteraction interaction, ParticleOptions small, ParticleOptions large,
    //$$                               Holder<SoundEvent> sound, org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<net.minecraft.world.level.Explosion> cir) {
    //$$     Explosions.after((ServerLevel) (Object) this, source, damage, calc, x, y, z, r, fire, interaction, small, large, sound);
    //$$ }
    //#endif
}
