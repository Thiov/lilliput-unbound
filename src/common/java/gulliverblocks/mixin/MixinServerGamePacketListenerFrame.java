//#if MC >= 26.3
package gulliverblocks.mixin;

import gulliverblocks.frame.ScaleFrame;
import gulliverblocks.lattice.LatticeLevel;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A server player's own movement arrives by packet (DESIGN.md 7.3; D113).
 * The whole position change — the speed check, the server's own
 * {@code move} along the client's path with collisions and step-up, the
 * "moved wrongly" comparison, the collision check of the new place, ground
 * state and fall distance — runs in the player's Scale Frame: the
 * requested position and the listener's last good positions are converted
 * to frame units on the way in and back on the way out. A framed player is
 * therefore checked against exactly the numbers a size-1 player is checked
 * against in a world of its own blocks.
 *
 * What must not see frame values steps outside or is deferred: teleports
 * back (the client is told world coordinates), chunk tracking, the
 * force-sent support blocks; movement statistics count world distance.
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class MixinServerGamePacketListenerFrame {
    @Shadow
    public ServerPlayer player;
    @Shadow
    private double firstGoodX;
    @Shadow
    private double firstGoodY;
    @Shadow
    private double firstGoodZ;
    @Shadow
    private double lastGoodX;
    @Shadow
    private double lastGoodY;
    @Shadow
    private double lastGoodZ;

    @Shadow
    private void handlePlayerPositionChange(double requestedX, double requestedY, double requestedZ, float requestedYRot, float requestedXRot,
                                            boolean isOnGround, boolean horizontalCollision) {
    }

    @Shadow
    public abstract void teleport(double x, double y, double z, float yRot, float xRot);

    @Shadow
    private void forceSendPlayerSupportBlocks() {
    }

    @Redirect(method = {"handleMovePlayer", "handleAcceptTeleportPacket"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;handlePlayerPositionChange(DDDFFZZ)V"))
    private void gb$p3bMoveInFrame(ServerGamePacketListenerImpl self, double x, double y, double z, float yRot, float xRot,
                                   boolean onGround, boolean horizontalCollision) {
        ServerPlayer p = this.player;
        if (p.isPassenger() || ScaleFrame.activeFrame(p) != null || !ScaleFrame.enter(p)) {
            handlePlayerPositionChange(x, y, z, yRot, xRot, onGround, horizontalCollision);
            return;
        }
        // the clamps of vanilla, applied to the world values the client sent
        Vec3 wTarget = new Vec3(Mth.clamp(x, -3.0E7D, 3.0E7D), Mth.clamp(y, -2.0E7D, 2.0E7D), Mth.clamp(z, -3.0E7D, 3.0E7D));
        Vec3 wFirst = new Vec3(firstGoodX, firstGoodY, firstGoodZ), wLast = new Vec3(lastGoodX, lastGoodY, lastGoodZ);
        Vec3 wStart = ScaleFrame.worldOf(p, p.position());
        LatticeLevel level = ScaleFrame.state(p).frameLevel();
        Vec3 fTarget, fLast = wLast, fNow, fLastNow;
        try {
            // the start (a rejected move goes back to it) and the target (an accepted move ends on it) map exactly
            ScaleFrame.alias(p, p.position(), wStart);
            fTarget = ScaleFrame.frameOf(p, wTarget);
            ScaleFrame.alias(p, fTarget, wTarget);
            Vec3 fFirst = ScaleFrame.frameOf(p, wFirst);
            fLast = ScaleFrame.frameOf(p, wLast);
            firstGoodX = fFirst.x;
            firstGoodY = fFirst.y;
            firstGoodZ = fFirst.z;
            lastGoodX = fLast.x;
            lastGoodY = fLast.y;
            lastGoodZ = fLast.z;
            handlePlayerPositionChange(fTarget.x, fTarget.y, fTarget.z, yRot, xRot, onGround, horizontalCollision);
        } finally {
            fLastNow = new Vec3(lastGoodX, lastGoodY, lastGoodZ);
            fNow = p.position();
            // the frame is gone only if the player was removed or died in a teleport back: then by the plain mapping
            boolean framed = ScaleFrame.activeFrame(p) != null;
            Vec3 wLastNow = fLastNow.equals(fLast) ? wLast : framed ? ScaleFrame.worldOf(p, fLastNow) : ScaleFrame.toWorld(level, fLastNow);
            ScaleFrame.exit(p);
            ScaleFrame.clearAliases(p);
            firstGoodX = wFirst.x;
            firstGoodY = wFirst.y;
            firstGoodZ = wFirst.z;
            if (framed && fLastNow.equals(fNow)) wLastNow = p.position();
            lastGoodX = wLastNow.x;
            lastGoodY = wLastNow.y;
            lastGoodZ = wLastNow.z;
        }
    }

    /**
     * Chunk tracking follows the world position: after the frame for a
     * framed player. A player that is not in its level's entity sections (a
     * connectionless self-test player) has no chunk tracking to move.
     */
    @Redirect(method = "handlePlayerPositionChange", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerChunkCache;move(Lnet/minecraft/server/level/ServerPlayer;)V"))
    private void gb$p3bTrackAfterFrame(ServerChunkCache cache, ServerPlayer p) {
        if (!ScaleFrame.inWorld(p)) return;
        if (ScaleFrame.activeFrame(p) == null) cache.move(p);
        else ScaleFrame.afterFrame(p, () -> p.level().getChunkSource().move(p));
    }

    /** A teleport back tells the client world coordinates and sets the world position: outside the frame. */
    @Redirect(method = "handlePlayerPositionChange", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;teleport(DDDFF)V"))
    private void gb$p3bTeleportOutside(ServerGamePacketListenerImpl self, double x, double y, double z, float yRot, float xRot) {
        ServerPlayer p = this.player;
        if (ScaleFrame.activeFrame(p) == null) {
            teleport(x, y, z, yRot, xRot);
            return;
        }
        Vec3 w = ScaleFrame.worldOf(p, new Vec3(x, y, z));
        ScaleFrame.outside(p, () -> teleport(w.x, w.y, w.z, yRot, xRot));
    }

    /** The blocks below are sent as the world has them. */
    @Redirect(method = "handlePlayerPositionChange", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;forceSendPlayerSupportBlocks()V"))
    private void gb$p3bSupportBlocksOutside(ServerGamePacketListenerImpl self) {
        ServerPlayer p = this.player;
        if (ScaleFrame.activeFrame(p) == null) forceSendPlayerSupportBlocks();
        else ScaleFrame.outside(p, this::forceSendPlayerSupportBlocks);
    }

    /** Statistics count world distance (Appendix A); which statistic it is (swimming, climbing, walking) is the frame's state. */
    @Redirect(method = "handlePlayerPositionChange", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;checkMovementStatistics(DDD)V"))
    private void gb$p3bWorldStatistics(ServerPlayer p, double dx, double dy, double dz) {
        ScaleFrame.State s = ScaleFrame.activeFrame(p);
        int k = s == null ? 0 : s.lattice();
        p.checkMovementStatistics(Math.scalb(dx, k), Math.scalb(dy, k), Math.scalb(dz, k));
    }

    /**
     * "No blocks around" (the floating check) for a framed body reads the
     * frame's view: vanilla scans the chunk sections, which hold neither the
     * covers of world blocks nor anything in chunks without lattice data, so
     * a tiny player climbing a normal ladder or treading normal water would
     * count as floating and be kicked.
     */
    @Inject(method = "noBlocksAround", at = @At("HEAD"), cancellable = true)
    private void gb$p3bBlocksAroundInView(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (ScaleFrame.activeFrame(entity) == null || !(entity.level() instanceof LatticeLevel l)) return;
        AABB box = entity.getBoundingBox().inflate(0.0625D).expandTowards(0.0D, -0.55D, 0.0D);
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(box.getMinPosition()), BlockPos.containing(box.getMaxPosition()))) {
            if (!l.viewState(pos).isAir()) {
                cir.setReturnValue(false);
                return;
            }
        }
        cir.setReturnValue(true);
    }
}
//#endif
