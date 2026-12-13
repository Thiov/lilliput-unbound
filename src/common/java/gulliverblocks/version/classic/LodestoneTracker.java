//#if MC < 1.20.5
//$$ package gulliverblocks.version.classic;
//$$
//$$ import net.minecraft.core.GlobalPos;
//$$ import net.minecraft.server.level.ServerLevel;
//$$ import net.minecraft.world.item.CompassItem;
//$$ import net.minecraft.world.item.ItemStack;
//$$
//$$ import java.util.Optional;
//$$
//$$ /** A lodestone compass's target before 1.20.5 (its tags; the compass checks them in its inventory tick). */
//$$ public record LodestoneTracker(ItemStack stack, Optional<GlobalPos> target) {
//$$     public LodestoneTracker tick(ServerLevel level) {
//$$         ItemStack held = stack.copy();
//$$         if (held.getItem() instanceof CompassItem c) c.inventoryTick(held, level, new net.minecraft.world.entity.decoration.ArmorStand(level, 0.0D, 0.0D, 0.0D), 0, false);
//$$         LodestoneTracker after = DataComponents.LODESTONE_TRACKER.get(held);
//$$         return after == null ? new LodestoneTracker(held, Optional.empty()) : after;
//$$     }
//$$ }
//#endif
