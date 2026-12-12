package gulliverblocks.mixin;

import gulliverblocks.matter.EntityItems;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * A mob whose size is a lattice size drops loot of that lattice (DESIGN 11.4, 16.2; D341): a 1/8 cow's beef and
 * leather are 1/8 items, counts as rolled (the same matter as Gulliver's "fewer items", which is switched off for the
 * roll). Death loot and the other tables a mob rolls for itself (shearing, brushing, gifts). Equipment and what a mob
 * picked up keep their own scale.
 */
@Mixin(LivingEntity.class)
public abstract class MixinLivingEntityLootR6E {
    //#if MC >= 1.21.2
    @ModifyArg(method = "dropFromLootTable(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;ZLnet/minecraft/resources/ResourceKey;Ljava/util/function/Consumer;)V",
    //#else
    //$$ @ModifyArg(method = "dropFromLootTable(Lnet/minecraft/world/damagesource/DamageSource;Z)V",
    //#endif
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/level/storage/loot/LootTable;getRandomItems(Lnet/minecraft/world/level/storage/loot/LootParams;JLjava/util/function/Consumer;)V"),
            index = 2)
    private Consumer<ItemStack> gb$r6eDeathLoot(Consumer<ItemStack> drops) {
        int k = EntityItems.lootLattice((LivingEntity) (Object) this);
        return k == 0 ? drops : stack -> drops.accept(EntityItems.loot(k, stack));
    }

    //#if MC >= 1.21.2
    @ModifyVariable(method = "dropFromLootTable(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/resources/ResourceKey;Ljava/util/function/Function;Ljava/util/function/BiConsumer;)Z",
            at = @At("HEAD"), argsOnly = true)
    private BiConsumer<ServerLevel, ItemStack> gb$r6eOwnLoot(BiConsumer<ServerLevel, ItemStack> drops) {
        int k = EntityItems.lootLattice((LivingEntity) (Object) this);
        return k == 0 ? drops : (level, stack) -> drops.accept(level, EntityItems.loot(k, stack));
    }
    //#else
    //$$ // (a body's own drops, shearing and gifts, have no loot table call before 1.21.2: MixinEntityOwnLootClassicR6E)
    //#endif
}
