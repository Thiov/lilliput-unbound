package gulliverblocks.client;

/**
 * Common client setup, called by each loader's client entrypoint. Client
 * parts (P1 lattice rendering and networking, P6 item rendering) add their
 * own init call here, one line each.
 */
public final class GulliverBlocksClient {
    private GulliverBlocksClient() {}

    public static void init() {
        ClientLattices.init();
        ClientSeams.init(); // D242: marker shapes on the client
        LatticeTargeting.init(); // P4: targeting, outline, lattice actions
        ClientFrames.init(); // R5 frames: the local player's Scale Frame, predicted (D250)
    }
}
