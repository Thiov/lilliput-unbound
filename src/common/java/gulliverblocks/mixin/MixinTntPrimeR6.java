package gulliverblocks.mixin;

import gulliverblocks.lattice.LatticeLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.TntBlock;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Scaled TNT hisses where it was primed (D327): vanilla plays the fuse at the primed entity's position, which
 * a lattice level has already exported to the world, so the lattice mapped a world position a second time.
 */
@Mixin(TntBlock.class)
public abstract class MixinTntPrimeR6 {
    //#if MC >= 26.3
    @Redirect(method = "prime(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;)Z",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/level/Level;playSound(Lnet/minecraft/world/entity/Entity;DDDLnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FF)V"))
    private static void gb$r6FuseAtBlock(Level level, @Nullable Entity except, double x, double y, double z, SoundEvent sound, SoundSource source,
                                         float volume, float pitch, Level primed, BlockPos pos, @Nullable LivingEntity by, ItemStack with) {
    //#elif MC >= 1.21.2
    //$$ @Redirect(method = "prime(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/LivingEntity;)Z",
    //$$         at = @At(value = "INVOKE",
    //$$                 target = "Lnet/minecraft/world/level/Level;playSound(Lnet/minecraft/world/entity/Entity;DDDLnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FF)V"))
    //$$ private static void gb$r6FuseAtBlock(Level level, @Nullable Entity except, double x, double y, double z, SoundEvent sound, SoundSource source,
    //$$                                      float volume, float pitch, Level primed, BlockPos pos, @Nullable LivingEntity by) {
    //#else
    //$$ // before 1.21.2 the priming is TntBlock.explode(level, pos, by), and the sound's "except" is a player
    //$$ @Redirect(method = "explode(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/LivingEntity;)V",
    //$$         at = @At(value = "INVOKE",
    //$$                 target = "Lnet/minecraft/world/level/Level;playSound(Lnet/minecraft/world/entity/player/Player;DDDLnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FF)V"))
    //$$ private static void gb$r6FuseAtBlock(Level level, net.minecraft.world.entity.player.@Nullable Player except, double x, double y, double z,
    //$$                                      SoundEvent sound, SoundSource source, float volume, float pitch, Level primed, BlockPos pos,
    //$$                                      @Nullable LivingEntity by) {
    //#endif
        if (level instanceof LatticeLevel) level.playSound(except, pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, sound, source, volume, pitch);
        else level.playSound(except, x, y, z, sound, source, volume, pitch);
    }
}
