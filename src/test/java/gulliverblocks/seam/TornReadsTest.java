package gulliverblocks.seam;

import net.minecraft.world.level.chunk.MissingPaletteEntryException;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** D402: a light read that meets a torn palette reads again instead of killing the light task. */
class TornReadsTest {
    @Test
    void aTornReadIsRepeated() {
        AtomicInteger calls = new AtomicInteger();
        String got = TornReads.read(() -> {
            if (calls.getAndIncrement() < 3) throw new MissingPaletteEntryException(3);
            return "stone";
        }, "air");
        assertEquals("stone", got);
        assertEquals(4, calls.get());
    }

    @Test
    void aReadThatStaysTornFallsBack() {
        AtomicInteger calls = new AtomicInteger();
        String got = TornReads.read(() -> {
            calls.incrementAndGet();
            throw new MissingPaletteEntryException(3);
        }, "air");
        assertEquals("air", got);
        assertEquals(TornReads.RETRIES + 1, calls.get());
    }

    @Test
    void otherFailuresStillFail() {
        assertThrows(IllegalStateException.class, () -> TornReads.read(() -> {
            throw new IllegalStateException("not a torn palette");
        }, "air"));
    }
}
