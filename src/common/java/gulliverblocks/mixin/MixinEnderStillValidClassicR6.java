//#if MC < 1.20.5
//$$ package gulliverblocks.mixin;
//$$
//$$ import gulliverblocks.hands.Hands;
//$$ import net.minecraft.world.Container;
//$$ import net.minecraft.world.entity.player.Player;
//$$ import net.minecraft.world.level.Level;
//$$ import net.minecraft.world.level.block.entity.BlockEntity;
//$$ import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Redirect;
//$$
//$$ /** {@code MixinStillValidClassicR6} for the ender chest, whose check is its own method and not a container's (D474). */
//$$ @Mixin(EnderChestBlockEntity.class)
//$$ public abstract class MixinEnderStillValidClassicR6 {
//$$     @Redirect(method = "stillValid", at = @At(value = "INVOKE",
//$$             target = "Lnet/minecraft/world/Container;stillValidBlockEntity(Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/entity/player/Player;)Z"))
//$$     private boolean gb$r6LatticeRange(BlockEntity be, Player player) {
//$$         Level level = be.getLevel();
//$$         Boolean in = level == null ? null : Hands.menuInRange(player, level, be.getBlockPos(), 4.0F);
//$$         return in == null ? Container.stillValidBlockEntity(be, player) : in && level.getBlockEntity(be.getBlockPos()) == be;
//$$     }
//$$ }
//#endif
