package gulliverblocks.frame;

import gulliverblocks.api.ItemScale;
import gulliverblocks.matter.Exporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;

/**
 * The lattice of a non-living body (DESIGN.md 8.1, 8.2; D110): an item
 * entity is as big as the item it carries, everything else exported from a
 * lattice (falling blocks, vehicles) as big as its home lattice's blocks.
 * Such a body needs no Gulliver to have a size: it is matter of that
 * lattice, and it moves in that lattice's frame.
 */
public final class Matter {
    private Matter() {}

    /** The lattice whose matter this body is, 0 for living bodies and normal things. */
    public static int lattice(Entity e) {
        if (e instanceof LivingEntity) return 0;
        if (e instanceof ItemEntity item) {
            int k = ItemScale.of(item.getItem());
            if (k != 0) return k;
        }
        return e.entityTags().isEmpty() ? 0 : Exporter.home(e);
    }
}
