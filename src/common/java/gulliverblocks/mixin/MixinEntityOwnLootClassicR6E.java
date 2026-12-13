//#if MC < 1.21.2
//$$ package gulliverblocks.mixin;
//$$
//$$ import gulliverblocks.matter.EntityItems;
//$$ import net.minecraft.world.entity.Entity;
//$$ import net.minecraft.world.entity.LivingEntity;
//$$ import net.minecraft.world.item.ItemStack;
//$$ import net.minecraft.world.item.Items;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.ModifyVariable;
//$$
//$$ /**
//$$  * A scaled body's own drops (wool shorn, an egg laid, a scute shed) are of its lattice (R6 entities). The newer
//$$  * versions roll them from loot tables (MixinLivingEntityLootR6E); before 1.21.2 the body drops them straight through
//$$  * spawnAtLocation, so they are stamped there (D448). Leads keep their own rule (MixinEntityLeadDropR7E); stamped
//$$  * stacks (death loot, gear) pass unchanged.
//$$  */
//$$ @Mixin(Entity.class)
//$$ public abstract class MixinEntityOwnLootClassicR6E {
//$$     @ModifyVariable(method = "spawnAtLocation(Lnet/minecraft/world/item/ItemStack;F)Lnet/minecraft/world/entity/item/ItemEntity;",
//$$             at = @At("HEAD"), argsOnly = true)
//$$     private ItemStack gb$r6eOwnLoot(ItemStack stack) {
//#if MC < 1.20.5
//$$         // a boat or cart drops its own item here too (MixinScaledDropsR6E on the newer versions)
//$$         if ((Object) this instanceof net.minecraft.world.entity.vehicle.Boat || (Object) this instanceof net.minecraft.world.entity.vehicle.AbstractMinecart)
//$$             return EntityItems.stamp((Entity) (Object) this, stack);
//#endif
//$$         if (!((Object) this instanceof LivingEntity body) || body.level().isClientSide() || stack.is(Items.LEAD)) return stack;
//$$         return EntityItems.loot(EntityItems.lootLattice(body), stack);
//$$     }
//$$ }
//#endif
