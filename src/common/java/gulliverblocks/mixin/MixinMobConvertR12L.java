package gulliverblocks.mixin;

import gulliverblocks.api.Bodies;
//#if MC >= 1.21.2
import net.minecraft.world.entity.ConversionParams;
//#else
//$$
//#endif
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A converted mob (a cured zombie villager, a slime's split, a tadpole grown up, a sheared mooshroom) is the same
 * creature: vanilla keeps its tags (its home lattice), Gulliver its size; a self-test size is kept here, as Gulliver
 * keeps its own (round 12; only self-tests give bodies sizes without Gulliver, D71).
 */
@Mixin(Mob.class)
public abstract class MixinMobConvertR12L {
    //#if MC >= 1.21.2
    @Inject(method = "convertTo(Lnet/minecraft/world/entity/EntityType;Lnet/minecraft/world/entity/ConversionParams;Lnet/minecraft/world/entity/EntitySpawnReason;Lnet/minecraft/world/entity/ConversionParams$AfterConversion;)Lnet/minecraft/world/entity/Mob;",
            at = @At("RETURN"))
    private <T extends Mob> void gb$r12lKeepTestSize(EntityType<T> type, ConversionParams params, EntitySpawnReason reason,
                                                     ConversionParams.AfterConversion<T> after, CallbackInfoReturnable<T> cir) {
    //#else
    //$$ // before 1.21.2 a conversion takes only whether the equipment goes along
    //$$ @Inject(method = "convertTo(Lnet/minecraft/world/entity/EntityType;Z)Lnet/minecraft/world/entity/Mob;", at = @At("RETURN"))
    //$$ private <T extends Mob> void gb$r12lKeepTestSize(EntityType<T> type, boolean equipment, CallbackInfoReturnable<T> cir) {
    //#endif
        //#if MC < 1.21.2
        //$$ // before 1.21.2 a conversion keeps no tags: Lilliput's home tag goes along, as the newer conversions keep it (D459)
        //$$ gulliverblocks.version.Lineage.keepHome((Mob) (Object) this, cir.getReturnValue());
        //#endif
        Double size = Bodies.testSize((Mob) (Object) this);
        T to = cir.getReturnValue();
        if (size == null || to == null || Bodies.testSize(to) != null) return;
        Bodies.setTestSize(to, size);
        to.refreshDimensions();
    }
}
