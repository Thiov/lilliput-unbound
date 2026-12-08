package gulliverblocks.hands;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

/**
 * The mod loader's break, attack and use events for actions on lattice
 * blocks (DESIGN.md 17): each loader supplies one, so protection and claim
 * mods see what a player does to scaled content. Every event is fired in
 * the player's <em>world</em> with the world block position the action
 * touches (D120): that is what such mods key their regions by; the lattice
 * level and its coordinates mean nothing to them. The player is not framed
 * while an event runs.
 */
public interface HandEvents {
    /** What the use event decided: a result that ends the action, else whether the block and the item may be used. */
    record Use(@Nullable InteractionResult cancelled, boolean block, boolean item) {
        public static final Use DEFAULT = new Use(null, true, true);
    }

    /** Before a block (or a piece of it) is broken; false cancels. {@code state} and {@code be} are the real block's. */
    default boolean allowBreak(ServerPlayer player, ServerLevel world, BlockPos pos, BlockState state, @Nullable BlockEntity be) {
        return true;
    }

    /** After a block was broken. */
    default void afterBreak(ServerPlayer player, ServerLevel world, BlockPos pos, BlockState state, @Nullable BlockEntity be) {
    }

    /** Left click on a block (mining starts); false cancels. */
    default boolean allowAttack(ServerPlayer player, ServerLevel world, BlockPos pos, Direction face) {
        return true;
    }

    /** Right click on a block, before the block or the held item is used. */
    default Use beforeUse(ServerPlayer player, ServerLevel world, InteractionHand hand, BlockHitResult worldHit) {
        return Use.DEFAULT;
    }

    HandEvents NONE = new HandEvents() {
    };

    /** Holds the active events. */
    final class Holder {
        private static HandEvents events = NONE;

        private Holder() {}
    }

    static HandEvents get() {
        return Holder.events;
    }

    /** Set once by the loader entrypoint (the self-test wraps the loader's to watch and cancel). */
    static void set(HandEvents events) {
        Holder.events = events;
    }
}
