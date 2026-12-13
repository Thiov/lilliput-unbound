package gulliverblocks.hands;

import gulliverblocks.GulliverBlocks;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import gulliverblocks.network.GBPayload;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;

/**
 * Serverbound: a player's action on a lattice block (DESIGN.md 9, 15), the
 * {@link LatticeBlockHitResult} the client's targeting found. The server
 * checks reach in frame units before acting.
 */
public record LatticeAction(int action, int k, int x, int y, int z, int face, double hx, double hy, double hz, boolean inside, boolean offhand)
        implements GBPayload {
    public static final CustomPacketPayload.Type<LatticeAction> ID = new CustomPacketPayload.Type<>(GulliverBlocks.id("lattice_action"));

    public static final int START_MINING = 0, STOP_MINING = 1, ABORT_MINING = 2, USE = 3;

    /** How the client sends this packet; each loader's client entrypoint supplies one. */
    public interface Sender {
        /** Whether the server we are connected to takes lattice actions (it runs Lilliput Unbound). */
        boolean available();

        void send(LatticeAction action);
    }

    private static Sender sender = new Sender() {
        @Override
        public boolean available() {
            return false;
        }

        @Override
        public void send(LatticeAction action) {
        }
    };

    public static void setSender(Sender s) {
        sender = s;
    }

    public static Sender sender() {
        return sender;
    }

    public static LatticeAction of(int action, LatticeBlockHitResult hit, InteractionHand hand) {
        Cell c = hit.cell();
        Vec3 l = hit.getLocation();
        return new LatticeAction(action, c.k(), c.x(), c.y(), c.z(), hit.getDirection().get3DDataValue(), l.x, l.y, l.z, hit.isInside(),
                hand == InteractionHand.OFF_HAND);
    }

    public LatticeBlockHitResult hit() {
        return new LatticeBlockHitResult(new Vec3(hx, hy, hz), Direction.from3DDataValue(face), new Cell(k, x, y, z), inside);
    }

    @Override
    public void write(FriendlyByteBuf buf) {
        buf.writeByte(action);
        buf.writeByte(k);
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        buf.writeByte(face);
        buf.writeDouble(hx);
        buf.writeDouble(hy);
        buf.writeDouble(hz);
        buf.writeBoolean(inside);
        buf.writeBoolean(offhand);
    }

    public static LatticeAction read(FriendlyByteBuf buf) {
        return new LatticeAction(buf.readByte(), buf.readByte(), buf.readInt(), buf.readInt(), buf.readInt(), buf.readByte(),
                buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readBoolean(), buf.readBoolean());
    }

    @Override
    public Type<LatticeAction> type() {
        return ID;
    }

    /** Runs on the server thread. */
    public static void handle(LatticeAction a, ServerPlayer p) {
        if (a.face < 0 || a.face > 5 || !Double.isFinite(a.hx) || !Double.isFinite(a.hy) || !Double.isFinite(a.hz)) return;
        LatticeBlockHitResult hit = a.hit();
        if (!Hands.inReach(p, hit.getLocation())) {
            if (a.action == STOP_MINING || a.action == ABORT_MINING) Hands.abortMining(p, hit);
            return;
        }
        switch (a.action) {
            case START_MINING -> Hands.startMining(p, hit);
            case STOP_MINING -> Hands.stopMining(p, hit);
            case ABORT_MINING -> Hands.abortMining(p, hit);
            case USE -> Hands.use(p, a.offhand ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND, hit);
            default -> {
            }
        }
    }
}
