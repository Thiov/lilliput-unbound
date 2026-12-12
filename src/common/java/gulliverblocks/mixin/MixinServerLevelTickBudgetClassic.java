//#if MC < 1.21.2
//$$ package gulliverblocks.mixin;
//$$
//$$ import gulliverblocks.debug.SelfTest;
//$$ import net.minecraft.server.level.ServerLevel;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.Constant;
//$$ import org.spongepowered.asm.mixin.injection.ModifyConstant;
//$$
//$$ /**
//$$  * Self-test runs only, before 1.21.2 (D457): the scheduled ticks that are due all run in their tick. The self-test
//$$  * forces dozens of freshly generated areas at once, and 1.21.1's generation leaves half a million leaf, sand and
//$$  * gravel ticks due within a few ticks; under the per-tick budget of 65536 a comparator or repeater placed then waited
//$$  * ten ticks and more behind them, and the stations that read it a few ticks later failed.
//$$  */
//$$ @Mixin(ServerLevel.class)
//$$ public abstract class MixinServerLevelTickBudgetClassic {
//$$     @ModifyConstant(method = "tick", constant = @Constant(intValue = 65536))
//$$     private int gb$selfTestTickBudget(int budget) {
//$$         return SelfTest.ENABLED ? Integer.MAX_VALUE : budget;
//$$     }
//$$ }
//#endif
