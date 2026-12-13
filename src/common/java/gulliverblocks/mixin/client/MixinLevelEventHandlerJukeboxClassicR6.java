//#if MC < 1.20.5
//$$ package gulliverblocks.mixin.client;
//$$
//$$ import gulliverblocks.client.ClientLatticeLevel;
//$$ import net.minecraft.client.multiplayer.ClientLevel;
//$$ import net.minecraft.client.renderer.LevelRenderer;
//$$ import net.minecraft.client.resources.sounds.SimpleSoundInstance;
//$$ import net.minecraft.sounds.SoundEvent;
//$$ import net.minecraft.world.phys.Vec3;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.Shadow;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Redirect;
//$$
//$$ /** {@code MixinLevelEventHandlerJukeboxR6} before 1.20.5, where the level renderer plays the disc's sound. */
//$$ @Mixin(LevelRenderer.class)
//$$ public abstract class MixinLevelEventHandlerJukeboxClassicR6 {
//$$     @Shadow
//$$     private ClientLevel level;
//$$
    //#if FORGE
//$$     // loader patch: Forge's overload with the disc (vanilla's only delegates to it)
//$$     @Redirect(method = "playStreamingMusic(Lnet/minecraft/sounds/SoundEvent;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/item/RecordItem;)V", remap = false, at = @At(value = "INVOKE", remap = true,
    //#else
//$$     @Redirect(method = "playStreamingMusic", at = @At(value = "INVOKE",
    //#endif
//$$             target = "Lnet/minecraft/client/resources/sounds/SimpleSoundInstance;forRecord(Lnet/minecraft/sounds/SoundEvent;Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/client/resources/sounds/SimpleSoundInstance;"))
//$$     private SimpleSoundInstance gb$r6LatticeJukebox(SoundEvent sound, Vec3 pos) {
//$$         if (this.level instanceof ClientLatticeLevel l) return l.jukeboxSong(sound, pos);
//$$         return SimpleSoundInstance.forRecord(sound, pos);
//$$     }
//$$ }
//#endif
