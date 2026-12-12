//#if MC < 1.21.2
//$$ package gulliverblocks.version;
//$$
//$$ /**
//$$  * The block update flags "skip block-entity side effects" and "skip onPlace" before 1.21.2 (D445): vanilla's chunk
//$$  * write takes no flags there, so the server's {@code Level.setBlock} leaves its flags here for the chunk write
//$$  * (MixinLevelSideEffectsClassic), which honours these two: a block entity that goes is taken out before
//$$  * {@code onRemove} (no container spilling, no jukebox ejecting; the neighbours are still told), and {@code onPlace}
//$$  * isn't called. Bits 256 and 512 mean nothing else to that version's {@code setBlock}.
//$$  */
//$$ public final class SideEffects {
//$$     public static final int SKIP_BLOCK_ENTITY_SIDEEFFECTS = 256;
//$$     public static final int SKIP_ON_PLACE = 512;
//$$     /** The flags of the server's block write running now (server thread only). */
//$$     public static int current;
//$$
//$$     private SideEffects() {}
//$$ }
//#endif
