package gulliverblocks.mixin.projectile;

import gulliverblocks.projectile.ScaledEffects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ExplosionParticleInfo;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The particles of a scaled explosion and of a scaled potion's splash are sent at their size (round 7, D379): vanilla's
 * packets inside a payload that names the lattice.
 */
@Mixin(ServerLevel.class)
public abstract class MixinServerLevelScaledEffectsR7E {
    private static final String EXPLODE = "explode(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;Lnet/minecraft/world/level/ExplosionDamageCalculator;DDDFZLnet/minecraft/world/level/Level$ExplosionInteraction;Lnet/minecraft/core/particles/ParticleOptions;Lnet/minecraft/core/particles/ParticleOptions;Lnet/minecraft/util/random/WeightedList;Lnet/minecraft/core/Holder;)V";

    @Inject(method = EXPLODE, at = @At("HEAD"))
    private void gb$r7eBlastBegin(Entity source, DamageSource damage, ExplosionDamageCalculator calc, double x, double y, double z, float r,
                                  boolean fire, Level.ExplosionInteraction interaction, ParticleOptions small, ParticleOptions large,
                                  WeightedList<ExplosionParticleInfo> particles, Holder<SoundEvent> sound, CallbackInfo ci) {
        ScaledEffects.beginExplosion((ServerLevel) (Object) this, source, r, small, large, interaction);
    }

    @Inject(method = EXPLODE, at = @At("RETURN"))
    private void gb$r7eBlastEnd(Entity source, DamageSource damage, ExplosionDamageCalculator calc, double x, double y, double z, float r,
                                boolean fire, Level.ExplosionInteraction interaction, ParticleOptions small, ParticleOptions large,
                                WeightedList<ExplosionParticleInfo> particles, Holder<SoundEvent> sound, CallbackInfo ci) {
        ScaledEffects.endExplosion();
    }

    @Redirect(method = EXPLODE, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;send(Lnet/minecraft/network/protocol/Packet;)V"))
    private void gb$r7eBlastPacket(ServerGamePacketListenerImpl connection, Packet<?> packet) {
        ScaledEffects.sendExplosion(connection, packet);
    }

    @Inject(method = "levelEvent(Lnet/minecraft/world/entity/Entity;ILnet/minecraft/core/BlockPos;I)V", at = @At("HEAD"), cancellable = true)
    private void gb$r7eSplashEvent(Entity source, int type, BlockPos pos, int data, CallbackInfo ci) {
        if (ScaledEffects.levelEvent((ServerLevel) (Object) this, source, type, pos, data)) ci.cancel();
    }
}
