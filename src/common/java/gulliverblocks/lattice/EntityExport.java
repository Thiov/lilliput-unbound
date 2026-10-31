package gulliverblocks.lattice;

import net.minecraft.world.entity.Entity;

/**
 * Where entities added to a lattice level go (DESIGN.md 8.1). Lattice levels
 * hold no entities; the exporter re-homes them into the world at the mapped
 * position with their size and scale. P5 installs the real one; until then
 * they are dropped.
 */
@FunctionalInterface
public interface EntityExport {
    /** @return whether the entity was exported (vanilla's "added" result) */
    boolean export(LatticeLevel from, Entity entity);

    EntityExport DROP = (from, entity) -> false;

    static EntityExport get() {
        return Holder.current;
    }

    static void set(EntityExport exporter) {
        Holder.current = exporter;
    }

    final class Holder {
        private static EntityExport current = DROP;

        private Holder() {}
    }
}
