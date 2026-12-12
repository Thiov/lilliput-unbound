package gulliverblocks.mixin.item;

import gulliverblocks.api.ItemScale;
import gulliverblocks.life.Breeding;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

/** A spawn egg used on a mob makes a baby of the egg's lattice: the egg is its matter (round 12, D434; D340). */
@Mixin(SpawnEggItem.class)
public abstract class MixinSpawnEggOffspringR12L {
    //#if MC >= 26.1
    @Inject(method = "spawnOffspringFromSpawnEgg", at = @At("HEAD"))
    private static void gb$r12lEggBegin(Player player, Mob parent, EntityType<? extends Mob> type, ServerLevel level, Vec3 pos, ItemStack egg,
                                        CallbackInfoReturnable<Optional<Mob>> cir) {
        Breeding.begin(ItemScale.of(egg));
    }

    @Inject(method = "spawnOffspringFromSpawnEgg", at = @At("RETURN"))
    private static void gb$r12lEggEnd(Player player, Mob parent, EntityType<? extends Mob> type, ServerLevel level, Vec3 pos, ItemStack egg,
                                      CallbackInfoReturnable<Optional<Mob>> cir) {
        Breeding.end();
    }
    //#else
    //$$ @Inject(method = "spawnOffspringFromSpawnEgg", at = @At("HEAD"))
    //$$ private void gb$r12lEggBegin(Player player, Mob parent, EntityType<? extends Mob> type, ServerLevel level, Vec3 pos, ItemStack egg,
    //$$                              CallbackInfoReturnable<Optional<Mob>> cir) {
    //$$     Breeding.begin(ItemScale.of(egg));
    //$$ }
    //$$
    //$$ @Inject(method = "spawnOffspringFromSpawnEgg", at = @At("RETURN"))
    //$$ private void gb$r12lEggEnd(Player player, Mob parent, EntityType<? extends Mob> type, ServerLevel level, Vec3 pos, ItemStack egg,
    //$$                            CallbackInfoReturnable<Optional<Mob>> cir) {
    //$$     Breeding.end();
    //$$ }
    //#endif
}
