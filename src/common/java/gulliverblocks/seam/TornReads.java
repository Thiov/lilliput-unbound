package gulliverblocks.seam;

import net.minecraft.world.level.chunk.MissingPaletteEntryException;

import java.lang.invoke.VarHandle;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

/**
 * Block reads of the light engine that meet a torn palette (D402).
 *
 * Vanilla's light thread reads chunk sections without a lock while other
 * threads write them: the main thread writes full chunks, and world
 * generation of a neighbour writes into a chunk the light engine already
 * reads (FEATURES writes one chunk out, while LIGHT reads chunks from
 * INITIALIZE_LIGHT's parent on). A write that adds a palette entry stores the
 * new index and grows the palette; on a weakly ordered CPU (the Mac's ARM)
 * the reader can see the index before the size and throws
 * {@link MissingPaletteEntryException}. That kills the light task, the chunk
 * never reaches its light status and everything waiting for it waits forever.
 * The writer finishes its two stores at once, so the read is repeated after a
 * fence instead.
 */
public final class TornReads {
    /** Retries before the read gives up; a torn read sees the finished write after a few. */
    static final int RETRIES = 256;
    private static final AtomicLong torn = new AtomicLong();

    private TornReads() {}

    /** Reads, and reads again while the palette is torn; {@code fallback} if it stays torn. */
    public static <T> T read(Supplier<T> read, T fallback) {
        for (int i = 0; ; i++) {
            try {
                return read.get();
            } catch (MissingPaletteEntryException e) {
                torn.incrementAndGet();
                // only the very cell being written reads the new index: its write queues its own light check,
                // so even a fallback is corrected by the engine's next update
                if (i >= RETRIES) return fallback;
                VarHandle.fullFence();
                Thread.onSpinWait();
            }
        }
    }

    /** How many torn reads were met since the start (for the self-test log). */
    public static long count() {
        return torn.get();
    }
}
