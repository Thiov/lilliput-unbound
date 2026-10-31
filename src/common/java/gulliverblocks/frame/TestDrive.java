package gulliverblocks.frame;

import net.minecraft.world.entity.LivingEntity;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Consumer;

/**
 * Scripted inputs for self-test bodies (DESIGN.md 21.3): applied right after
 * the body's AI, so a test mob is driven exactly like a player's inputs
 * drive a player, whatever its goals and controls decided.
 */
public final class TestDrive {
    private static final Map<LivingEntity, Consumer<LivingEntity>> DRIVERS = new WeakHashMap<>();

    private TestDrive() {}

    public static void set(LivingEntity e, Consumer<LivingEntity> driver) {
        if (driver == null) DRIVERS.remove(e);
        else DRIVERS.put(e, driver);
    }

    static void clear() {
        DRIVERS.clear();
    }

    public static void apply(LivingEntity e) {
        if (DRIVERS.isEmpty()) return;
        Consumer<LivingEntity> d = DRIVERS.get(e);
        if (d != null) d.accept(e);
    }
}
