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
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignTextSlot;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Editing screens of lattice blocks (D321). A sign's editor opens while the player is framed in the sign's
 * lattice level (Hands.use), so vanilla's open-editor packet named a lattice position the client looked up in
 * its world, and the text the client sent back was looked up in the server's world: lost. The editor opens on
 * the client lattice level's sign, and the update of the sign the player was given goes to its lattice level.
 */
public final class LatticeScreens {
    private LatticeScreens() {}

    /** The lattice sign a player's editor is open on (server). */
    private record Session(LatticeLevel level, BlockPos pos) {
    }

    private static final WeakHashMap<ServerPlayer, Session> SIGNS = new WeakHashMap<>();

    /** {@code ServerPlayer.openTextEdit} while framed in a lattice level: opens the client's editor on that sign. True when handled. */
    public static boolean openSign(ServerPlayer p, SignBlockEntity sign, SignTextSlot slot) {
        if (!(p.level() instanceof LatticeLevel l) || sign.getLevel() != l) return false;
        BlockPos pos = sign.getBlockPos().immutable();
        SIGNS.put(p, new Session(l, pos));
        // what vanilla's block update before the editor is for: the client edits the text the sign has now
        LatticeChunkTracker.sendBlockEntity(p, l, pos);
        LatticeChunkTracker.deliver(p, new EffectPayloads.SignEditor(LatticeChunkTracker.keyOf(l), pos.asLong(), slot == SignTextSlot.FRONT));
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
    public static boolean updateSign(ServerPlayer p, BlockPos pos, SignTextSlot slot, List<FilteredText> lines) {
        Session s = SIGNS.get(p);
        if (s == null || !s.pos().equals(pos)) return false;
        SIGNS.remove(p);
        if (s.level().isLoaded(pos) && s.level().getBlockEntity(pos) instanceof SignBlockEntity sign) sign.updateSignText(p, slot, lines);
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
