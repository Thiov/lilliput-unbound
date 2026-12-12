package gulliverblocks.matter;

import gulliverblocks.GBConfig;
import gulliverblocks.api.Bodies;
import gulliverblocks.api.ItemScale;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.BlockAttachedEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.item.ArmorStandItem;
import net.minecraft.world.item.BoatItem;
import net.minecraft.world.item.EndCrystalItem;
import net.minecraft.world.item.HangingEntityItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.LeadItem;
import net.minecraft.world.item.MinecartItem;
import net.minecraft.world.item.SpawnEggItem;

import java.lang.reflect.Method;

/**
 * Items that make entities, and the things they make, at their scale (round 6, D340-D344; part index 22).
 *
 * An entity-placing item acts in its own lattice (D340): a 1/8 boat item places a 1/8 boat (on 1/8 water, or on
 * normal water seen from its frame), a 1/8 minecart needs a 1/8 rail, a normal cart on a 1/8 rail is refused instead
 * of turning 1/8. What such a thing drops keeps its home lattice (D341): a 1/8 boat breaks into one 1/8 boat item; a
 * mob whose size is a lattice size drops the produce of its loot tables at that lattice (a 1/8 cow drops 1/8 beef)
 * instead of Gulliver's count scaling.
 */
public final class EntityItems {
    private EntityItems() {}

    /** Items whose use or useOn creates an entity at the clicked spot (D340): they act in their own lattice. */
    public static boolean placesEntity(Item item) {
        return item instanceof BoatItem || item instanceof MinecartItem || item instanceof ArmorStandItem || item instanceof SpawnEggItem
                || item instanceof EndCrystalItem || item instanceof HangingEntityItem || item instanceof LeadItem;
    }

    /** Entity-placing items that aim with their own {@code use} (a boat on water, a spawn egg on water): framed in their lattice. */
    public static boolean aimsWithUse(Item item) {
        return item instanceof BoatItem || item instanceof SpawnEggItem;
    }

    /** The home lattice of a thing exported from a lattice (its tag, D110), 0 for everything else. */
    public static int home(Entity e) {
        return e.entityTags().isEmpty() ? 0 : Exporter.home(e);
    }

    /**
     * The item a scaled thing leaves behind (D341): its own item (the boat, the cart, the frame, the painting, the armor
     * stand) at its home lattice. Stacks that already carry a scale (contents, a framed item) keep it.
     */
    public static ItemStack stamp(Entity e, ItemStack stack) {
        int k = home(e);
        if (k == 0 || stack.isEmpty() || ItemScale.of(stack) != 0) return stack;
        return ItemScale.with(stack, k);
    }

    /**
     * {@code Block.popResource(level, pos, stack)} for something a thing drops from its own block (an armor stand's
     * item and what it wore): a scaled thing drops at its own position with vanilla's offsets from its block in its
     * units (round 7, D378), a normal one exactly as vanilla.
     */
    public static void popAtScale(Entity e, net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, ItemStack stack) {
        int k = home(e);
        if (k == 0) {
            net.minecraft.world.level.block.Block.popResource(level, pos, stack);
            return;
        }
        if (!(level instanceof net.minecraft.server.level.ServerLevel sl) || stack.isEmpty()
                || !sl.getGameRules().get(net.minecraft.world.level.gamerules.GameRules.BLOCK_DROPS)) return;
        double s = Math.scalb(1.0D, k);
        net.minecraft.core.BlockPos own = e.blockPosition();
        net.minecraft.util.RandomSource r = level.getRandom();
        double x = e.getX() + (pos.getX() - own.getX()) * s + net.minecraft.util.Mth.nextDouble(r, -0.25D, 0.25D) * s;
        double y = e.getY() + (pos.getY() - own.getY() + 0.5D) * s + net.minecraft.util.Mth.nextDouble(r, -0.25D, 0.25D) * s
                - net.minecraft.world.entity.EntityTypes.ITEM.getHeight() / 2.0D * s;
        double z = e.getZ() + (pos.getZ() - own.getZ()) * s + net.minecraft.util.Mth.nextDouble(r, -0.25D, 0.25D) * s;
        DropVelocity.begin(e); // its speed in its units too (D436)
        try {
            net.minecraft.world.entity.item.ItemEntity item = new net.minecraft.world.entity.item.ItemEntity(level, x, y, z, stack);
            item.setDefaultPickUpDelay();
            level.addFreshEntity(item);
        } finally {
            DropVelocity.end();
        }
    }

    /** Self-test probe: the world power of the last end crystal explosion (D342). */
    public static float lastCrystalPower = Float.NaN;

    /** The things drawn, boxed and synced at their home lattice's size on the client (D343). */
    public static boolean drawnAtScale(Entity e) {
        return e instanceof AbstractBoat || e instanceof AbstractMinecart || e instanceof EndCrystal || e instanceof BlockAttachedEntity;
    }

    /**
     * Gives a thing its home lattice where only the lattice is known (the client, D343): the tag, then its box from it
     * (a hanging thing's from its lattice block position, which its add packet named; anything else's dimensions).
     */
    public static void applyHome(Entity e, int k) {
        for (String t : java.util.List.copyOf(e.entityTags())) if (t.startsWith(Exporter.HOME)) e.removeTag(t);
        if (k != 0) e.addTag(Exporter.HOME + k);
        if (e instanceof BlockAttachedEntity) ((gulliverblocks.mixin.BlockAttachedEntityAccessorR6E) e).gb$r6eRecalculateBox();
        else e.refreshDimensions();
    }

    // ------------------------------------------------------------------ mob loot (D341)

    /**
     * The lattice whose produce a mob's loot tables give (D341): its size's lattice when the size is one (2^k for an
     * enabled k other than 0, as a 1/8 cow), else 0 (sizes between lattices keep Gulliver's count scaling).
     */
    public static int lootLattice(LivingEntity mob) {
        if (mob instanceof Player || mob instanceof ArmorStand) return 0;
        double size = Bodies.size(mob);
        if (!(size > 0.0D)) return 0;
        double l = Math.log(size) / Math.log(2.0D);
        int k = (int) Math.round(l);
        if (k == 0 || Math.abs(l - k) > 1.0E-3D) return 0;
        if (k < GBConfig.INSTANCE.minLattice || k > GBConfig.INSTANCE.maxLattice) return 0;
        return k;
    }

    /** A loot stack of a mob of lattice k: stamped k; Gulliver's count scaling for this roll is switched off. */
    public static ItemStack loot(int k, ItemStack stack) {
        if (k == 0 || stack.isEmpty() || ItemScale.of(stack) != 0) return stack;
        gulliverNoCount();
        return ItemScale.with(stack, k);
    }

    private static Method gulliverEnd;
    private static boolean lookedEnd;

    /**
     * Gulliver's {@code LootScaling} changes how many items a sized mob drops while its window is open; the items of the
     * mob's lattice are already the same amount of matter (DESIGN 11.4), so the window is closed for this roll.
     */
    private static void gulliverNoCount() {
        if (!lookedEnd) {
            lookedEnd = true;
            try {
                gulliverEnd = Class.forName("gulliver.common.LootScaling").getMethod("end");
            } catch (ReflectiveOperationException | LinkageError e) {
                gulliverEnd = null;
            }
        }
        Method m = gulliverEnd;
        if (m == null) return;
        try {
            m.invoke(null);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // Gulliver without the window: nothing to switch off
        }
    }
}
