package gulliverblocks.client;

import gulliverblocks.GulliverBlocks;
import gulliverblocks.hands.Hands;
import gulliverblocks.hands.LatticeAction;
import gulliverblocks.hands.LatticeBlockHitResult;
import gulliverblocks.item.WandItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The client's side of hands on lattice blocks (DESIGN.md 9, 15): what
 * vanilla's attack and use code does with the crosshair hit goes to the
 * server as {@link LatticeAction} packets instead of vanilla's packets
 * when the hit is a lattice block (or a block of the world this body
 * chips, sweeps or cuts).
 *
 * Mining is server-driven (D123): the client says what it holds the
 * button on and when it lets go; the server advances the action, shows the
 * crack (P1 draws it) and breaks the block. Using is predicted the way
 * vanilla predicts it, by running the block's use on the client lattice
 * level, so doors swing at once and "nothing happened" still lets the held
 * item be used in the air.
 *
 * Nothing here was run in a client (owner rule); see docs/status/P4.md.
 */
public final class LatticeHandsClient {
    /** Vanilla's pause between two blocks while the button is held. */
    private static final int DELAY = 5;

    private static @Nullable LatticeBlockHitResult mining;
    private static @Nullable ClientLevel miningIn;
    private static int delay;
    /** Ticks of the current held mining: vanilla's hit sound and crack particle every fourth (D272). */
    private static int miningTicks;

    /** The hit effects of the block being mined, in its client level (vanilla's {@code addBreakingBlockEffects}). */
    private static void hitEffects(LatticeBlockHitResult hit) {
        LatticeTargeting.Where w = LatticeTargeting.where(hit.cell());
        if (w != null && w.level() instanceof ClientLatticeLevel l) l.addBreakingBlockEffects(w.pos(), hit.getDirection(), true);
    }

    private LatticeHandsClient() {}

    /** START_MINING packets sent (the player scenario counts restarts of one held mining action). */
    public static int startsSent;

    private static boolean available() {
        return LatticeAction.sender().available();
    }

    private static void send(int action, LatticeBlockHitResult hit, InteractionHand hand) {
        LatticeAction.sender().send(LatticeAction.of(action, hit, hand));
    }

    // ------------------------------------------------------------------ mining

    /**
     * MultiPlayerGameMode.startDestroyBlock / continueDestroyBlock: null
     * leaves the click to vanilla, else the value to return (true swings
     * the arm).
     */
    public static @Nullable Boolean attack(BlockPos pos, boolean start) {
        Minecraft mc = Minecraft.getInstance();
        LatticeBlockHitResult hit = available() ? LatticeTargeting.actionTarget(mc.hitResult, pos) : null;
        if (mining != null && miningIn != mc.level) mining = null;
        if (hit == null) {
            release();
            // A marker presents lattice content and is never mined itself (D281): no vanilla prediction on it
            // (creative used to "break" it on the client, with the marker's particles).
            if (mc.level != null && gulliverblocks.block.LatticeMarkerBlock.is(mc.level.getBlockState(pos))) return false;
            return null;
        }
        if (mc.gameMode == null || mc.gameMode.getPlayerMode() == GameType.SPECTATOR) return false;
        if (start) delay = 0;
        if (mining != null && mining.cell().equals(hit.cell())) {
            if (!mc.gameMode.getPlayerMode().isCreative() && ++miningTicks % 4 == 0) hitEffects(mining);
            return true;
        }
        if (delay > 0) {
            delay--;
            return true;
        }
        // another block than before while the button is held: vanilla's pause, then the next one
        boolean next = mining != null;
        release();
        if (next && !start) {
            delay = DELAY;
            return true;
        }
        mining = hit;
        miningIn = mc.level;
        miningTicks = 0;
        startsSent++;
        send(LatticeAction.START_MINING, hit, InteractionHand.MAIN_HAND);
        if (!mc.gameMode.getPlayerMode().isCreative()) {
            clientAttack(hit);
            hitEffects(hit);
        }
        if (mc.gameMode.getPlayerMode().isCreative()) delay = DELAY;
        return true;
    }

    /**
     * Vanilla's client runs the block's attack when mining starts (redstone ore sparkles and lights at once); the
     * server runs it too (Hands.attack, D323).
     */
    private static void clientAttack(LatticeBlockHitResult hit) {
        LatticeTargeting.Where w = LatticeTargeting.where(hit.cell());
        LocalPlayer player = Minecraft.getInstance().player;
        if (w == null || player == null || w.state().isAir() || gulliverblocks.block.LatticeMarkerBlock.is(w.state())) return;
        try {
            w.state().attack(w.level(), w.pos(), player);
        } catch (RuntimeException e) {
            GulliverBlocks.LOGGER.warn("Predicting the attack on {} in lattice {} failed: {}", w.state(), hit.lattice(), e.toString());
        }
    }

    /** MultiPlayerGameMode.stopDestroyBlock (the button was let go, or the crosshair left every block). */
    public static void release() {
        if (mining == null) return;
        LatticeBlockHitResult was = mining;
        mining = null;
        if (miningIn == Minecraft.getInstance().level && available()) send(LatticeAction.ABORT_MINING, was, InteractionHand.MAIN_HAND);
        miningIn = null;
    }

    /** The server broke (or changed) the block being mined: the next click starts anew. */
    public static void tick() {
        if (mining == null) return;
        LatticeTargeting.Where w = LatticeTargeting.where(mining.cell());
        if (miningIn != Minecraft.getInstance().level || w == null || w.state().isAir()) {
            mining = null;
            miningIn = null;
            delay = DELAY;
        }
    }

    // ------------------------------------------------------------------ using

    /** MultiPlayerGameMode.useItemOn: null leaves the click to vanilla, else the result. */
    public static @Nullable InteractionResult use(LocalPlayer player, InteractionHand hand, BlockHitResult blockHit) {
        if (!available()) return blockHit instanceof LatticeBlockHitResult ? InteractionResult.PASS : null;
        ItemStack stack = player.getItemInHand(hand);
        boolean wand = stack.getItem() instanceof WandItem;
        LatticeBlockHitResult hit;
        if (blockHit instanceof LatticeBlockHitResult h) hit = h;
        else if (wand && blockHit.getType() == BlockHitResult.Type.BLOCK) hit = LatticeTargeting.ofWorld(blockHit);
        else return null;
        Minecraft mc = Minecraft.getInstance();
        if (mc.gameMode == null || mc.gameMode.getPlayerMode() == GameType.SPECTATOR) return InteractionResult.PASS;
        send(LatticeAction.USE, hit, hand);
        if (wand) return InteractionResult.SUCCESS;
        InteractionResult predicted = predict(player, hand, hit);
        if (predicted != null) return predicted;
        // the arm swings; the place sound is the server's, heard only when it placed the block (D397)
        if (stack.getItem() instanceof BlockItem && !player.getCooldowns().isOnCooldown(stack)) return InteractionResult.SUCCESS;
        return InteractionResult.PASS;
    }

    /**
     * A sound the server sent ({@code ClientboundSoundPacket}, client thread): place sounds are counted. Since
     * D397 the client predicts no place sound for blocks the server places in a lattice; the server plays it to
     * the placer too, only when the placement was accepted (D282's sound, server-confirmed).
     */
    public static void heard(net.minecraft.core.Holder<net.minecraft.sounds.SoundEvent> sound) {
        if (sound.value().location().getPath().endsWith(".place")) placeSounds++;
    }

    /** Place sounds heard from the server (the player scenario checks them). */
    public static int placeSounds;

    /** Vanilla's client-side block use, on the client lattice level; null when the block passes. */
    private static @Nullable InteractionResult predict(LocalPlayer player, InteractionHand hand, LatticeBlockHitResult hit) {
        LatticeTargeting.Where w = LatticeTargeting.where(hit.cell());
        if (w == null) return null;
        BlockState state = w.state();
        boolean hands = !player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty();
        if ((player.isSecondaryUseActive() && hands) || !Hands.mayOperate(player, state, hit.lattice())) return null;
        Vec3 l = hit.getLocation();
        LatticeTransform t = w.transform();
        Vec3 at = t == null ? l : new Vec3(t.toLevelX(l.x), t.toLevelY(l.y), t.toLevelZ(l.z));
        BlockHitResult levelHit = new BlockHitResult(at, hit.getDirection(), w.pos(), hit.isInside());
        try {
            //#if MC >= 1.21.2
            InteractionResult itemUse = state.useItemOn(player.getItemInHand(hand), w.level(), player, hand, levelHit);
            if (itemUse.consumesAction()) return itemUse;
            if (itemUse instanceof InteractionResult.TryEmptyHandInteraction && hand == InteractionHand.MAIN_HAND) {
            //#elif MC < 1.20.5
            //$$ InteractionResult blockUse = gulliverblocks.version.classic.BlockUse.use(state, w.level(), player, hand, levelHit);
            //$$ if (blockUse.consumesAction()) return blockUse;
            //#else
            //$$ net.minecraft.world.ItemInteractionResult itemUse = state.useItemOn(player.getItemInHand(hand), w.level(), player, hand, levelHit);
            //$$ if (itemUse.consumesAction()) return itemUse.result();
            //$$ if (itemUse == net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION && hand == InteractionHand.MAIN_HAND) {
            //#endif
            //#if MC >= 1.20.5
                InteractionResult use = state.useWithoutItem(w.level(), player, levelHit);
                if (use.consumesAction()) return use;
            }
            //#endif
        } catch (RuntimeException e) {
            GulliverBlocks.LOGGER.warn("Predicting the use of {} in lattice {} failed: {}", state, hit.lattice(), e.toString());
            return InteractionResult.SUCCESS;
        }
        return null;
    }
}
