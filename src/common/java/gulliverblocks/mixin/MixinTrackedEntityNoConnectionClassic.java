//#if MC < 1.20.5
//$$ package gulliverblocks.mixin;
//$$
//$$ import net.minecraft.server.level.ServerPlayer;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//$$
//$$ /**
//$$  * A player without a connection watches nothing: the newer versions ask its chunk view, which is empty then; before 1.20.5
//$$  * only its distance counts, and the self-test's players have no connection (D479).
//$$  */
//$$ @Mixin(targets = "net.minecraft.server.level.ChunkMap$TrackedEntity")
//$$ public abstract class MixinTrackedEntityNoConnectionClassic {
//$$     @Inject(method = "updatePlayer", at = @At("HEAD"), cancellable = true)
//$$     private void gb$noConnection(ServerPlayer player, CallbackInfo ci) {
//$$         if (player.connection == null) ci.cancel();
//$$     }
//$$ }
//#endif
