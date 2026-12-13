package gulliverblocks.client;

import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.util.Mth;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.function.Supplier;

/**
 * Sounds of lattice blocks keep their pitch beyond vanilla's limits (D398, D532): vanilla's engine clamps every sound to
 * half to double speed, a 1/8 note block is 2.83 times as high to a normal body and an 8x one 0.35 times. A sound made
 * while {@link #playing} runs may go from 1/8 to 8; every other sound keeps vanilla's clamp (vanilla itself asks for
 * more than 2 and counts on it). Client thread only.
 */
public final class WidePitch {
    private WidePitch() {}

    public static final float MIN = 0.125F, MAX = 8.0F;

    /** A sound instance that remembers it was made for a lattice (MixinSoundInstancePitchR13). */
    public interface Wide {
        boolean gb$r13Wide();
    }

    /** Sounds made now are a lattice's. */
    public static boolean on;
    /** Item check: the sounds made since it was set. */
    public static @Nullable List<SoundInstance> made;

    public static <T> T playing(Supplier<T> action) {
        boolean before = on;
        on = true;
        try {
            return action.get();
        } finally {
            on = before;
        }
    }

    public static void playing(Runnable action) {
        playing(() -> {
            action.run();
            return null;
        });
    }

    /** SoundEngine.calculatePitch for a lattice's sound, or null for vanilla's. */
    public static @Nullable Float pitch(SoundInstance sound) {
        return sound instanceof Wide w && w.gb$r13Wide() ? Float.valueOf(Mth.clamp(sound.getPitch(), MIN, MAX)) : null;
    }
}
