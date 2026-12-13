//#if MC < 1.20.5
//$$ package gulliverblocks.mixin;
//$$
//$$ import gulliverblocks.hands.Beds;
//$$ import gulliverblocks.lattice.LatticeLevel;
//$$ import gulliverblocks.version.classic.DimensionTransition;
//$$ import net.minecraft.server.level.ServerLevel;
//$$ import net.minecraft.server.level.ServerPlayer;
//$$ import net.minecraft.server.players.PlayerList;
//$$ import net.minecraft.world.phys.Vec3;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.Unique;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.ModifyArg;
//$$ import org.spongepowered.asm.mixin.injection.ModifyVariable;
//$$ import org.spongepowered.asm.mixin.injection.Redirect;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//$$
//$$ /**
//$$  * A respawn point in a lattice level is the mapped place in its world (9.5) before 1.21, where the player list respawns a
//$$  * player itself (D475): the new player is made in the world, stands at the mapped place, and everything after the bed or
//$$  * anchor was read runs on the world.
//$$  */
//$$ @Mixin(PlayerList.class)
//$$ public abstract class MixinPlayerListRespawnClassic {
//$$     /** The lattice level of the respawn point at hand (the server thread respawns one player at a time). */
//$$     @Unique
//$$     private static LatticeLevel gb$respawnLattice;
//$$
//$$     @Inject(method = "respawn", at = @At("HEAD"))
//$$     private void gb$p4bNoLattice(ServerPlayer player, boolean keepEverything, CallbackInfoReturnable<ServerPlayer> cir) {
//$$         gb$respawnLattice = null;
//$$     }
//$$
//$$     @ModifyArg(method = "respawn", at = @At(value = "INVOKE",
//$$             target = "Lnet/minecraft/server/level/ServerPlayer;<init>(Lnet/minecraft/server/MinecraftServer;Lnet/minecraft/server/level/ServerLevel;Lcom/mojang/authlib/GameProfile;)V"), index = 1)
//$$     private ServerLevel gb$p4bWorldPlayer(ServerLevel level) {
//$$         if (!(level instanceof LatticeLevel l)) return level;
//$$         gb$respawnLattice = l;
//$$         return l.parent();
//$$     }
//$$
//$$     @Redirect(method = "respawn", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;moveTo(DDDFF)V"))
//$$     private void gb$p4bMapped(ServerPlayer player, double x, double y, double z, float yRot, float xRot) {
//$$         LatticeLevel l = gb$respawnLattice;
//$$         Vec3 at = new Vec3(x, y, z);
//$$         if (l != null) at = Beds.respawn(player, new DimensionTransition(l, at, Vec3.ZERO, yRot, xRot, DimensionTransition.DO_NOTHING)).pos();
//$$         player.moveTo(at.x, at.y, at.z, yRot, xRot);
//$$     }
//$$
//$$     /** From the free-space check on, "the level" is the world. */
//$$     @ModifyVariable(method = "respawn", at = @At(value = "LOAD", ordinal = 3), ordinal = 1)
//$$     private ServerLevel gb$p4bWorld(ServerLevel level) {
//$$         return level instanceof LatticeLevel l ? l.parent() : level;
//$$     }
//$$ }
//#endif
