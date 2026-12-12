package gulliverblocks.hands;

import gulliverblocks.frame.FrameSpace;
import gulliverblocks.lattice.LatticeChunkTracker;
import gulliverblocks.lattice.LatticeEffects;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.network.EffectPayloads;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.FilteredText;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.CommandBlockEntity;
import net.minecraft.world.level.block.entity.JigsawBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.StructureBlockEntity;
//#if MC >= 1.21.2
import net.minecraft.world.level.block.entity.TestBlockEntity;
import net.minecraft.world.level.block.entity.TestInstanceBlockEntity;
//#else
//$$
//#endif
//#if MC >= 26.3
import net.minecraft.world.level.block.entity.SignTextSlot;
//#endif
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Editing screens of lattice blocks (D321). A sign's editor opens while the player is framed in the sign's
 * lattice level (Hands.use), so vanilla's open-editor packet named a lattice position the client looked up in
 * its world, and the text the client sent back was looked up in the server's world: lost. The editor opens on
 * the client lattice level's sign, and the update of the sign the player was given goes to its lattice level.
 * Command, structure, jigsaw and test blocks (D395): the client opens their screens itself on the client lattice
 * level's block entity; the server remembers the lattice block used and runs the screen's packets framed there.
 */
public final class LatticeScreens {
    private LatticeScreens() {}

    /** The lattice sign a player's editor is open on (server). */
    private record Session(LatticeLevel level, BlockPos pos) {
    }

    private static final WeakHashMap<ServerPlayer, Session> SIGNS = new WeakHashMap<>();

    /** {@code ServerPlayer.openTextEdit} while framed in a lattice level: opens the client's editor on that sign. True when handled. */
    //#if MC >= 26.3
    public static boolean openSign(ServerPlayer p, SignBlockEntity sign, SignTextSlot slot) {
    //#else
    //$$ public static boolean openSign(ServerPlayer p, SignBlockEntity sign, boolean front) {
    //#endif
        if (!(p.level() instanceof LatticeLevel l) || sign.getLevel() != l) return false;
        BlockPos pos = sign.getBlockPos().immutable();
        SIGNS.put(p, new Session(l, pos));
        // what vanilla's block update before the editor is for: the client edits the text the sign has now
        LatticeChunkTracker.sendBlockEntity(p, l, pos);
        //#if MC >= 26.3
        LatticeChunkTracker.deliver(p, new EffectPayloads.SignEditor(LatticeChunkTracker.keyOf(l), pos.asLong(), slot == SignTextSlot.FRONT));
        //#else
        //$$ LatticeChunkTracker.deliver(p, new EffectPayloads.SignEditor(LatticeChunkTracker.keyOf(l), pos.asLong(), front));
        //#endif
        return true;
    }

    /** The lattice sign a player is editing, or null (self-test). */
    public static @Nullable BlockPos editing(ServerPlayer p) {
        Session s = SIGNS.get(p);
        return s == null ? null : s.pos();
    }

    /**
     * A sign update from a client ({@code ServerGamePacketListenerImpl.updateSignText}): when it names the lattice
     * sign the player was given the editor of, vanilla's update runs on that sign. True when it was one.
     */
    //#if MC >= 26.3
    public static boolean updateSign(ServerPlayer p, BlockPos pos, SignTextSlot slot, List<FilteredText> lines) {
    //#else
    //$$ public static boolean updateSign(ServerPlayer p, BlockPos pos, boolean slot, List<FilteredText> lines) {
    //#endif
        Session s = SIGNS.get(p);
        if (s == null || !s.pos().equals(pos)) return false;
        SIGNS.remove(p);
        if (s.level().isLoaded(pos) && s.level().getBlockEntity(pos) instanceof SignBlockEntity sign) sign.updateSignText(p, slot, lines);
        return true;
    }

    // ------------------------------------------------------------------ game-master blocks (R8, D395)

    /** The lattice command, structure, jigsaw or test block whose screen a player has open (server). */
    private static final WeakHashMap<ServerPlayer, Session> BLOCKS = new WeakHashMap<>();
    /** While a routed packet's vanilla handler runs framed (it is not routed again). */
    private static boolean routing;

    /** Blocks whose screen the client opens on its own and whose edits come back as a bare position. */
    public static boolean gameMasterBlock(@Nullable BlockEntity be) {
        //#if MC >= 1.21.2
        return be instanceof CommandBlockEntity || be instanceof StructureBlockEntity || be instanceof JigsawBlockEntity
                || be instanceof TestBlockEntity || be instanceof TestInstanceBlockEntity;
        //#else
        //$$ // (no test blocks before 1.21.5)
        //$$ return be instanceof CommandBlockEntity || be instanceof StructureBlockEntity || be instanceof JigsawBlockEntity;
        //#endif
    }

    /**
     * A block was used ({@code BlockStateBase.useWithoutItem}): a game-master block of a lattice level the player
     * is framed in becomes the one its screen edits; one of the world ends that (its edits stay the world's).
     */
    public static void used(Level level, Player player, BlockPos pos, InteractionResult result) {
        if (!(player instanceof ServerPlayer p) || level.isClientSide() || !result.consumesAction() || !gameMasterBlock(level.getBlockEntity(pos))) return;
        if (level instanceof LatticeLevel l && p.level() == l) BLOCKS.put(p, new Session(l, pos.immutable()));
        else BLOCKS.remove(p);
    }

    /**
     * {@code ServerPlayer.openCommandBlock} while framed in a lattice level: vanilla sent the command block's data
     * with a lattice position into the client's world; it goes to the client lattice level's command block, whose
     * screen the client opened itself (and refreshes on this data). True when handled.
     */
    public static boolean openCommandBlock(ServerPlayer p, CommandBlockEntity be) {
        if (!(p.level() instanceof LatticeLevel l) || be.getLevel() != l) return false;
        BlockPos pos = be.getBlockPos().immutable();
        BLOCKS.put(p, new Session(l, pos));
        LatticeChunkTracker.deliver(p, new gulliverblocks.network.LatticePayloads.BlockEntityData(LatticeChunkTracker.keyOf(l), pos.asLong(),
                net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE.getId(be.getType()), be.saveCustomOnly(l.registryAccess())));
        return true;
    }

    /** The lattice game-master block a player's screen edits, or null (self-test). */
    public static @Nullable BlockPos editingBlock(ServerPlayer p) {
        Session s = BLOCKS.get(p);
        return s == null ? null : s.pos();
    }

    /**
     * A command, structure, jigsaw or test block packet from a client (on the server thread): when it names the
     * lattice block the player opened, vanilla's {@code handler} runs again with the player framed in that
     * block's lattice level, where the position is that block's. True when it was one (the packet is consumed).
     */
    public static boolean route(ServerPlayer p, BlockPos pos, Runnable handler) {
        if (routing || p.level() instanceof LatticeLevel) return false;
        Session s = BLOCKS.get(p);
        if (s == null || !s.pos().equals(pos)) return false;
        if (!s.level().isLoaded(pos) || !gameMasterBlock(s.level().getBlockEntity(pos))) {
            BLOCKS.remove(p);
            return true; // never the world's block at the lattice position's numbers
        }
        routing = true;
        try {
            Hands.framed(p, s.level(), () -> {
                handler.run();
                return true;
            }, false);
        } finally {
            routing = false;
        }
        return true;
    }

    /**
     * {@code SignBlockEntity.playerIsTooFarAwayToEdit} for a sign of a lattice level, on either side: the editor
     * is found in the lattice's world (a lattice level has no players, so vanilla dropped the editor right away
     * and closed the client's screen) and measured in its frame units (D320). Null for signs of the world.
     */
    public static @Nullable Boolean tooFarToEdit(Level level, BlockPos pos, UUID id) {
        if (!(level instanceof FrameSpace space)) return null;
        Level world = space.parent();
        Player p = world == null ? null : world.getPlayerByUUID(id);
        if (p == null && world instanceof ServerLevel sl) p = LatticeEffects.testListener(sl, id);
        if (p == null) return true;
        Boolean in = Hands.menuInRange(p, level, pos, 4.0D);
        return in == null ? !p.isWithinBlockInteractionRange(pos, 4.0D) : !in;
    }
}
