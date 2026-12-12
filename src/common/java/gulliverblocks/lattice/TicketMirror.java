package gulliverblocks.lattice;

import gulliverblocks.init.GBTickets;
import gulliverblocks.mixin.ChunkMapAccessor;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

/**
 * Lattice chunks load and tick exactly like the world chunks they lie in
 * (DESIGN.md 5.1): every lattice chunk that holds data carries a ticket at
 * the level of the most active world chunk under it, and none when those
 * are unloaded. Chunks without data are never ticketed.
 */
public final class TicketMirror {
    private TicketMirror() {}

    /** Ticket radius per lattice chunk currently applied (absent = none). */
    static final class Mirror {
        final Long2IntOpenHashMap radius = new Long2IntOpenHashMap();

        Mirror() {
            radius.defaultReturnValue(-1);
        }
    }

    /** A world chunk changed its full status (called from ChunkMap on the server thread). */
    public static void onWorldChunkStatus(ServerLevel level, ChunkPos chunkPos, FullChunkStatus status) {
        if (level instanceof LatticeLevel) return;
        LatticeWorld world = LatticeWorld.existing(level);
        if (world == null) return;
        for (LatticeLevel l : world.latticeLevels()) {
            int k = l.lattice();
            if (k < 0) {
                // Lattice chunks over this world chunk, in the tile's own chunk coordinates (bands included).
                int sh = -k, edge = LatticeLevel.HALF_CHUNKS;
                int cx0 = Math.max(l.toLocalChunkX(chunkPos.x() << sh), -edge - 1), cx1 = Math.min(l.toLocalChunkX(((chunkPos.x() + 1) << sh) - 1), edge);
                int cz0 = Math.max(l.toLocalChunkZ(chunkPos.z() << sh), -edge - 1), cz1 = Math.min(l.toLocalChunkZ(((chunkPos.z() + 1) << sh) - 1), edge);
                for (int cx = cx0; cx <= cx1; cx++)
                    for (int cz = cz0; cz <= cz1; cz++)
                        if (l.index().has(cx, cz)) apply(l, cx, cz, radiusFor(status));
            } else {
                int cx = chunkPos.x() >> k, cz = chunkPos.z() >> k;
                if (l.index().has(cx, cz)) refresh(l, cx, cz);
            }
        }
    }

    /** Recomputes one lattice chunk's ticket from the world chunks under it. */
    static void refresh(LatticeLevel l, int cx, int cz) {
        int k = l.lattice();
        ServerLevel world = l.parent();
        int best;
        if (k < 0) {
            best = radiusFor(statusOf(world, l.toAbsChunkX(cx) >> -k, l.toAbsChunkZ(cz) >> -k));
        } else {
            best = -1;
            for (int wx = cx << k; wx < (cx + 1) << k; wx++)
                for (int wz = cz << k; wz < (cz + 1) << k; wz++)
                    best = Math.max(best, radiusFor(statusOf(world, wx, wz)));
        }
        apply(l, cx, cz, best);
    }

    private static FullChunkStatus statusOf(ServerLevel world, int x, int z) {
        ChunkHolder holder = ((ChunkMapAccessor) world.getChunkSource().chunkMap).gb$visibleChunk(ChunkPos.pack(x, z));
        return holder == null ? FullChunkStatus.INACCESSIBLE : holder.getFullStatus();
    }

    private static int radiusFor(FullChunkStatus status) {
        return switch (status) {
            case ENTITY_TICKING -> 2;
            case BLOCK_TICKING -> 1;
            case FULL -> 0;
            default -> -1;
        };
    }

    private static void apply(LatticeLevel l, int cx, int cz, int radius) {
        long key = ChunkPos.pack(cx, cz);
        int old = l.mirror.radius.get(key);
        if (old == radius) return;
        ChunkPos pos = new ChunkPos(cx, cz);
        //#if MC >= 1.21.2
        if (old >= 0) l.getChunkSource().removeTicketWithRadius(GBTickets.LATTICE, pos, old);
        //#else
        //$$ if (old >= 0) l.getChunkSource().removeRegionTicket(GBTickets.LATTICE, pos, old, pos);
        //#endif
        if (radius >= 0) {
            //#if MC >= 1.21.2
            l.getChunkSource().addTicketWithRadius(GBTickets.LATTICE, pos, radius);
            //#else
            //$$ l.getChunkSource().addRegionTicket(GBTickets.LATTICE, pos, radius, pos);
            //#endif
            l.mirror.radius.put(key, radius);
        } else {
            l.mirror.radius.remove(key);
        }
    }

    /** Ticket radius applied to a lattice chunk, -1 for none (self-tests, stats). */
    public static int appliedRadius(LatticeLevel l, int cx, int cz) {
        return l.mirror.radius.get(ChunkPos.pack(cx, cz));
    }
}
