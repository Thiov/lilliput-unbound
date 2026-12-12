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
    //#if MC >= 1.21.2
    public static final TicketType LATTICE = new TicketType(0L,
            TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION | TicketType.FLAG_KEEP_DIMENSION_ACTIVE);
    //#else
    //$$ // before 1.21.5 a ticket type is a name and an order, and isn't registered; keeping the level awake is LatticeLevel.tick's
    //$$ public static final TicketType<net.minecraft.world.level.ChunkPos> LATTICE = TicketType.create(GulliverBlocks.MOD_ID + ":lattice",
    //$$         java.util.Comparator.comparingLong(net.minecraft.world.level.ChunkPos::toLong));
    //#endif

    private GBTickets() {}

    //#if MC >= 1.21.2
    public static void register(BiConsumer<Identifier, TicketType> registrar) {
        registrar.accept(GulliverBlocks.id("lattice"), LATTICE);
    }
    //#endif
}
