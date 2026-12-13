package gulliverblocks.matter;

import gulliverblocks.api.Bodies;
import gulliverblocks.api.ItemScale;
import gulliverblocks.frame.ScaleFrame;
import gulliverblocks.hands.Aim;
import gulliverblocks.hands.Hands;
import gulliverblocks.hands.LatticeBlockHitResult;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PlaceOnWaterBlockItem;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.Objects;

/**
 * Items used on blocks across scales (DESIGN.md 9.3, 10.4, 12.2; round 3,
 * D151, D152).
 *
 * {@code useOn} items (flint and steel, bone meal, hoes, shovels, axes,
 * shears, dyes, ...) act in the finer of the item's and the hit block's
 * lattice, with the player framed there: a normal axe strips a 1/8 log; a
 * 1/8 flint and steel on a normal log lights a 1/8 fire on the log's slice,
 * a 1/8 bone meal reaches a normal plant through its slice (Appendix B).
 *
 * Items that aim for themselves and move matter (buckets, lily pads) act in
 * their own lattice: a 1/8 bucket takes and places 1/8 sources.
 */
public final class ItemUse {
    private ItemUse() {}

    /** While an aiming item is used in a frame: the player and what multiplies its block reach there. */
    private static @Nullable Player reaching;
    private static double reach = 1.0D;

    /** {@code Player.blockInteractionRange} inside {@link #use}: frame blocks instead of world blocks. */
    public static double reach(Player p, double range) {
        return p == reaching ? range * reach : range;
    }

    private static ServerLevel world(ServerPlayer p) {
        return (ServerLevel) p.level();
    }

    /** A point just inside the hit block of lattice k, behind its face. */
    private static Vec3 inside(Vec3 hit, Direction face, int k) {
        double d = Aim.nudge(k);
        return hit.subtract(face.getStepX() * d, face.getStepY() * d, face.getStepZ() * d);
    }

    /**
     * The held item on a lattice hit after the block itself passed: a block
     * item is placed in its lattice (9.3), anything else is used on the
     * block ({@link #useOn}). What is left in the hand keeps the item's scale.
     */
    public static InteractionResult held(ServerPlayer p, InteractionHand hand, LatticeBlockHitResult hit) {
        ItemStack stack = p.getItemInHand(hand);
        if (stack.isEmpty()) return InteractionResult.PASS;
        Item item = stack.getItem();
        int ki = ItemScale.of(stack);
        InteractionResult r = item instanceof BlockItem ? Hands.place(p, hand, hit) : useOn(p, hand, hit);
        keepScale(p, hand, item, ki);
        return r;
    }

    /** A scaled item on a block of the world, on vanilla's own path ({@code ServerPlayerGameMode.useItemOn}). */
    public static InteractionResult onWorldBlock(ServerPlayer p, InteractionHand hand, BlockHitResult hit) {
        BlockPos pos = hit.getBlockPos();
        return held(p, hand, new LatticeBlockHitResult(hit.getLocation(), hit.getDirection(), new Cell(0, pos.getX(), pos.getY(), pos.getZ()), hit.isInside()));
    }

    /** A container emptied or filled by a scaled item leaves a container of that scale (10.4). */
    private static void keepScale(ServerPlayer p, InteractionHand hand, Item was, int ki) {
        ItemStack now = p.getItemInHand(hand);
        if (ki != 0 && !now.isEmpty() && now.getItem() != was && ItemScale.of(now) == 0) p.setItemInHand(hand, ItemScale.with(now, ki));
    }

    /**
     * Vanilla's {@code ItemStack.useOn} for a non-block item on a lattice
     * hit, in the finer of the item's and the block's lattice (D151), with
     * the player framed there. The body must be able to use blocks of that
     * lattice (12.2) and the item (12.1, checked by the item laws).
     */
    public static InteractionResult useOn(ServerPlayer p, InteractionHand hand, LatticeBlockHitResult hit) {
        ItemStack stack = p.getItemInHand(hand);
        if (stack.isEmpty() || p.getCooldowns().isOnCooldown(stack)) return InteractionResult.PASS;
        ServerLevel world = world(p);
        LatticeWorld w = LatticeWorld.of(world);
        int ki = ItemScale.of(stack), kb = hit.lattice();
        // An item that makes an entity (a cart, an armor stand, a frame, a crystal, an egg) acts in its own lattice (D340):
        // the entity is the item's matter. A spawn egg on a spawner changes the spawner, at the spawner's lattice.
        // A brush moves no matter: it works on the block that is there, in its lattice (D533).
        int k = EntityItems.placesEntity(stack.getItem()) && !spawnerHit(w, stack, hit) ? ki
                : stack.getItem() instanceof net.minecraft.world.item.BrushItem ? kb : Math.min(ki, kb);
        if (k < w.minLattice() || k > w.maxLattice()) return InteractionResult.FAIL;
        if (!Hands.mayUse(p, k)) return InteractionResult.PASS;
        Cell cell = hit.cell();
        if (k != kb) {
            Vec3 in = inside(hit.getLocation(), hit.getDirection(), Math.min(k, kb));
            cell = Aim.containing(k, in.x, in.y, in.z);
        }
        ServerLevel level = k == 0 ? world : w.levelOrCreate(k, cell.x(), cell.y(), cell.z());
        if (level == null) return InteractionResult.FAIL;
        BlockPos pos = level instanceof LatticeLevel l ? l.levelPos(cell.x(), cell.y(), cell.z()) : new BlockPos(cell.x(), cell.y(), cell.z());
        Vec3 loc = level instanceof LatticeLevel l ? ScaleFrame.toFrame(l, hit.getLocation()) : hit.getLocation();
        BlockHitResult framedHit = new BlockHitResult(loc, hit.getDirection(), pos, hit.isInside());
        // the client predicts none of this (D282): the user hears its axe, hoe, shovel, flint and steel (D324)
        return gulliverblocks.lattice.LatticeEffects.unpredicted(p, () -> Hands.framed(p, level, () -> {
            UseOnContext context = new UseOnContext(p, hand, framedHit);
            if (!p.isCreative()) return stack.useOn(context);
            int count = stack.getCount();
            InteractionResult r = stack.useOn(context);
            stack.setCount(count);
            return r;
        }, InteractionResult.FAIL));
    }

    /** Items that aim for themselves and move matter between the hand and the world. */
    public static boolean aims(Item item) {
        return item instanceof BucketItem || item instanceof PlaceOnWaterBlockItem;
    }

    /** A spawn egg used on a spawner (or trial spawner) of the hit's own lattice. */
    private static boolean spawnerHit(LatticeWorld w, ItemStack stack, LatticeBlockHitResult hit) {
        if (!(stack.getItem() instanceof net.minecraft.world.item.SpawnEggItem)) return false;
        LatticeWorld.At at = w.at(hit.cell());
        return at != null && at.level().getBlockEntity(at.pos()) instanceof net.minecraft.world.level.Spawner;
    }

    /**
     * {@code ServerPlayerGameMode.useItem} for a scaled bucket or lily pad
     * (D152), boat or spawn egg (D340): vanilla's {@code use} with the player framed in the item's
     * lattice, so the item's own ray finds, takes and places content of its
     * own scale (a fine source out of a coarser one through its slice, P5).
     * Null when the item is not one of these (vanilla goes on).
     */
    public static @Nullable InteractionResult use(ServerPlayer p, ItemStack stack, InteractionHand hand) {
        int ki = ItemScale.of(stack);
        // boats and spawn eggs aim with their use too, and place their entity in their own lattice (D340)
        if (ki == 0 || stack.isEmpty() || !aims(stack.getItem()) && !EntityItems.aimsWithUse(stack.getItem()) || p.level() instanceof LatticeLevel) return null;
        if (p.isSpectator() || p.getCooldowns().isOnCooldown(stack)) return InteractionResult.PASS;
        ServerLevel world = world(p);
        LatticeWorld w = LatticeWorld.of(world);
        if (ki < w.minLattice() || ki > w.maxLattice()) return InteractionResult.FAIL;
        if (!Hands.mayUse(p, ki)) return InteractionResult.FAIL;
        Vec3 eye = p.getEyePosition();
        Cell at = Aim.containing(ki, eye.x, eye.y, eye.z);
        ServerLevel level = w.levelOrCreate(ki, at.x(), at.y(), at.z());
        if (level == null) return InteractionResult.FAIL;
        Item item = stack.getItem();
        int oldCount = stack.getCount(), oldDamage = stack.getDamageValue();
        Double test = Bodies.testSize(p);
        //#if MC >= 1.21.2
        InteractionResult result;
        reaching = p;
        reach = Math.scalb(test == null ? 1.0D : test, -ki);
        try {
            // scaled buckets aren't predicted (D273): the user hears them fill and empty (D324)
            result = gulliverblocks.lattice.LatticeEffects.unpredicted(p, () -> Hands.framed(p, level, () -> stack.use(level, p, hand), InteractionResult.FAIL));
        } finally {
            reaching = null;
            reach = 1.0D;
        }
        // as vanilla's useItem
        ItemStack held = result instanceof InteractionResult.Success success
                ? Objects.requireNonNullElse(success.heldItemTransformedTo(), p.getItemInHand(hand)) : p.getItemInHand(hand);
        //#else
        //$$ net.minecraft.world.InteractionResultHolder<ItemStack> holder;
        //$$ reaching = p;
        //$$ reach = Math.scalb(test == null ? 1.0D : test, -ki);
        //$$ try {
        //$$     // scaled buckets aren't predicted (D273): the user hears them fill and empty (D324)
        //$$     holder = gulliverblocks.lattice.LatticeEffects.unpredicted(p, () -> Hands.framed(p, level, () -> stack.use(level, p, hand),
        //$$             net.minecraft.world.InteractionResultHolder.fail(stack)));
        //$$ } finally {
        //$$     reaching = null;
        //$$     reach = 1.0D;
        //$$ }
        //$$ // as vanilla's useItem (before 1.21.2 the use answers the stack the hand holds afterwards)
        //$$ InteractionResult result = holder.getResult();
        //$$ ItemStack held = holder.getObject();
        //#endif
        if (held == stack && held.getCount() == oldCount && held.getDamageValue() == oldDamage) return result;
        if (stack != held) p.setItemInHand(hand, held);
        if (held.isEmpty()) p.setItemInHand(hand, ItemStack.EMPTY);
        keepScale(p, hand, item, ki);
        if (!p.isUsingItem()) p.inventoryMenu.sendAllDataToRemote();
        return result;
    }
}
