package gulliverblocks.hands;

import gulliverblocks.api.Bodies;
import gulliverblocks.api.ItemScale;
import gulliverblocks.init.GBComponents;
import gulliverblocks.item.WandItem;
import gulliverblocks.item.WandState;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.LatticeOctree;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * The Lattice Wand's work on the server (DESIGN.md 25.1, D303): placing the loaded block at the
 * dial's size (its volume is taken from the wand), and resizing the holder or a mob to the dial's
 * size through Gulliver, for charges per step. Loading and unloading happen in the inventory (WandItem).
 */
public final class Wand {
    /** Charges per Gulliver step: the holder, a mob. */
    public static final float SELF_COST = 4.0F, MOB_COST = 2.0F;

    private Wand() {}

    /** The lattice the wand works at for this holder: the dial, or the holder's own lattice when unset. */
    public static int dial(ServerPlayer p, LatticeWorld w, WandState s) {
        int k = s.dialSet() ? s.dial() : Hands.bodyLattice(p, w);
        return Math.max(w.minLattice(), Math.min(w.maxLattice(), k));
    }

    /** Use on a block face: one block of the loaded type at the dial's size, beside the face. */
    public static InteractionResult place(ServerPlayer p, LatticeWorld w, ItemStack stack, LatticeBlockHitResult hit) {
        WandState s = WandItem.state(stack);
        if (s.block().isEmpty()) return refuse(p, "empty");
        Block block = BuiltInRegistries.BLOCK.getValue(Identifier.parse(s.block()));
        int k = dial(p, w, s);
        long units = WandState.units(k);
        if (s.volume() < units) return refuse(p, "not_enough", block.getName(), LatticeOctree.scaleName(k));
        Vec3 n = new Vec3(hit.getDirection().getStepX(), hit.getDirection().getStepY(), hit.getDirection().getStepZ());
        Vec3 out = hit.getLocation().add(n.scale(Aim.nudge(Math.min(k, hit.lattice()))));
        BlockPos worldPos = BlockPos.containing(out);
        if (!p.mayBuild() || !w.level().mayInteract(p, worldPos)) return InteractionResult.FAIL;
        Cell to = Aim.containing(k, out.x, out.y, out.z);
        BlockState state = block.defaultBlockState();
        if (w.place(k, to.x(), to.y(), to.z(), state, false) != null) return refuse(p, "room", LatticeOctree.scaleName(k));
        stack.set(GBComponents.WAND, s.withVolume(s.block(), s.volume() - units));
        SoundType sound = state.getSoundType();
        LatticeWorld.At at = w.at(to);
        if (at != null) {
            // vanilla's place sound in the block's own lattice level, as a hand placement plays it: the lattice forwards it
            // to each listener scaled for its size (D288), so a 1/8 player hears its 1/8 block like a normal one (owner, D401)
            at.level().playSound(null, at.pos(), sound.getPlaceSound(), SoundSource.BLOCKS,
                    (sound.getVolume() + 1.0F) / 2.0F, sound.getPitch() * 0.8F);
        } else {
            double size = Math.scalb(1.0D, k);
            w.level().playSound(null, out.x, out.y, out.z, sound.getPlaceSound(), SoundSource.BLOCKS,
                    (float) ((sound.getVolume() + 1.0F) / 2.0F * size), (float) (sound.getPitch() * 0.8F / Math.sqrt(size)));
        }
        return InteractionResult.SUCCESS_SERVER;
    }

    /** Sneak + use in the air: the holder to the dial's size. */
    public static InteractionResult resizeSelf(ServerPlayer p, LatticeWorld w, ItemStack stack) {
        return resize(p, w, stack, p, SELF_COST);
    }

    /** Use on a mob: the mob to the dial's size. */
    public static InteractionResult resizeMob(ServerPlayer p, LatticeWorld w, ItemStack stack, LivingEntity mob) {
        return resize(p, w, stack, mob, MOB_COST);
    }

    private static InteractionResult resize(ServerPlayer p, LatticeWorld w, ItemStack stack, LivingEntity body, float cost) {
        if (!Bodies.canResize()) return refuse(p, "no_gulliver");
        WandState s = WandItem.state(stack);
        // where Gulliver is taking the body (its destination, not the size mid-animation: a second click while
        // it still grows or shrinks must not overshoot)
        int k = dial(p, w, s), now = Bodies.latticeFor(Bodies.destSize(body));
        if (now == k) return refuse(p, "already", LatticeOctree.scaleName(k));
        // straight to the dial's size in one use (owner, play-test 5), one Gulliver step per power of two, each
        // for its charges; as far as the charges reach
        int steps = Math.min(Math.abs(k - now), (int) Math.floor(s.charges() / cost + 1e-4F));
        if (steps < 1) return refuse(p, "no_charges", (int) Math.ceil(cost));
        int done = 0;
        while (done < steps && Bodies.resizeStep(body, k > now)) done++;
        if (done == 0) return InteractionResult.FAIL;
        stack.set(GBComponents.WAND, s.withCharges(s.charges() - cost * done));
        return InteractionResult.SUCCESS_SERVER;
    }

    /** The dial packet (sneak + scroll): one step up or down from where it is. */
    public static void turnDial(ServerPlayer p, int delta) {
        ItemStack stack = p.getMainHandItem();
        if (!(stack.getItem() instanceof WandItem) || delta == 0) return;
        LatticeWorld w = LatticeWorld.of((net.minecraft.server.level.ServerLevel) p.level());
        WandState s = WandItem.state(stack);
        int k = Math.max(w.minLattice(), Math.min(w.maxLattice(), dial(p, w, s) + Integer.signum(delta)));
        stack.set(GBComponents.WAND, s.withDial(k));
        long left = WandState.units(k) == 0 ? 0 : s.volume() / WandState.units(k);
        p.sendOverlayMessage(Component.translatable("item.lilliput_unbound.lattice_wand.size", LatticeOctree.scaleName(k), left));
    }

    private static InteractionResult refuse(ServerPlayer p, String why, Object... args) {
        p.sendOverlayMessage(Component.translatable("item.lilliput_unbound.lattice_wand." + why, args).withStyle(ChatFormatting.RED));
        return InteractionResult.FAIL;
    }
}
