package gulliverblocks.network;

import gulliverblocks.frame.FrameSpace;
import gulliverblocks.frame.ScaleFrame;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** R5 frames: the handshake packets (D252) and the frame coordinate map both sides share. */
class FrameHandshakeTest {
    @Test
    void helloAndRulesRoundTrip() {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        new FrameHandshake.Hello(FrameHandshake.VERSION).write(buf);
        assertEquals(new FrameHandshake.Hello(FrameHandshake.VERSION), FrameHandshake.Hello.read(buf));
        for (int min = -5; min <= 0; min++) {
            for (int max = 0; max <= 5; max++) {
                for (int mode : new int[]{FrameHandshake.MODE_FULL, FrameHandshake.MODE_FLUID}) {
                    FrameHandshake.Rules r = new FrameHandshake.Rules(300, min, max, mode);
                    r.write(buf);
                    assertEquals(r, FrameHandshake.Rules.read(buf));
                    assertEquals(0, buf.readableBytes());
                }
            }
        }
        // Rules as version 1 wrote them (no mode) still read: the version says they aren't ours
        buf.writeVarInt(1);
        buf.writeByte(-3);
        buf.writeByte(3);
        assertEquals(new FrameHandshake.Rules(1, -3, 3, FrameHandshake.MODE_FULL), FrameHandshake.Rules.read(buf));
        assertEquals(0, buf.readableBytes());
    }

    @Test
    void bothPacketsAreInTheTables() {
        assertTrue(GBNetwork.CLIENTBOUND.stream().anyMatch(s -> s.type() == FrameHandshake.Rules.class));
        assertTrue(GBNetwork.SERVERBOUND.stream().anyMatch(s -> s.type() == FrameHandshake.Hello.class));
    }

    private record Space(int lattice, int originX, int originY, int originZ) implements FrameSpace {
    }

    /** The frame position of a coarse lattice or of tile (0, 0) near the origin maps to the world and back exactly, like a server level's. */
    @Test
    void frameCoordinatesRoundTrip() {
        Random r = new Random(5);
        for (int i = 0; i < 100_000; i++) {
            int k = r.nextInt(7) - 3;
            Space s = new Space(k, k < 0 ? 1 << 23 : 0, r.nextInt(1025) - 512, k < 0 ? 1 << 23 : 0);
            // a world point with few enough bits that its frame image is exact (what the precision carry keeps otherwise, D41)
            Vec3 w = new Vec3(Math.scalb((double) (r.nextInt(1 << 20) - (1 << 19)), -10), Math.scalb((double) r.nextInt(1 << 18), -10),
                    Math.scalb((double) (r.nextInt(1 << 20) - (1 << 19)), -10));
            Vec3 f = ScaleFrame.toFrame(s, w);
            assertEquals(w, ScaleFrame.toWorld(s, f));
            assertEquals(Math.scalb(w.x, -k) - s.originX(), f.x, 0.0D);
            assertEquals(ScaleFrame.toWorldY(s, f.y), w.y, 0.0D);
        }
    }
}
