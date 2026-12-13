package gulliverblocks.debug;

import com.mojang.authlib.GameProfile;
import gulliverblocks.api.Bodies;
import gulliverblocks.api.ItemScale;
import gulliverblocks.frame.VehicleCheck;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.matter.Exporter;
import gulliverblocks.mixin.ServerGamePacketListenerAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
//#if MC >= 26.3
import net.minecraft.core.PositionAndRotation;
//#endif
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundAcceptTeleportationPacket;
import net.minecraft.network.protocol.game.ServerboundMoveVehiclePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RangedBowAttackGoal;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.skeleton.AbstractSkeleton;
import net.minecraft.world.entity.projectile.EyeOfEnder;
import net.minecraft.world.entity.projectile.ShulkerBullet;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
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
 * Round 8 entities (D390-D393), part index 30: the server cuts a steered 1/8 boat's moves to its frame's top speed and
 * leaves a normal boat and slow moves alone (D390); a shulker bullet of a 1/8 shulker is 1/8 and still finds its
 * target, a 1/8 eye of ender flies a normal eye's flight at 1/8 (D391); a mob doesn't use or pick up a too-big item,
 * a skeleton whose normal bow becomes too big for it (it shrank) falls back to melee (D392); a boat leashed with a 1/8
 * lead drops a 1/8 lead (D393).
 */
public final class SelfTestEntitiesR8 implements SelfTestPart {
    private static final int OX = SelfTestPart.origin(30), OY = 104, OZ = SelfTestPart.origin(30);
    private static final int K = -3;
    private static final int SLOW = 10, FAST = 20;

    private final List<Entity> made = new ArrayList<>();
    private int ranAt = -1;
    private ServerPlayer tiny;
    // D390
    private AbstractBoat fine, normal;
    private ServerPlayer rideFine, rideNormal;
    private Vec3 fineStart, normalStart;
    private boolean slowExact = true, normalExact = true;
    private int cutBefore, cutAfterSlow;
    private Vec3 fineAfterSlow;
    // D391
    private ShulkerBullet bullet;
    private Pig bulletTarget;
    private int bulletHome = Integer.MIN_VALUE;
    private double bulletFirstSpeed = -1.0D;
    private EyeOfEnder eyeNormal, eyeFine;
    private Vec3 eyeNormalStart, eyeFineStart;
    // D392
    private Mob pickBig, pickOk;
    private AbstractSkeleton shrinking;

    @Override
    public String name() {
        return "R8 entities";
    }

    private static void check(boolean ok, String what) {
        SelfTest.check(ok, "R8 entities: " + what);
    }

    private static boolean ready(ServerLevel world) {
        for (int x = OX - 2; x <= OX + 40 + 15; x += 16)
            for (int z = OZ - 2; z <= OZ + 12 + 15; z += 16)
                if (!world.areEntitiesActuallyLoadedAndTicking(new net.minecraft.world.level.ChunkPos(Math.min(x, OX + 40) >> 4, Math.min(z, OZ + 12) >> 4)))
                    return false;
        return true;
    }

    private static ItemStack at(Item item, int k) {
        return ItemScale.with(new ItemStack(item), k);
    }

    private <T extends Mob> T mob(ServerLevel world, net.minecraft.world.entity.EntityType<T> type, double x, double z, Double size, boolean ai) {
        T m = type.create(world, EntitySpawnReason.COMMAND);
        m.snapTo(x, OY, z, 0.0F, 0.0F);
        m.setNoAi(!ai);
        if (size != null) Bodies.setTestSize(m, size);
        world.addFreshEntity(m);
        made.add(m);
        return m;
    }

    /** A player with a listener but no channel, outside the level's entity sections (as in P3 rest). */
    private static ServerPlayer rider(MinecraftServer server, ServerLevel world, String name, Vec3 at) {
        GameProfile profile = new GameProfile(UUID.nameUUIDFromBytes(("lilliput_unbound_r8e_" + name).getBytes()), "gb_r8e_" + name);
        ServerPlayer p = new ServerPlayer(server, world, profile, ClientInformation.createDefault()) {
            @Override
            public void sendSystemMessage(Component message, boolean overlay) {
            }
        };
        p.snapTo(at.x, at.y, at.z, 0.0F, 0.0F);
        ServerGamePacketListenerImpl listener = new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND), p, CommonListenerCookie.createInitial(profile, false));
        listener.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
        return p;
    }

    private AbstractBoat boat(ServerLevel world, Vec3 at, int k, ServerPlayer p) {
        AbstractBoat b = (AbstractBoat) EntityTypes.OAK_BOAT.create(world, EntitySpawnReason.COMMAND);
        b.snapTo(at.x, at.y, at.z, 0.0F, 0.0F);
        if (k != 0) b.addTag(Exporter.HOME + k);
        world.addFreshEntity(b);
        made.add(b);
        p.startRiding(b, true, false);
        int id = ((ServerGamePacketListenerAccessor) p.connection).gb$p3cAwaitingTeleport();
        //#if MC >= 26.3
        p.connection.handleAcceptTeleportPacket(new ServerboundAcceptTeleportationPacket(id, p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot()));
        //#else
        //$$ p.connection.handleAcceptTeleportPacket(new ServerboundAcceptTeleportationPacket(id));
        //#endif
        return b;
    }

    @Override
    public void place(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        if (tick == 20) {
            SelfTest.forceArea(world, OX - 2, OZ - 2, OX + 40, OZ + 12, true);
            BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
            for (int x = OX - 2; x <= OX + 40; x++)
                for (int z = OZ - 2; z <= OZ + 12; z++)
                    for (int y = OY - 1; y <= OY + 4; y++)
                        world.setBlock(m.set(x, y, z), y == OY - 1 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        } else if (ranAt < 0 && tick >= 30 && tick <= 200 && (ready(world) || tick == 200)) {
            ranAt = tick;
            check(ready(world), "the area's entities are loaded and ticking (tick " + tick + ")");
            tiny = rider(server, world, "tiny", new Vec3(OX + 0.5D, OY, OZ + 0.5D));
            Bodies.setTestSize(tiny, 0.125D);
            boatsSetup(server, world);
            projectilesSetup(world);
            holdingSetup(world);
            leashedBoat(world);
        } else if (ranAt >= 0) {
            int t = tick - ranAt;
            if (t >= 1 && t <= SLOW + FAST) drive(t);
            if (t == SLOW + FAST + 1) boatsCheck();
            if (t == 6) pickupCheck();
            if (t == 25 && shrinking != null) Bodies.setTestSize(shrinking, 0.0625D);
            if (t == 50) skeletonCheck();
            if (t == 1 && bullet != null) bulletFirstSpeed = bullet.getDeltaMovement().length();
            if (t == 20) eyeCheck();
            if (t >= 1 && t <= 200) bulletWatch(t);
            if (t == 220) cleanUp(world);
        }
    }

    // ------------------------------------------------------------------ D390: the server's speed check of scaled boats

    private void boatsSetup(MinecraftServer server, ServerLevel world) {
        fineStart = new Vec3(OX + 2.5D, OY, OZ + 2.5D);
        normalStart = new Vec3(OX + 2.5D, OY, OZ + 8.5D);
        rideFine = rider(server, world, "fine_rider", fineStart);
        rideNormal = rider(server, world, "normal_rider", normalStart);
        fine = boat(world, fineStart, K, rideFine);
        normal = boat(world, normalStart, 0, rideNormal);
        fineStart = fine.position();
        normalStart = normal.position();
        cutBefore = VehicleCheck.cut;
    }

    /** World step per tick: 0.3 frame blocks for SLOW ticks (under the cap of 0.56), then 1.0 frame block (a world-physics client). */
    private static double step(int t) {
        return t <= SLOW ? 0.3D / 8.0D : 1.0D / 8.0D;
    }

    private static double distance(int t) {
        double d = 0.0D;
        for (int i = 1; i <= t; i++) d += step(i);
        return d;
    }

    private void drive(int t) {
        if (fine == null || fine.getFirstPassenger() != rideFine || normal.getFirstPassenger() != rideNormal) {
            slowExact = false;
            return;
        }
        rideFine.connection.tick();
        rideNormal.connection.tick();
        Vec3 f = fineStart.add(distance(t), 0.0D, 0.0D), n = normalStart.add(distance(t), 0.0D, 0.0D);
        //#if MC >= 26.3
        rideFine.connection.handleMoveVehicle(new ServerboundMoveVehiclePacket(PositionAndRotation.of(f, 0.0F, 0.0F), true));
        rideNormal.connection.handleMoveVehicle(new ServerboundMoveVehiclePacket(PositionAndRotation.of(n, 0.0F, 0.0F), true));
        //#else
        //$$ rideFine.connection.handleMoveVehicle(new ServerboundMoveVehiclePacket(f, 0.0F, 0.0F, true));
        //$$ rideNormal.connection.handleMoveVehicle(new ServerboundMoveVehiclePacket(n, 0.0F, 0.0F, true));
        //#endif
        if (t <= SLOW && fine.position().distanceTo(f) > 1.0E-6D) slowExact = false;
        if (normal.position().distanceTo(n) > 1.0E-6D) normalExact = false;
        if (t == SLOW) {
            cutAfterSlow = VehicleCheck.cut;
            fineAfterSlow = fine.position();
        }
    }

    private void boatsCheck() {
        if (fine == null || fineAfterSlow == null) {
            check(false, "the steered boats ran (" + fine + ")");
            return;
        }
        check(slowExact && cutAfterSlow == cutBefore,
                "a steered 1/8 boat's moves at 0.3 of its blocks a tick (under its top speed) are taken exactly, none cut (" + slowExact + ", cut "
                        + (cutAfterSlow - cutBefore) + ")");
        double fastFrame = (fine.getX() - fineAfterSlow.x) * 8.0D;
        int cuts = VehicleCheck.cut - cutAfterSlow;
        // 20 moves of 1.0: at most the cap (0.56 + the bucket's refill) a move plus the bucket of 1.0
        check(cuts >= FAST - 4 && fastFrame < FAST * (0.56D + 0.05D) + 1.0D + 1.0E-3D && fastFrame > FAST * 0.5D,
                "a steered 1/8 boat moved at 1.0 of its blocks a tick (a client with world physics) is cut to its frame's top speed and corrected ("
                        + cuts + " cut, " + String.format("%.3f", fastFrame) + " of its blocks in " + FAST + " ticks, client asked " + FAST + ")");
        check(normalExact, "a normal boat's moves at 0.125 blocks a tick are not touched (vanilla's checks only)");
    }

    // ------------------------------------------------------------------ D391: shulker bullets, eyes of ender

    private void projectilesSetup(ServerLevel world) {
        Mob shulker = mob(world, EntityTypes.SHULKER, OX + 20.5D, OZ + 2.5D, 0.125D, false);
        bulletTarget = mob(world, EntityTypes.PIG, OX + 22.0D, OZ + 2.5D, null, false);
        bullet = new ShulkerBullet(world, shulker, bulletTarget, Direction.Axis.Y);
        world.addFreshEntity(bullet);
        made.add(bullet);
        bulletHome = Exporter.home(bullet);

        Vec3 a = new Vec3(OX + 30.5D, OY + 1.0D, OZ + 2.5D), b = new Vec3(OX + 30.5D, OY + 1.0D, OZ + 8.5D);
        Vec3 far = new Vec3(500.0D, 0.0D, 300.0D);
        eyeNormal = new EyeOfEnder(world, a.x, a.y, a.z);
        eyeNormal.setItem(new ItemStack(Items.ENDER_EYE));
        eyeNormal.signalTo(a.add(far));
        eyeFine = new EyeOfEnder(world, b.x, b.y, b.z);
        eyeFine.setItem(at(Items.ENDER_EYE, K));
        eyeFine.signalTo(b.add(far));
        world.addFreshEntity(eyeNormal);
        world.addFreshEntity(eyeFine);
        made.add(eyeNormal);
        made.add(eyeFine);
        eyeNormalStart = a;
        eyeFineStart = b;
    }

    private boolean bulletDone;

    private void bulletWatch(int t) {
        if (bulletDone || bulletTarget == null) return;
        boolean hit = bulletTarget.hasEffect(MobEffects.LEVITATION);
        if (!hit && t < 200 && !bullet.isRemoved()) return;
        bulletDone = true;
        check(bulletHome == K && bulletFirstSpeed >= 0.0D && bulletFirstSpeed < 0.15D / 8.0D * 1.5D,
                "a 1/8 shulker's bullet is 1/8 matter and starts at 1/8 of vanilla's speed (home " + bulletHome + ", first speed " + bulletFirstSpeed + ")");
        check(hit, "it finds its normal-size target 1.5 blocks away flying in its frame (levitation " + hit + " by tick " + t + ", bullet "
                + (bullet.isRemoved() ? "gone" : "at " + bullet.position()) + ")");
    }

    private void eyeCheck() {
        if (eyeNormal == null) return;
        Vec3 dn = eyeNormal.position().subtract(eyeNormalStart), df = eyeFine.position().subtract(eyeFineStart);
        boolean ok = dn.length() > 0.01D && df.distanceTo(dn.scale(0.125D)) < 1.0E-6D;
        check(ok, "a 1/8 eye of ender flies a normal eye's flight at 1/8 (normal " + dn + ", 1/8 " + df + ")");
    }

    // ------------------------------------------------------------------ D392: mobs and too-big items

    private void holdingSetup(ServerLevel world) {
        Mob z = mob(world, EntityTypes.ZOMBIE, OX + 10.5D, OZ + 2.5D, 0.125D, false);
        z.setItemSlot(EquipmentSlot.MAINHAND, at(Items.SHIELD, 1));
        z.startUsingItem(InteractionHand.MAIN_HAND);
        boolean bigUsed = z.isUsingItem();
        z.stopUsingItem();
        z.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.SHIELD));
        z.startUsingItem(InteractionHand.MAIN_HAND);
        boolean okUsed = z.isUsingItem();
        z.stopUsingItem();
        check(!bigUsed && okUsed, "a 1/8 zombie doesn't raise a 2x shield (16 times its size), a normal one (8 times) it does (" + bigUsed + ", " + okUsed + ")");

        pickBig = mob(world, EntityTypes.ZOMBIE, OX + 10.5D, OZ + 6.5D, 0.125D, false);
        pickOk = mob(world, EntityTypes.ZOMBIE, OX + 10.5D, OZ + 10.5D, 0.125D, false);
        for (Mob p : new Mob[]{pickBig, pickOk}) p.setCanPickUpLoot(true);
        ItemEntity big = new ItemEntity(world, pickBig.getX(), OY, pickBig.getZ(), at(Items.IRON_SWORD, 1));
        ItemEntity ok = new ItemEntity(world, pickOk.getX(), OY, pickOk.getZ(), new ItemStack(Items.IRON_SWORD));
        for (ItemEntity i : new ItemEntity[]{big, ok}) {
            i.setDeltaMovement(Vec3.ZERO);
            world.addFreshEntity(i);
            made.add(i);
        }

        shrinking = mob(world, EntityTypes.SKELETON, OX + 14.5D, OZ + 6.5D, null, true);
        shrinking.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
        shrinking.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
        shrinking.reassessWeaponGoal();
    }

    private void pickupCheck() {
        if (pickBig == null) return;
        boolean bigTaken = pickBig.getMainHandItem().is(Items.IRON_SWORD), okTaken = pickOk.getMainHandItem().is(Items.IRON_SWORD);
        check(!bigTaken && okTaken, "a 1/8 zombie doesn't pick up a 2x sword, a normal one it does (" + bigTaken + ", " + okTaken + ")");
    }

    private void skeletonCheck() {
        if (shrinking == null) return;
        boolean melee = shrinking.getGoalSelector().getAvailableGoals().stream().anyMatch(g -> g.getGoal() instanceof MeleeAttackGoal);
        boolean bow = shrinking.getGoalSelector().getAvailableGoals().stream().anyMatch(g -> g.getGoal() instanceof RangedBowAttackGoal);
        check(melee && !bow && shrinking.getMainHandItem().is(Items.BOW),
                "a skeleton holding a normal bow that shrinks to 1/16 (the bow now 16 times its size) falls back to melee (melee " + melee + ", bow goal " + bow + ")");
    }

    // ------------------------------------------------------------------ D393: a leashed boat

    private void leashedBoat(ServerLevel world) {
        //#if MC >= 1.20.5
        AbstractBoat b = (AbstractBoat) EntityTypes.OAK_BOAT.create(world, EntitySpawnReason.COMMAND);
        //#else
        //$$ // boats take no leads before 1.20.5: the same law on a mob (D478)
        //$$ net.minecraft.world.entity.Mob b = EntityTypes.CHICKEN.create(world);
        //$$ b.setNoAi(true);
        //#endif
        b.snapTo(OX + 36.5D, OY, OZ + 6.5D, 0.0F, 0.0F);
        world.addFreshEntity(b);
        made.add(b);
        tiny.setPos(OX + 36.5D, OY, OZ + 7.5D);
        tiny.setItemInHand(InteractionHand.MAIN_HAND, at(Items.LEAD, K));
        b.interact(tiny, InteractionHand.MAIN_HAND, b.position());
        boolean held = b.getLeashHolder() == tiny;
        b.dropLeash();
        List<ItemEntity> d = world.getEntitiesOfClass(ItemEntity.class, new AABB(b.position(), b.position()).inflate(1.5D));
        boolean fineLead = d.size() == 1 && d.get(0).getItem().is(Items.LEAD) && ItemScale.of(d.get(0).getItem()) == K;
        StringBuilder s = new StringBuilder();
        for (ItemEntity i : d) s.append(i.getItem()).append(" k=").append(ItemScale.of(i.getItem())).append("; ");
        check(held && fineLead, "a boat leashed with a 1/8 lead by a 1/8 player drops a 1/8 lead (" + held + ", " + s + ")");
        d.forEach(Entity::discard);
    }

    private void cleanUp(ServerLevel world) {
        if (tiny != null) Bodies.setTestSize(tiny, null);
        for (ServerPlayer p : new ServerPlayer[]{rideFine, rideNormal}) if (p != null) p.stopRiding();
        for (Entity e : made) {
            Bodies.setTestSize(e, null);
            if (!e.isRemoved()) e.discard();
        }
        made.clear();
        AABB area = new AABB(OX - 4, OY - 2, OZ - 4, OX + 42, OY + 12, OZ + 14);
        for (Entity e : world.getEntitiesOfClass(Entity.class, area, e -> !(e instanceof net.minecraft.world.entity.player.Player))) e.discard();
        SelfTest.forceArea(world, OX - 2, OZ - 2, OX + 40, OZ + 12, false);
    }

    @Override
    public void verify(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
    }
}
