package gulliverblocks.debug;

import com.mojang.authlib.GameProfile;
import gulliverblocks.api.Bodies;
import gulliverblocks.api.ItemScale;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.matter.EntityItems;
import gulliverblocks.matter.Exporter;
import gulliverblocks.matter.ItemUse;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RangedBowAttackGoal;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.LeashFenceKnotEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.skeleton.AbstractSkeleton;
import net.minecraft.world.entity.monster.zombie.Drowned;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Round 7 entities (D375-D378), part index 27: a skeleton made in a 1/8 lattice holds a 1/8 bow, shoots 1/8 arrows and
 * drops its 1/8 bow (D375); an item more than 8 times a mob is inert in its hands: no bow goal, no shot, no sword
 * damage, no trident (D376); the lead of a leash broken from a 1/8 knot and of a 1/8 lead on a mob is 1/8 (D377); a
 * 1/8 spawn egg works on normal water; a 1/8 armor stand drops what it wore at its own position (D378).
 */
public final class SelfTestEntitiesR7 implements SelfTestPart {
    private static final int OX = SelfTestPart.origin(27), OY = 104, OZ = SelfTestPart.origin(27);
    private static final int K = -3;
    private static final BlockPos POOL = new BlockPos(OX + 4, OY, OZ + 2);
    /** The 1/8 fence for the knot: a fine cell on the floor of world cell (OX + 10, OY, OZ + 2). */
    private static final int FX = ((OX + 10) << 3) + 4, FY = OY << 3, FZ = ((OZ + 2) << 3) + 4;

    private ServerPlayer tiny, normal;
    private Mob zBare, zOk, zBig;
    private Pig pBare, pOk, pBig;
    private final List<Entity> made = new ArrayList<>();
    private int ranAt = -1;

    /** Whether the entities of every chunk of the area are loaded and ticking (lookups see what is added there). */
    private static boolean ready(ServerLevel world) {
        for (int x = OX - 2; x <= OX + 44 + 15; x += 16)
            for (int z = OZ - 2; z <= OZ + 12 + 15; z += 16)
                if (!world.areEntitiesActuallyLoadedAndTicking(new net.minecraft.world.level.ChunkPos(Math.min(x, OX + 44) >> 4, Math.min(z, OZ + 12) >> 4)))
                    return false;
        return true;
    }

    @Override
    public String name() {
        return "R7 entities";
    }

    private static void check(boolean ok, String what) {
        SelfTest.check(ok, "R7 entities: " + what);
    }

    private static ServerPlayer player(MinecraftServer server, ServerLevel world, String name) {
        ServerPlayer p = new ServerPlayer(server, world, new GameProfile(UUID.nameUUIDFromBytes(("gulliver_blocks_r7e_" + name).getBytes()), "gb_r7e_" + name),
                ClientInformation.createDefault()) {
            @Override
            public void sendSystemMessage(Component message, boolean overlay) {
            }
        };
        p.setPos(OX + 0.5D, OY, OZ + 0.5D);
        return p;
    }

    private static ItemStack at(Item item, int k) {
        return ItemScale.with(new ItemStack(item), k);
    }

    private static <T extends Entity> List<T> near(ServerLevel world, Class<T> type, Vec3 at, double r) {
        return world.getEntitiesOfClass(type, new AABB(at, at).inflate(r));
    }

    private static String items(List<ItemEntity> l) {
        StringBuilder b = new StringBuilder();
        for (ItemEntity e : l) b.append(e.getItem()).append(" k=").append(ItemScale.of(e.getItem())).append(" at ").append(e.position()).append("; ");
        return b.toString();
    }

    /** A world mob for the holding-law stations: 1/8 by the test size, no AI, added to the world. */
    private <T extends Mob> T mob(ServerLevel world, net.minecraft.world.entity.EntityType<T> type, double x, double z, double size) {
        T m = type.create(world, EntitySpawnReason.COMMAND);
        m.snapTo(x, OY, z, 0.0F, 0.0F);
        m.setNoAi(true);
        if (size != 1.0D) Bodies.setTestSize(m, size);
        world.addFreshEntity(m);
        made.add(m);
        return m;
    }

    @Override
    public void place(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        // starts at tick 20 like part 22: forcing chunks at tick 0 disturbs P5's tick-1 export checks
        if (tick == 20) {
            SelfTest.forceArea(world, OX - 2, OZ - 2, OX + 44, OZ + 12, true);
            BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
            for (int x = OX - 2; x <= OX + 44; x++)
                for (int z = OZ - 2; z <= OZ + 12; z++)
                    for (int y = OY - 1; y <= OY + 4; y++)
                        world.setBlock(m.set(x, y, z), y == OY - 1 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            for (int dx = -1; dx <= 1; dx++)
                for (int dz = -1; dz <= 1; dz++)
                    if (dx != 0 || dz != 0) world.setBlock(POOL.offset(dx, 0, dz), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
            world.setBlock(POOL, Blocks.WATER.defaultBlockState(), Block.UPDATE_CLIENTS);
            tiny = player(server, world, "tiny");
            normal = player(server, world, "normal");
        } else if (tick == 21) {
            check(w.place(K, FX, FY, FZ, Blocks.OAK_FENCE.defaultBlockState(), false) == null, "place the 1/8 fence");
            SelfTest.settle(w);
        } else if (ranAt < 0 && tick >= 30 && tick <= 200 && (ready(world) || tick == 200)) {
            // the stations find what they made by looking it up: the forced chunks' entities must be loaded (on a
            // loaded machine, or with Gulliver, that can take longer than ten ticks)
            ranAt = tick;
            check(ready(world), "the area's entities are loaded and ticking (tick " + tick + ")");
            Bodies.setTestSize(tiny, 0.125D);
            latticeSkeleton(world, w);
            tooBigLaunchers(world);
            meleeSetup(world);
            leads(world, w);
            spawnEgg(world);
            armorStand(world);
        } else if (ranAt >= 0 && tick == ranAt + 4) {
            meleeAttacks(world);
        } else if (tick == 240) {
            Bodies.setTestSize(tiny, null);
            for (Entity e : made) if (!e.isRemoved()) e.discard();
            made.clear();
            AABB area = new AABB(OX - 4, OY - 2, OZ - 4, OX + 46, OY + 8, OZ + 14);
            for (Entity e : world.getEntitiesOfClass(Entity.class, area, e -> !(e instanceof net.minecraft.world.entity.player.Player))) e.discard();
            SelfTest.forceArea(world, OX - 2, OZ - 2, OX + 44, OZ + 12, false);
        }
    }

    // ------------------------------------------------------------------ D375: a lattice-made skeleton's gear

    private void latticeSkeleton(ServerLevel world, LatticeWorld w) {
        Vec3 at = new Vec3(OX + 16.5D, OY, OZ + 2.5D);
        LatticeLevel fine = w.levelOrCreate(K, (OX + 16) << 3, (OZ + 2) << 3);
        if (fine == null) {
            check(false, "the 1/8 lattice level for the skeleton");
            return;
        }
        Vec3 lp = Exporter.toLevel(fine, at);
        AbstractSkeleton inside = (AbstractSkeleton) EntityTypes.SKELETON.create(fine, EntitySpawnReason.SPAWNER);
        inside.snapTo(lp.x, lp.y, lp.z, 0.0F, 0.0F);
        inside.finalizeSpawn(fine, fine.getCurrentDifficultyAt(BlockPos.containing(lp)), EntitySpawnReason.SPAWNER, null);
        boolean bornWithBow = inside.getMainHandItem().is(Items.BOW) && ItemScale.of(inside.getMainHandItem()) == 0;
        fine.addFreshEntity(inside);
        Entity e = Exporter.exportedAs(inside);
        if (!(e instanceof AbstractSkeleton skel)) {
            check(false, "a skeleton made in the 1/8 lattice is exported (" + e + ")");
            return;
        }
        made.add(skel);
        skel.setNoAi(true);
        ItemStack bow = skel.getMainHandItem();
        check(bornWithBow && bow.is(Items.BOW) && ItemScale.of(bow) == K && Math.abs(Bodies.size(skel) - 0.125D) < 1.0E-6D,
                "a skeleton made in a 1/8 lattice holds a 1/8 bow in the world (" + bornWithBow + ", " + bow + " k=" + ItemScale.of(bow) + ", size " + Bodies.size(skel) + ")");

        Pig target = mob(world, EntityTypes.PIG, OX + 20.5D, OZ + 2.5D, 1.0D);
        List<AbstractArrow> before = near(world, AbstractArrow.class, skel.position(), 2.0D);
        skel.performRangedAttack(target, 1.0F);
        List<AbstractArrow> arrows = near(world, AbstractArrow.class, skel.position(), 2.0D);
        arrows.removeAll(before);
        AbstractArrow a = arrows.size() == 1 ? arrows.get(0) : null;
        check(a != null && Exporter.home(a) == K && ItemScale.of(a.getPickupItemStackOrigin()) == K,
                "its shot is one 1/8 arrow (" + arrows + (a == null ? "" : ", home " + Exporter.home(a) + ", pickup k=" + ItemScale.of(a.getPickupItemStackOrigin())) + ")");
        arrows.forEach(Entity::discard);

        skel.setGuaranteedDrop(EquipmentSlot.MAINHAND);
        Vec3 died = skel.position();
        skel.hurtServer(world, world.damageSources().generic(), 1000.0F);
        List<ItemEntity> d = near(world, ItemEntity.class, died, 1.0D);
        boolean fineBow = d.stream().anyMatch(i -> i.getItem().is(Items.BOW) && ItemScale.of(i.getItem()) == K);
        boolean noNormal = d.stream().noneMatch(i -> ItemScale.of(i.getItem()) == 0);
        check(fineBow && noNormal, "it drops its 1/8 bow, and nothing of normal size (" + items(d) + ")");
        d.forEach(Entity::discard);
    }

    // ------------------------------------------------------------------ D376: too big for a mob's hands

    private void tooBigLaunchers(ServerLevel world) {
        Pig target = mob(world, EntityTypes.PIG, OX + 26.5D, OZ + 2.5D, 1.0D);

        AbstractSkeleton big = mob(world, EntityTypes.SKELETON, OX + 24.5D, OZ + 6.5D, 0.125D);
        big.setItemSlot(EquipmentSlot.MAINHAND, at(Items.BOW, 1));
        big.reassessWeaponGoal();
        boolean melee = big.getGoalSelector().getAvailableGoals().stream().anyMatch(g -> g.getGoal() instanceof MeleeAttackGoal);
        boolean bowGoal = big.getGoalSelector().getAvailableGoals().stream().anyMatch(g -> g.getGoal() instanceof RangedBowAttackGoal);
        check(!big.isHolding(Items.BOW) && big.getWeaponItem().isEmpty() && melee && !bowGoal,
                "a 1/8 skeleton with a 2x bow (16 times its size) doesn't hold it as a bow: no weapon, melee goal (" + big.isHolding(Items.BOW) + ", "
                        + big.getWeaponItem() + ", melee " + melee + ", bow goal " + bowGoal + ")");
        check(shots(world, big, target) == 0, "its 2x bow shoots nothing");

        AbstractSkeleton ok = mob(world, EntityTypes.SKELETON, OX + 24.5D, OZ + 9.5D, 0.125D);
        ok.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
        ok.reassessWeaponGoal();
        boolean okBow = ok.getGoalSelector().getAvailableGoals().stream().anyMatch(g -> g.getGoal() instanceof RangedBowAttackGoal);
        check(ok.isHolding(Items.BOW) && okBow && shots(world, ok, target) == 1,
                "a 1/8 skeleton with a normal bow (8 times its size) holds and shoots it (" + ok.isHolding(Items.BOW) + ", bow goal " + okBow + ")");

        Drowned drowned = mob(world, EntityTypes.DROWNED, OX + 28.5D, OZ + 9.5D, 0.125D);
        drowned.setItemSlot(EquipmentSlot.MAINHAND, at(Items.TRIDENT, 1));
        check(shots(world, drowned, target) == 0, "a 1/8 drowned doesn't throw a 2x trident");
    }

    /** Projectiles a ranged mob's attack adds next to it (and removes them again). */
    private static int shots(ServerLevel world, net.minecraft.world.entity.monster.RangedAttackMob shooter, LivingEntity target) {
        Entity self = (Entity) shooter;
        List<Projectile> before = near(world, Projectile.class, self.position(), 3.0D);
        shooter.performRangedAttack(target, 1.0F);
        List<Projectile> after = near(world, Projectile.class, self.position(), 3.0D);
        after.removeAll(before);
        after.forEach(Entity::discard);
        return after.size();
    }

    private void meleeSetup(ServerLevel world) {
        zBare = mob(world, EntityTypes.ZOMBIE, OX + 32.5D, OZ + 2.5D, 0.125D);
        zOk = mob(world, EntityTypes.ZOMBIE, OX + 32.5D, OZ + 5.5D, 0.125D);
        zOk.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        zBig = mob(world, EntityTypes.ZOMBIE, OX + 32.5D, OZ + 8.5D, 0.125D);
        zBig.setItemSlot(EquipmentSlot.MAINHAND, at(Items.IRON_SWORD, 1));
        pBare = mob(world, EntityTypes.PIG, OX + 33.5D, OZ + 2.5D, 1.0D);
        pOk = mob(world, EntityTypes.PIG, OX + 33.5D, OZ + 5.5D, 1.0D);
        pBig = mob(world, EntityTypes.PIG, OX + 33.5D, OZ + 8.5D, 1.0D);
    }

    private void meleeAttacks(ServerLevel world) {
        if (zBare == null) return;
        float bare = hit(world, zBare, pBare), ok = hit(world, zOk, pOk), big = hit(world, zBig, pBig);
        check(Math.abs(big - bare) < 1.0E-3F && ok > bare + 1.0F && !zBig.getWeaponItem().getItem().equals(Items.IRON_SWORD),
                "a 1/8 zombie's 2x sword (16 times its size) hits like its fist, a normal sword (8 times) harder (fist " + bare + ", 2x sword " + big + ", sword " + ok + ")");
    }

    private static float hit(ServerLevel world, Mob attacker, LivingEntity target) {
        float before = target.getHealth();
        attacker.doHurtTarget(world, target);
        return before - target.getHealth();
    }

    // ------------------------------------------------------------------ D377: leads

    private void leads(ServerLevel world, LatticeWorld w) {
        LatticeLevel fine = w.tileAt(K, FX, FZ);
        if (fine == null) {
            check(false, "the 1/8 fence's lattice level");
            return;
        }
        LeashFenceKnotEntity knot = LeashFenceKnotEntity.getOrCreateKnot(fine, fine.levelPos(FX, FY, FZ));
        Vec3 fence = new Vec3((FX + 0.5D) / 8.0D, (FY + 0.5D) / 8.0D, (FZ + 0.5D) / 8.0D);
        check(knot.level() == world && EntityItems.home(knot) == K && knot.position().distanceTo(fence) < 0.2D,
                "a knot on a 1/8 fence is a 1/8 knot in the world (" + knot.level() + ", home " + EntityItems.home(knot) + ", " + knot.position() + ")");
        made.add(knot);
        Pig tied = mob(world, EntityTypes.PIG, fence.x + 0.4D, fence.z, 0.125D);
        tied.setLeashedTo(knot, true);
        boolean leashed = tied.getLeashHolder() == knot;
        tied.dropLeash();
        List<ItemEntity> d = near(world, ItemEntity.class, tied.position(), 0.6D);
        check(leashed && d.size() == 1 && d.get(0).getItem().is(Items.LEAD) && ItemScale.of(d.get(0).getItem()) == K,
                "a leash broken from a 1/8 knot drops a 1/8 lead (" + leashed + ", " + items(d) + ")");
        d.forEach(Entity::discard);

        // a 1/8 lead tied to a mob by a 1/8 player, and a normal lead by a normal player
        Pig small = mob(world, EntityTypes.PIG, OX + 12.5D, OZ + 8.5D, 0.125D);
        tiny.setPos(OX + 12.5D, OY, OZ + 9.0D);
        tiny.setItemInHand(InteractionHand.MAIN_HAND, at(Items.LEAD, K));
        InteractionResult r = small.interact(tiny, InteractionHand.MAIN_HAND, small.position());
        boolean held = small.getLeashHolder() == tiny && tiny.getMainHandItem().isEmpty();
        small.dropLeash();
        d = near(world, ItemEntity.class, small.position(), 0.6D);
        check(held && d.size() == 1 && d.get(0).getItem().is(Items.LEAD) && ItemScale.of(d.get(0).getItem()) == K,
                "a 1/8 lead tied to a mob by a 1/8 player drops as a 1/8 lead (" + r + ", " + held + ", " + items(d) + ")");
        d.forEach(Entity::discard);

        Pig big = mob(world, EntityTypes.PIG, OX + 16.5D, OZ + 8.5D, 1.0D);
        normal.setPos(OX + 16.5D, OY, OZ + 10.0D);
        normal.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.LEAD));
        big.interact(normal, InteractionHand.MAIN_HAND, big.position());
        held = big.getLeashHolder() == normal;
        big.dropLeash();
        d = near(world, ItemEntity.class, big.position(), 1.0D);
        check(held && d.size() == 1 && d.get(0).getItem().is(Items.LEAD) && ItemScale.of(d.get(0).getItem()) == 0,
                "a normal lead stays a normal lead (" + held + ", " + items(d) + ")");
        d.forEach(Entity::discard);
    }

    // ------------------------------------------------------------------ D378: spawn egg, armor stand

    private void spawnEgg(ServerLevel world) {
        ItemStack egg = at(Items.PIG_SPAWN_EGG, K);
        tiny.setItemInHand(InteractionHand.MAIN_HAND, egg);
        tiny.refreshDimensions();
        Vec3 eye = new Vec3(POOL.getX() + 0.5D, OY + 1.35D, POOL.getZ() + 0.5D);
        tiny.setPos(eye.x, eye.y - tiny.getEyeHeight(), eye.z);
        tiny.setYRot(0.0F);
        tiny.setXRot(90.0F);
        InteractionResult r = ItemUse.use(tiny, egg, InteractionHand.MAIN_HAND);
        List<Pig> pigs = near(world, Pig.class, new Vec3(POOL.getX() + 0.5D, OY + 0.5D, POOL.getZ() + 0.5D), 0.8D);
        made.addAll(pigs);
        check(r != null && r.consumesAction() && pigs.size() == 1 && EntityItems.home(pigs.get(0)) == K && tiny.getMainHandItem().isEmpty(),
                "a 1/8 body's 1/8 spawn egg on normal water makes a 1/8 pig (" + r + ", " + pigs + ")");
    }

    private void armorStand(ServerLevel world) {
        ArmorStand stand = EntityTypes.ARMOR_STAND.create(world, EntitySpawnReason.COMMAND);
        stand.snapTo(OX + 38.2D, OY, OZ + 6.2D, 0.0F, 0.0F);
        stand.addTag(Exporter.HOME + K);
        Bodies.setTestSize(stand, 0.125D);
        world.addFreshEntity(stand);
        made.add(stand);
        stand.setItemSlot(EquipmentSlot.HEAD, at(Items.IRON_HELMET, K));
        Vec3 own = stand.position();
        stand.hurtServer(world, world.damageSources().explosion(null, null), 1.0F);
        List<ItemEntity> d = near(world, ItemEntity.class, own, 2.0D);
        ItemEntity helmet = d.stream().filter(i -> i.getItem().is(Items.IRON_HELMET)).findFirst().orElse(null);
        boolean close = helmet != null && Math.hypot(helmet.getX() - own.x, helmet.getZ() - own.z) < 0.1D && helmet.getY() - own.y < 0.4D;
        check(stand.isRemoved() && close && ItemScale.of(helmet.getItem()) == K,
                "a 1/8 armor stand drops its 1/8 helmet at its own position, not from the world block above (" + items(d) + ", stand at " + own + ")");
        d.forEach(Entity::discard);
    }

    @Override
    public void verify(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
    }
}
