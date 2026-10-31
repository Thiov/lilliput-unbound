package gulliverblocks.init;

import gulliverblocks.GulliverBlocks;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.TicketType;

import java.util.function.BiConsumer;

public final class GBTickets {
    /**
     * Keeps a lattice chunk loaded and ticking like the world chunks over it
     * (DESIGN.md 5.1). Never saved: mirrors are rebuilt from the world's own
     * chunk states after a restart.
     */
    public static final TicketType LATTICE = new TicketType(0L,
            TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION | TicketType.FLAG_KEEP_DIMENSION_ACTIVE);

    private GBTickets() {}

    public static void register(BiConsumer<Identifier, TicketType> registrar) {
        registrar.accept(GulliverBlocks.id("lattice"), LATTICE);
    }
}
