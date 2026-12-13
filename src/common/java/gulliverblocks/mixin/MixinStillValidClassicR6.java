//#if MC < 1.20.5
//$$ package gulliverblocks.mixin;
//$$
//$$ import gulliverblocks.hands.Hands;
//$$ import net.minecraft.world.Container;
//$$ import net.minecraft.world.entity.player.Player;
//$$ import net.minecraft.world.level.Level;
//$$ import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
//$$ import net.minecraft.world.level.block.entity.BlockEntity;
//$$ import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
//$$ import net.minecraft.world.level.block.entity.ChiseledBookShelfBlockEntity;
//$$ import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
//$$ import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Redirect;
//$$
//$$ /**
//$$  * {@code MixinContainerStillValidR6} before 1.20.5: 1.20.1's Forge ships a Mixin that can't inject into an interface, so the
//$$  * block entities' own calls of {@code Container.stillValidBlockEntity} are asked instead (D474).
//$$  */
//$$ @Mixin(value = {AbstractFurnaceBlockEntity.class, BrewingStandBlockEntity.class, ChiseledBookShelfBlockEntity.class,
//$$         JukeboxBlockEntity.class, RandomizableContainerBlockEntity.class}, targets = "net.minecraft.world.level.block.entity.LecternBlockEntity$1")
//$$ public abstract class MixinStillValidClassicR6 {
//$$     @Redirect(method = "stillValid", at = @At(value = "INVOKE",
//$$             target = "Lnet/minecraft/world/Container;stillValidBlockEntity(Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/entity/player/Player;)Z"))
//$$     private boolean gb$r6LatticeRange(BlockEntity be, Player player) {
//$$         Level level = be.getLevel();
//$$         Boolean in = level == null ? null : Hands.menuInRange(player, level, be.getBlockPos(), 4.0F);
//$$         return in == null ? Container.stillValidBlockEntity(be, player) : in && level.getBlockEntity(be.getBlockPos()) == be;
//$$     }
//$$ }
//#endif
