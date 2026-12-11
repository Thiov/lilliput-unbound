package gulliverblocks.frame;

/**
 * A level a body can be framed in (DESIGN.md 7.3): a lattice level on the
 * server, the client's copy of one on the client (R5 frames, D250). Level
 * position L is absolute lattice position L + origin, and absolute lattice
 * position times 2^lattice is the world position.
 */
public interface FrameSpace {
    int lattice();

    /** Absolute lattice x of level x 0 (a fine tile's offset, 0 for coarse lattices). */
    int originX();

    /** Absolute lattice y of level y 0 (the level's y offset, D16). */
    int originY();

    int originZ();

    /** The world level this lattice belongs to (its players are there), or null. */
    default net.minecraft.world.level.@org.jspecify.annotations.Nullable Level parent() {
        return null;
    }
}
