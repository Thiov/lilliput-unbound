package gulliverblocks.debug;

import gulliverblocks.lattice.LatticeLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Self-test only: what the mod loader's own break, attack and use events
 * saw. Each loader registers real listeners on its events when the
 * self-test runs (FabricHandEvents / NeoForgeHandEvents {@code probe()});
 * they report here and cancel where the test asks, so the P4 part checks
 * the events end to end, as a protection mod would see them.
 */
public final class EventProbe {
    /** One event as a listener saw it. */
    public record Seen(String kind, boolean inWorld, boolean playerInWorld, BlockPos pos) {
    }

    public static final List<Seen> SEEN = new ArrayList<>();
    /** Events at this world position are cancelled (per kind); null cancels nothing. */
    public static @Nullable BlockPos cancelBreak, cancelUse, cancelAttack;

    private EventProbe() {}

    public static void clear() {
        SEEN.clear();
        cancelBreak = null;
        cancelUse = null;
        cancelAttack = null;
    }

    /** A listener's report; true when the event is to be cancelled. */
    public static boolean seen(String kind, Level level, Player player, BlockPos pos) {
        pos = pos.immutable();
        SEEN.add(new Seen(kind, !(level instanceof LatticeLevel), player.level() == level && !(player.level() instanceof LatticeLevel), pos));
        return switch (kind) {
            case "break" -> pos.equals(cancelBreak);
            case "use" -> pos.equals(cancelUse);
            case "attack" -> pos.equals(cancelAttack);
            default -> false;
        };
    }

    /** How many events of a kind were seen at a world position, in the world, with the player unframed. */
    public static int count(String kind, BlockPos pos) {
        int n = 0;
        for (Seen s : SEEN) if (s.kind().equals(kind) && s.inWorld() && s.playerInWorld() && s.pos().equals(pos)) n++;
        return n;
    }
}
