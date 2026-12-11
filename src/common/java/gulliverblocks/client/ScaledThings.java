package gulliverblocks.client;

import gulliverblocks.matter.EntityItems;
import net.minecraft.world.entity.Entity;

/**
 * Scaled things drawn at their size (round 6 entities, D343): boats, minecarts, end crystals, item frames, paintings
 * and leash knots of a lattice. Their home lattice comes with the entity (EntityPayloads.Home); the box is already the
 * lattice's (frame dimensions, D110; a hanging thing's lattice block, D342); the model, its shadow and fire are scaled
 * about the entity's position here.
 */
public final class ScaledThings {
    private ScaledThings() {}

    /** On a render state: the size its thing is drawn at (1 for everything else). */
    public interface Drawn {
        float gb$r6eDrawnSize();

        void gb$r6eSetDrawnSize(float size);
    }

    /** The size a thing is drawn at: 2^k for a scaled thing of lattice k, else 1. Living bodies are Gulliver's, items R5's. */
    public static float size(Entity e) {
        if (!EntityItems.drawnAtScale(e)) return 1.0F;
        int k = EntityItems.home(e);
        return k == 0 ? 1.0F : (float) Math.scalb(1.0D, k);
    }
}
