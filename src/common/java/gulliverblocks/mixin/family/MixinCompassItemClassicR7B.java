//#if MC < 1.20.5
//$$ package gulliverblocks.mixin.family;
//$$
//$$ import gulliverblocks.family.Targets;
//$$ import net.minecraft.core.BlockPos;
//$$ import net.minecraft.resources.ResourceKey;
//$$ import net.minecraft.server.level.ServerLevel;
//$$ import net.minecraft.world.entity.Entity;
//$$ import net.minecraft.world.entity.ai.village.poi.PoiManager;
//$$ import net.minecraft.world.entity.ai.village.poi.PoiType;
//$$ import net.minecraft.world.item.CompassItem;
//$$ import net.minecraft.world.item.ItemStack;
//$$ import net.minecraft.world.level.Level;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Redirect;
//$$
//$$ /** {@code MixinLodestoneTrackerR7B} before 1.20.5: the compass checks its lodestone in its own inventory tick (D369). */
//$$ @Mixin(CompassItem.class)
//$$ public abstract class MixinCompassItemClassicR7B {
//$$     @Redirect(method = "inventoryTick", at = @At(value = "INVOKE",
//$$             target = "Lnet/minecraft/world/entity/ai/village/poi/PoiManager;existsAtPosition(Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/core/BlockPos;)Z"))
//$$     private boolean gb$r7bLodestoneThere(PoiManager poi, ResourceKey<PoiType> type, BlockPos pos, ItemStack stack, Level level, Entity holder, int slot, boolean selected) {
//$$         return poi.existsAtPosition(type, pos) || level instanceof ServerLevel server && Targets.scaledLodestone(server, pos);
//$$     }
//$$ }
//#endif
