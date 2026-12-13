package gulliverblocks.mixin;

import gulliverblocks.frame.ScaleFrame;
import gulliverblocks.frame.VehicleCheck;
import gulliverblocks.lattice.LatticeLevel;
//#if MC >= 26.3
import net.minecraft.core.PositionAndRotation;
//#endif
import net.minecraft.network.protocol.game.ClientboundMoveVehiclePacket;
import net.minecraft.network.protocol.game.ServerboundMoveVehiclePacket;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A vehicle steered by a player moves by the player's packets (DESIGN.md
 * 7.3; P3 rest, D142, after D113). The whole of {@code handleMoveVehicle}
 * runs in the vehicle's Scale Frame: the requested position and the
 * listener's good positions of the vehicle are converted to frame units on
 * the way in and back on the way out, so the speed check (100), the
 * server's own {@code move} along the client's path, the "moved wrongly"
 * comparison (0.0625), the collision check of the new place, the fall and
 * the floating check all mean for a boat of lattice k what they mean for a
 * normal boat.
 *
 * The rider is not framed: the collision checks read the vehicle's level,
 * packets to the client carry world coordinates, the rider is positioned
 * in the world (MixinEntityFrame), the player's known movement and riding
 * statistics count world distance, chunk tracking follows the world.
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class MixinServerGamePacketListenerVehicle {
    @Shadow
    public ServerPlayer player;
    @Shadow
    private double vehicleFirstGoodX;
    @Shadow
    private double vehicleFirstGoodY;
    @Shadow
    private double vehicleFirstGoodZ;
    @Shadow
    private double vehicleLastGoodX;
    @Shadow
    private double vehicleLastGoodY;
    @Shadow
    private double vehicleLastGoodZ;
    @Shadow
    private Entity lastVehicle;
    @Shadow
    private Vec3 awaitingPositionFromClient;
    @Unique
    private boolean gb$p3cInVehicleMove;

    @Shadow
    public abstract void handleMoveVehicle(ServerboundMoveVehiclePacket packet);

    //#if MC >= 1.21.2
    @Shadow
    private void handlePlayerKnownMovement(Vec3 movement) {
    }

    //#else
    //$$
    //#endif
    @Inject(method = "handleMoveVehicle", at = @At("HEAD"), cancellable = true)
    private void gb$p3cVehicleMoveInFrame(ServerboundMoveVehiclePacket packet, CallbackInfo ci) {
        if (gb$p3cInVehicleMove) return;
        ServerPlayer p = this.player;
        // off the server thread vanilla re-schedules the packet: it comes back here
        if (!p.level().getServer().isSameThread()) return;
        Entity vehicle = p.getRootVehicle();
        if (vehicle == p || vehicle.getControllingPassenger() != p || ScaleFrame.activeFrame(vehicle) != null) return;
        //#if MC >= 26.3
        PositionAndRotation to = packet.movingTo();
        Vec3 pos = to.position();
        //#elif MC >= 1.21.2
        //$$ ServerboundMoveVehiclePacket to = packet;
        //$$ Vec3 pos = packet.position();
        //#else
        //$$ ServerboundMoveVehiclePacket to = packet;
        //$$ Vec3 pos = new Vec3(packet.getX(), packet.getY(), packet.getZ());
        //#endif
        if (Double.isNaN(pos.x) || Double.isNaN(pos.y) || Double.isNaN(pos.z)) return;
        if (!(vehicle instanceof LivingEntity ? ScaleFrame.enter(vehicle) : ScaleFrame.enterBody(vehicle))) return;
        // the clamps of vanilla, applied to the world values the client sent
        Vec3 wTarget = new Vec3(Mth.clamp(pos.x, -3.0E7D, 3.0E7D), Mth.clamp(pos.y, -2.0E7D, 2.0E7D), Mth.clamp(pos.z, -3.0E7D, 3.0E7D));
        Vec3 wFirst = new Vec3(vehicleFirstGoodX, vehicleFirstGoodY, vehicleFirstGoodZ);
        Vec3 wLast = new Vec3(vehicleLastGoodX, vehicleLastGoodY, vehicleLastGoodZ);
        Vec3 wStart = ScaleFrame.worldOf(vehicle, vehicle.position());
        LatticeLevel level = ScaleFrame.state(vehicle).frameLevel();
        Vec3 fLast = wLast;
        boolean cut = false;
        gb$p3cInVehicleMove = true;
        try {
            // the start (a rejected move goes back to it) and the target (an accepted move ends on it) map exactly
            ScaleFrame.alias(vehicle, vehicle.position(), wStart);
            Vec3 fTarget = ScaleFrame.frameOf(vehicle, wTarget);
            ScaleFrame.alias(vehicle, fTarget, wTarget);
            Vec3 fFirst = ScaleFrame.frameOf(vehicle, wFirst);
            fLast = ScaleFrame.frameOf(vehicle, wLast);
            // a scaled boat no faster than its frame allows (round 8, D390): a move beyond it is cut, the client told
            // only moves vanilla processes: not the first packet before the listener knows the new vehicle (its last
            // good position is still the previous vehicle's) nor one sent while a teleport is unanswered
            if (vehicle instanceof AbstractBoat boat && vehicle == lastVehicle && awaitingPositionFromClient == null
                    && ScaleFrame.state(vehicle).lattice() != 0) {
                Vec3 limited = VehicleCheck.limit(boat, fLast, fTarget);
                if (limited != null) {
                    fTarget = limited;
                    cut = true;
                }
            }
            vehicleFirstGoodX = fFirst.x;
            vehicleFirstGoodY = fFirst.y;
            vehicleFirstGoodZ = fFirst.z;
            vehicleLastGoodX = fLast.x;
            vehicleLastGoodY = fLast.y;
            vehicleLastGoodZ = fLast.z;
            //#if MC >= 26.3
            handleMoveVehicle(new ServerboundMoveVehiclePacket(PositionAndRotation.of(fTarget, to.yRot(), to.xRot()), packet.onGround()));
            //#elif MC >= 1.21.2
            //$$ handleMoveVehicle(new ServerboundMoveVehiclePacket(fTarget, to.yRot(), to.xRot(), packet.onGround()));
            //#else
            //$$ // before 1.21.2 the packet is made from an entity only (and has no ground flag): its own codec makes it
            //$$ net.minecraft.network.FriendlyByteBuf buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
            //$$ buf.writeDouble(fTarget.x);
            //$$ buf.writeDouble(fTarget.y);
            //$$ buf.writeDouble(fTarget.z);
            //$$ buf.writeFloat(to.getYRot());
            //$$ buf.writeFloat(to.getXRot());
            //$$ handleMoveVehicle(ServerboundMoveVehiclePacket.STREAM_CODEC.decode(buf));
            //#endif
        } finally {
            gb$p3cInVehicleMove = false;
            Vec3 fLastNow = new Vec3(vehicleLastGoodX, vehicleLastGoodY, vehicleLastGoodZ);
            Vec3 fNow = vehicle.position();
            // the frame is gone only if the vehicle was removed meanwhile: then by the plain mapping
            boolean framed = ScaleFrame.activeFrame(vehicle) != null;
            Vec3 wLastNow = fLastNow.equals(fLast) ? wLast : framed ? ScaleFrame.worldOf(vehicle, fLastNow) : ScaleFrame.toWorld(level, fLastNow);
            ScaleFrame.exit(vehicle);
            ScaleFrame.clearAliases(vehicle);
            vehicleFirstGoodX = wFirst.x;
            vehicleFirstGoodY = wFirst.y;
            vehicleFirstGoodZ = wFirst.z;
            if (framed && fLastNow.equals(fNow)) wLastNow = vehicle.position();
            vehicleLastGoodX = wLastNow.x;
            vehicleLastGoodY = wLastNow.y;
            vehicleLastGoodZ = wLastNow.z;
        }
        if (cut && !vehicle.isRemoved()) p.connection.send(ClientboundMoveVehiclePacket.fromEntity(vehicle));
        ci.cancel();
    }

    /** The collision checks of the move read the level the vehicle moves in: its frame's while it is framed. */
    //#if MC >= 1.21.2
    @Redirect(method = "handleMoveVehicle", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/minecraft/server/level/ServerPlayer;level()Lnet/minecraft/server/level/ServerLevel;"))
    private ServerLevel gb$p3cVehicleLevel(ServerPlayer p) {
        Entity vehicle = p.getRootVehicle();
        return ScaleFrame.activeFrame(vehicle) != null && vehicle.level() instanceof ServerLevel l ? l : p.level();
    }
    //#else
    //$$ @Redirect(method = "handleMoveVehicle", at = @At(value = "INVOKE", ordinal = 1,
    //$$         target = "Lnet/minecraft/server/level/ServerPlayer;serverLevel()Lnet/minecraft/server/level/ServerLevel;"))
    //$$ private ServerLevel gb$p3cVehicleLevel(ServerPlayer p) {
    //$$     Entity vehicle = p.getRootVehicle();
    //$$     return ScaleFrame.activeFrame(vehicle) != null && vehicle.level() instanceof ServerLevel l ? l : p.serverLevel();
    //$$ }
    //#endif

    /** Packets that send the vehicle back tell the client world coordinates. */
    //#if MC >= 1.21.2
    @Redirect(method = "handleMoveVehicle", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/game/ClientboundMoveVehiclePacket;fromEntity(Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/network/protocol/game/ClientboundMoveVehiclePacket;"))
    //#else
    //$$ @Redirect(method = "handleMoveVehicle", at = @At(value = "NEW",
    //$$         target = "(Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/network/protocol/game/ClientboundMoveVehiclePacket;"))
    //#endif
    private ClientboundMoveVehiclePacket gb$p3cVehiclePacketInWorld(Entity vehicle) {
        if (ScaleFrame.activeFrame(vehicle) == null) return ClientboundMoveVehiclePacket.fromEntity(vehicle);
        ClientboundMoveVehiclePacket[] out = new ClientboundMoveVehiclePacket[1];
        ScaleFrame.outside(vehicle, () -> out[0] = ClientboundMoveVehiclePacket.fromEntity(vehicle));
        return out[0];
    }

    /** The rider's known movement is the vehicle's move in world units. */
    //#if MC >= 1.21.2
    @Redirect(method = "handleMoveVehicle", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;handlePlayerKnownMovement(Lnet/minecraft/world/phys/Vec3;)V"))
    private void gb$p3cKnownMovementInWorld(ServerGamePacketListenerImpl self, Vec3 movement) {
        ScaleFrame.State s = ScaleFrame.activeFrame(this.player.getRootVehicle());
        handlePlayerKnownMovement(s == null ? movement : movement.scale(Math.scalb(1.0D, s.lattice())));
    }
    //#elif MC >= 1.20.5
    //$$ @Redirect(method = "handleMoveVehicle", at = @At(value = "INVOKE",
    //$$         target = "Lnet/minecraft/server/level/ServerPlayer;setKnownMovement(Lnet/minecraft/world/phys/Vec3;)V"))
    //$$ private void gb$p3cKnownMovementInWorld(ServerPlayer p, Vec3 movement) {
    //$$     ScaleFrame.State s = ScaleFrame.activeFrame(this.player.getRootVehicle());
    //$$     p.setKnownMovement(s == null ? movement : movement.scale(Math.scalb(1.0D, s.lattice())));
    //$$ }
    //#endif

    /**
     * A player that is not in its level's entity sections (a connectionless self-test player) has no chunk tracking to
     * move (D113). The rider's view of tracked entities is updated after the vehicle's frame (R7 entities, D380):
     * inside it the vehicle stands at its lattice position, out of every player's range, so the tracker removed the
     * steered boat from its own rider and added it again on the next tick; the client dropped its rider and replaced
     * the boat by a fresh copy at the server's position every couple of ticks, and a steered scaled boat never moved.
     */
    @Redirect(method = "handleMoveVehicle", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerChunkCache;move(Lnet/minecraft/server/level/ServerPlayer;)V"))
    private void gb$p3cTrackRider(ServerChunkCache cache, ServerPlayer p) {
        if (!ScaleFrame.inWorld(p)) return;
        Entity vehicle = p.getRootVehicle();
        if (ScaleFrame.activeFrame(vehicle) == null) cache.move(p);
        else ScaleFrame.afterFrame(vehicle, () -> cache.move(p));
    }
}
