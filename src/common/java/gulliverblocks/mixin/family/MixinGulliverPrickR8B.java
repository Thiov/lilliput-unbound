package gulliverblocks.mixin.family;

import gulliverblocks.family.Contact;
import net.minecraft.world.damagesource.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Gulliver #41 and scaled spines (D388): Gulliver makes a body from 4x prick-proof by its absolute size, so a 4x giant
 * ignored a 2x cactus too. For spines of another scale Lilliput's relative rule (D368) has already decided; Gulliver's
 * rule stays for spines of the body's own level. Without Gulliver this mixin has no target and does nothing.
 */
@Pseudo
@Mixin(targets = "gulliver.common.SizeScaling", remap = false)
public abstract class MixinGulliverPrickR8B {
    @Inject(method = "prickProof(Ljava/lang/Object;Lnet/minecraft/world/damagesource/DamageSource;)Z", at = @At("HEAD"), cancellable = true,
            require = 0, remap = false)
    private static void gb$r8bRelativeSpines(Object body, DamageSource source, CallbackInfoReturnable<Boolean> cir) {
        if (Contact.pricking()) cir.setReturnValue(false);
    }
}
