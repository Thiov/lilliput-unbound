//#if MC < 1.21.11
//$$ package gulliverblocks.version;
//$$
//$$ import net.minecraft.core.BlockPos;
//$$ import net.minecraft.server.level.ServerLevel;
//$$ import net.minecraft.world.level.GameRules;
//$$
//$$ /** 1.21.11's {@code ServerLevel.canSpreadFireAround} before 1.21.11: fire ticks wherever the game rule lets it (D420). */
//$$ public final class Fire {
//$$     private Fire() {}
//$$
//$$     public static boolean canSpread(ServerLevel level, BlockPos pos) {
//$$         return level.getGameRules().getBoolean(GameRules.RULE_DOFIRETICK);
//$$     }
//$$ }
//#endif
