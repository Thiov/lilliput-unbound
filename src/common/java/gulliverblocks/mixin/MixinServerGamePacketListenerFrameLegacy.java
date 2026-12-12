//#if MC < 26.3
//$$ package gulliverblocks.mixin;
//$$
//$$ import gulliverblocks.frame.ScaleFrame;
//$$ import gulliverblocks.lattice.LatticeLevel;
//$$ import net.minecraft.core.BlockPos;
//$$ import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
//$$ import net.minecraft.server.level.ServerChunkCache;
//$$ import net.minecraft.server.level.ServerPlayer;
//$$ import net.minecraft.server.network.ServerGamePacketListenerImpl;
//$$ import net.minecraft.util.Mth;
//$$ import net.minecraft.world.entity.Entity;
//$$ import net.minecraft.world.phys.AABB;
//$$ import net.minecraft.world.phys.Vec3;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.Shadow;
//$$ import org.spongepowered.asm.mixin.Unique;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.Redirect;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//$$
//$$ /**
//$$  * MixinServerGamePacketListenerFrame for Minecraft before 26.3 (D410): a player's position change is not a method
//$$  * of its own there but the tail of {@code handleMovePlayer}. So the whole packet runs once more inside the
//$$  * player's Scale Frame, with the requested position and the listener's good positions in frame units, exactly
//$$  * when 26.3 would call {@code handlePlayerPositionChange}: a valid packet, the game not won, the client loaded,
//$$  * no teleport awaited, not riding. What runs before (validity, the awaited teleport) reads the same values in
//$$  * the frame. Teleports back, chunk tracking and movement statistics are handled as in 26.3.
//$$  */
//$$ @Mixin(ServerGamePacketListenerImpl.class)
//$$ public abstract class MixinServerGamePacketListenerFrameLegacy {
//$$     @Shadow
//$$     public ServerPlayer player;
//$$     @Shadow
//$$     private double firstGoodX;
//$$     @Shadow
//$$     private double firstGoodY;
//$$     @Shadow
//$$     private double firstGoodZ;
//$$     @Shadow
//$$     private double lastGoodX;
//$$     @Shadow
//$$     private double lastGoodY;
//$$     @Shadow
//$$     private double lastGoodZ;
//$$     @Shadow
//$$     private Vec3 awaitingPositionFromClient;
//$$     @Unique
//$$     private boolean gb$p3bInFrameMove;
//$$
//$$     @Shadow
//$$     public abstract void handleMovePlayer(ServerboundMovePlayerPacket packet);
//$$
//#if MC >= 1.21.11
//$$     @Shadow
//$$     public abstract boolean hasClientLoaded();
//#endif
//$$
//$$     @Shadow
//$$     public abstract void teleport(double x, double y, double z, float yRot, float xRot);
//$$
//$$     @Inject(method = "handleMovePlayer", at = @At("HEAD"), cancellable = true)
//$$     private void gb$p3bMoveInFrame(ServerboundMovePlayerPacket packet, CallbackInfo ci) {
//$$         if (gb$p3bInFrameMove) return;
//$$         ServerPlayer p = this.player;
//$$         // off the server thread vanilla re-schedules the packet: it comes back here
//$$         if (!p.level().getServer().isSameThread()) return;
//$$         double x = packet.getX(p.getX()), y = packet.getY(p.getY()), z = packet.getZ(p.getZ());
//$$         if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) return;
//#if MC >= 1.21.2
//$$         if (p.wonGame || !hasClientLoaded() || awaitingPositionFromClient != null || p.isPassenger()) return;
//#else
//$$         // (no "client loaded" before 1.21.4)
//$$         if (p.wonGame || awaitingPositionFromClient != null || p.isPassenger()) return;
//#endif
//$$         if (ScaleFrame.activeFrame(p) != null || !ScaleFrame.enter(p)) return;
//$$         // the clamps of vanilla, applied to the world values the client sent
//$$         Vec3 wTarget = new Vec3(Mth.clamp(x, -3.0E7D, 3.0E7D), Mth.clamp(y, -2.0E7D, 2.0E7D), Mth.clamp(z, -3.0E7D, 3.0E7D));
//$$         Vec3 wFirst = new Vec3(firstGoodX, firstGoodY, firstGoodZ), wLast = new Vec3(lastGoodX, lastGoodY, lastGoodZ);
//$$         Vec3 wStart = ScaleFrame.worldOf(p, p.position());
//$$         LatticeLevel level = ScaleFrame.state(p).frameLevel();
//$$         Vec3 fTarget, fLast = wLast, fNow, fLastNow;
//$$         gb$p3bInFrameMove = true;
//$$         try {
//$$             // the start (a rejected move goes back to it) and the target (an accepted move ends on it) map exactly
//$$             ScaleFrame.alias(p, p.position(), wStart);
//$$             fTarget = ScaleFrame.frameOf(p, wTarget);
//$$             ScaleFrame.alias(p, fTarget, wTarget);
//$$             Vec3 fFirst = ScaleFrame.frameOf(p, wFirst);
//$$             fLast = ScaleFrame.frameOf(p, wLast);
//$$             firstGoodX = fFirst.x;
//$$             firstGoodY = fFirst.y;
//$$             firstGoodZ = fFirst.z;
//$$             lastGoodX = fLast.x;
//$$             lastGoodY = fLast.y;
//$$             lastGoodZ = fLast.z;
//$$             float yRot = packet.getYRot(p.getYRot()), xRot = packet.getXRot(p.getXRot());
//#if MC >= 1.21.2
//$$             handleMovePlayer(new ServerboundMovePlayerPacket.PosRot(fTarget.x, fTarget.y, fTarget.z, yRot, xRot, packet.isOnGround(),
//$$                     packet.horizontalCollision()));
//#else
//$$             handleMovePlayer(new ServerboundMovePlayerPacket.PosRot(fTarget.x, fTarget.y, fTarget.z, yRot, xRot, packet.isOnGround()));
//#endif
//$$         } finally {
//$$             gb$p3bInFrameMove = false;
//$$             fLastNow = new Vec3(lastGoodX, lastGoodY, lastGoodZ);
//$$             fNow = p.position();
//$$             // the frame is gone only if the player was removed or died in a teleport back: then by the plain mapping
//$$             boolean framed = ScaleFrame.activeFrame(p) != null;
//$$             Vec3 wLastNow = fLastNow.equals(fLast) ? wLast : framed ? ScaleFrame.worldOf(p, fLastNow) : ScaleFrame.toWorld(level, fLastNow);
//$$             ScaleFrame.exit(p);
//$$             ScaleFrame.clearAliases(p);
//$$             firstGoodX = wFirst.x;
//$$             firstGoodY = wFirst.y;
//$$             firstGoodZ = wFirst.z;
//$$             if (framed && fLastNow.equals(fNow)) wLastNow = p.position();
//$$             lastGoodX = wLastNow.x;
//$$             lastGoodY = wLastNow.y;
//$$             lastGoodZ = wLastNow.z;
//$$         }
//$$         ci.cancel();
//$$     }
//$$
//$$     /**
//$$      * Chunk tracking follows the world position: after the frame for a
//$$      * framed player. A player that is not in its level's entity sections (a
//$$      * connectionless self-test player) has no chunk tracking to move.
//$$      */
//$$     @Redirect(method = "handleMovePlayer", at = @At(value = "INVOKE",
//$$             target = "Lnet/minecraft/server/level/ServerChunkCache;move(Lnet/minecraft/server/level/ServerPlayer;)V"))
//$$     private void gb$p3bTrackAfterFrame(ServerChunkCache cache, ServerPlayer p) {
//$$         if (!ScaleFrame.inWorld(p)) return;
//$$         if (ScaleFrame.activeFrame(p) == null) cache.move(p);
//#if MC >= 1.21.2
//$$         else ScaleFrame.afterFrame(p, () -> p.level().getChunkSource().move(p));
//#else
//$$         else ScaleFrame.afterFrame(p, () -> p.serverLevel().getChunkSource().move(p));
//#endif
//$$     }
//$$
//$$     /** A teleport back tells the client world coordinates and sets the world position: outside the frame. */
//$$     @Redirect(method = "handleMovePlayer", at = @At(value = "INVOKE",
//$$             target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;teleport(DDDFF)V"))
//$$     private void gb$p3bTeleportOutside(ServerGamePacketListenerImpl self, double x, double y, double z, float yRot, float xRot) {
//$$         ServerPlayer p = this.player;
//$$         if (ScaleFrame.activeFrame(p) == null) {
//$$             teleport(x, y, z, yRot, xRot);
//$$             return;
//$$         }
//$$         Vec3 w = ScaleFrame.worldOf(p, new Vec3(x, y, z));
//$$         ScaleFrame.outside(p, () -> teleport(w.x, w.y, w.z, yRot, xRot));
//$$     }
//$$
//$$     /** Statistics count world distance (Appendix A); which statistic it is (swimming, climbing, walking) is the frame's state. */
//$$     @Redirect(method = "handleMovePlayer", at = @At(value = "INVOKE",
//$$             target = "Lnet/minecraft/server/level/ServerPlayer;checkMovementStatistics(DDD)V"))
//$$     private void gb$p3bWorldStatistics(ServerPlayer p, double dx, double dy, double dz) {
//$$         ScaleFrame.State s = ScaleFrame.activeFrame(p);
//$$         int k = s == null ? 0 : s.lattice();
//$$         p.checkMovementStatistics(Math.scalb(dx, k), Math.scalb(dy, k), Math.scalb(dz, k));
//$$     }
//$$
//$$     /** "No blocks around" (the floating check) for a framed body reads the frame's view (see the 26.3 mixin). */
//$$     @Inject(method = "noBlocksAround", at = @At("HEAD"), cancellable = true)
//$$     private void gb$p3bBlocksAroundInView(Entity entity, CallbackInfoReturnable<Boolean> cir) {
//$$         if (ScaleFrame.activeFrame(entity) == null || !(entity.level() instanceof LatticeLevel l)) return;
//$$         AABB box = entity.getBoundingBox().inflate(0.0625D).expandTowards(0.0D, -0.55D, 0.0D);
//$$         for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(box.getMinPosition()), BlockPos.containing(box.getMaxPosition()))) {
//$$             if (!l.viewState(pos).isAir()) {
//$$                 cir.setReturnValue(false);
//$$                 return;
//$$             }
//$$         }
//$$         cir.setReturnValue(true);
//$$     }
//$$ }
//#endif
