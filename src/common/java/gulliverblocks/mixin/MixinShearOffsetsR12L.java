package gulliverblocks.mixin;

import gulliverblocks.matter.DropVelocity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
//#if MC >= 1.21.2
import net.minecraft.world.entity.animal.golem.CopperGolem;
//#else
//$$
//#endif
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Shearing at the animal's size (round 12, D436): vanilla drops a sheep's wool 1 block above its feet and a copper
 * golem's flower 1.5 above, fixed offsets, so a 1/8 sheep's wool appeared 8 of its heights up; they count in the
 * body's units. The wool's sideways spread, which vanilla adds after the wool entered the world, is scaled with it.
 */
//#if MC >= 1.21.2
@Mixin({Sheep.class, CopperGolem.class})
public abstract class MixinShearOffsetsR12L {
    @Inject(method = "shear(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/sounds/SoundSource;Lnet/minecraft/world/item/ItemStack;)V", at = @At("HEAD"))
    private void gb$r12lShearBegin(ServerLevel level, SoundSource source, ItemStack tool, CallbackInfo ci) {
        DropVelocity.begin((Entity) (Object) this, true);
    }

    @Inject(method = "shear(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/sounds/SoundSource;Lnet/minecraft/world/item/ItemStack;)V", at = @At("RETURN"))
    private void gb$r12lShearEnd(ServerLevel level, SoundSource source, ItemStack tool, CallbackInfo ci) {
        DropVelocity.end();
    }
}
//#else
//$$ // before 1.21.2 shearing takes the sound source alone; copper golems came in 1.21.9
//$$ @Mixin(Sheep.class)
//$$ public abstract class MixinShearOffsetsR12L {
//$$     @Inject(method = "shear(Lnet/minecraft/sounds/SoundSource;)V", at = @At("HEAD"))
//$$     private void gb$r12lShearBegin(SoundSource source, CallbackInfo ci) {
//$$         DropVelocity.begin((Entity) (Object) this, true);
//$$     }
//$$
//$$     @Inject(method = "shear(Lnet/minecraft/sounds/SoundSource;)V", at = @At("RETURN"))
//$$     private void gb$r12lShearEnd(SoundSource source, CallbackInfo ci) {
//$$         DropVelocity.end();
//$$     }
//$$ }
//#endif
