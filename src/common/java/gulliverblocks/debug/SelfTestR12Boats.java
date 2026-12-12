package gulliverblocks.debug;

import com.mojang.authlib.GameProfile;
import gulliverblocks.api.Bodies;
import gulliverblocks.frame.Riding;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.matter.Exporter;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Round 12 boats (play-test 8, D438-D441), part index 36: a body only rides a vehicle of its own size or bigger.
 * Players clicking boats, a chest boat and minecarts; a living mount; boats and carts picking up the mobs they bump
 * (each in its own frame: a 1/8 cart picks up a 1/8 zombie); an operator's {@code /ride} is the operator's and
 * survives the restart; a rider that outgrows its vehicle is put off.
 */
public final class SelfTestR12Boats implements SelfTestPart {
    private static final int OX = SelfTestPart.origin(36), OY = 104, OZ = SelfTestPart.origin(36);
    private static final String TAG = "gb_r12b";

    private final List<Entity> made = new ArrayList<>();
    private final List<ServerPlayer> riders = new ArrayList<>();
    private int ranAt = -1;
    // checked a few ticks after the setup
    private final List<Pickup> pickups = new ArrayList<>();
    private Mob outgrow;
    private Entity outgrowBoat, rideBoat, forcedBoat;
    // D440: who a boat pushes, and its watchers' precision
    private Entity pushFine, pushNormal;
    private Mob nearFine, nearNormal;
    private Vec3 nearFineAt, nearNormalAt;
    private Mob rideZombie;
    private ServerPlayer forcedRider;

    /** A mob that a boat or cart may pick up (or must not) once they touch. */
    private record Pickup(String what, Entity vehicle, Mob mob, boolean want) {}

    @Override
    public String name() {
        return "R12 boats";
    }

    private static void check(boolean ok, String what) {
        SelfTest.check(ok, "R12 boats: " + what);
    }

    private static boolean ready(ServerLevel world) {
        for (int x = OX - 2; x <= OX + 40 + 15; x += 16)
            for (int z = OZ - 2; z <= OZ + 32 + 15; z += 16)
                if (!world.areEntitiesActuallyLoadedAndTicking(new net.minecraft.world.level.ChunkPos(Math.min(x, OX + 40) >> 4, Math.min(z, OZ + 32) >> 4)))
                    return false;
        return true;
    }

    /** A player with a listener but no channel, outside the level's entity sections (as in R8 entities). */
    private ServerPlayer rider(MinecraftServer server, ServerLevel world, String name, double size, Vec3 at) {
        GameProfile profile = new GameProfile(UUID.nameUUIDFromBytes(("gulliver_blocks_r12b_" + name).getBytes()), "gb_r12b_" + name);
        ServerPlayer p = new ServerPlayer(server, world, profile, ClientInformation.createDefault()) {
            @Override
            public void sendSystemMessage(Component message, boolean overlay) {
            }
        };
        p.snapTo(at.x, at.y, at.z, 0.0F, 0.0F);
        ServerGamePacketListenerImpl listener = new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND), p,
                CommonListenerCookie.createInitial(profile, false));
        listener.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
        if (size != 1.0D) {
            Bodies.setTestSize(p, size);
            p.refreshDimensions();
        }
        riders.add(p);
        return p;
    }

    /** A vehicle of lattice k at (x, OY, z) in the world, tagged for the verify phase. */
    private Entity vehicle(ServerLevel world, EntityType<?> type, double x, double z, int k, @org.jspecify.annotations.Nullable String tag) {
        Entity e = type.create(world, EntitySpawnReason.COMMAND);
        e.snapTo(x, OY, z, 0.0F, 0.0F);
        if (k != 0) e.addTag(Exporter.HOME + k);
        e.addTag(TAG);
        if (tag != null) e.addTag(tag);
        world.addFreshEntity(e);
        e.refreshDimensions();
        made.add(e);
        return e;
    }

    private Mob mob(ServerLevel world, EntityType<? extends Mob> type, double x, double z, double size, @org.jspecify.annotations.Nullable String tag) {
        Mob m = type.create(world, EntitySpawnReason.COMMAND);
        m.snapTo(x, OY, z, 0.0F, 0.0F);
        m.setNoAi(true);
        m.setPersistenceRequired();
        m.addTag(TAG);
        if (tag != null) m.addTag(tag);
        if (size != 1.0D) Bodies.setTestSize(m, size);
        world.addFreshEntity(m);
        m.refreshDimensions();
        made.add(m);
        return m;
    }

    /** A right click on an entity, as the server handles it. */
    private static InteractionResult click(Entity e, Player p) {
        //#if MC >= 26.1
        return e.interact(p, InteractionHand.MAIN_HAND, e.position());
        //#else
        //$$ return e.interact(p, InteractionHand.MAIN_HAND);
        //#endif
    }

    private static String size(double s) {
        return s == 1.0D ? "normal" : s < 1.0D ? "1/" + Math.round(1.0D / s) : Math.round(s) + "x";
    }

    @Override
    public void place(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        if (tick == 20) {
            SelfTest.forceArea(world, OX - 2, OZ - 2, OX + 40, OZ + 32, true);
            BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
            for (int x = OX - 2; x <= OX + 40; x++)
                for (int z = OZ - 2; z <= OZ + 32; z++)
                    for (int y = OY - 1; y <= OY + 4; y++)
                        world.setBlock(m.set(x, y, z), y == OY - 1 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        } else if (ranAt < 0 && tick >= 30 && tick <= 200 && (ready(world) || tick == 200)) {
            ranAt = tick;
            check(ready(world), "the area's entities are loaded and ticking (tick " + tick + ")");
            int refused0 = Riding.refused;
            players(server, world);
            mounts(server, world);
            ride(server, world);
            boatPickups(world);
            cartPickups(world, w);
            contact(world);
            check(Riding.refused > refused0, "the size rule turned rides down (" + (Riding.refused - refused0) + ")");
        } else if (ranAt >= 0) {
            int t = tick - ranAt;
            if (t == 3 && outgrow != null) {
                Bodies.setTestSize(outgrow, 1.0D);
                outgrow.refreshDimensions();
            }
            if (t == 8) outgrown();
            if (t == 12) judgePickups();
            if (t == 15) judgeContact();
            if (t == 20) ridesKept();
            if (t == 30) cleanUp(world);
        }
    }

    // ------------------------------------------------------------------ players click boats, a chest boat, carts (D438)

    private void players(MinecraftServer server, ServerLevel world) {
        // row z = 2: one boat each, x = 2, 6, ...; {rider size, boat lattice, may board}
        double[][] cases = {{1, -3, 0}, {1, -1, 0}, {1, 0, 1}, {1, 1, 1}, {0.125, 0, 1}, {0.125, -3, 1}, {2, 0, 0}, {2, 1, 1}};
        for (int i = 0; i < cases.length; i++) {
            double size = cases[i][0];
            int k = (int) cases[i][1];
            boolean want = cases[i][2] != 0;
            double x = OX + 2.5D + 4 * i, z = OZ + 2.5D;
            Entity boat = vehicle(world, EntityTypes.OAK_BOAT, x, z, k, null);
            ServerPlayer p = rider(server, world, "boat" + i, size, new Vec3(x - 1.5D, OY, z));
            InteractionResult r = click(boat, p);
            boolean rides = p.getVehicle() == boat && boat.getFirstPassenger() == p;
            check(rides == want && r.consumesAction() == want,
                    "a " + size(size) + " player clicking a " + size(Math.scalb(1.0D, k)) + " boat " + (want ? "boards it" : "stays out (the boat is smaller than it)")
                            + " (" + r + ", riding " + rides + ", boat width " + boat.getBbWidth() + ")");
        }
        // row z = 8: a 1/8 chest boat, a 1/8 and a normal minecart
        Entity chest = vehicle(world, EntityTypes.OAK_CHEST_BOAT, OX + 2.5D, OZ + 8.5D, -3, null);
        ServerPlayer pc = rider(server, world, "chest", 1.0D, new Vec3(OX + 1.0D, OY, OZ + 8.5D));
        InteractionResult rc = click(chest, pc);
        boolean opened = pc.containerMenu != pc.inventoryMenu;
        check(pc.getVehicle() == null && opened,
                "a normal player clicking a 1/8 chest boat opens its chest instead of boarding it, as a full chest boat does (" + rc
                        + ", riding " + (pc.getVehicle() != null) + ", menu " + pc.containerMenu + ")");
        if (opened) pc.closeContainer();
        Entity fineCart = vehicle(world, EntityTypes.MINECART, OX + 6.5D, OZ + 8.5D, -3, null);
        ServerPlayer p1 = rider(server, world, "cart_fine", 1.0D, new Vec3(OX + 5.0D, OY, OZ + 8.5D));
        InteractionResult r1 = click(fineCart, p1);
        check(p1.getVehicle() == null && !r1.consumesAction(), "a normal player clicking a 1/8 minecart stays out (" + r1 + ", riding " + (p1.getVehicle() != null) + ")");
        Entity cart = vehicle(world, EntityTypes.MINECART, OX + 10.5D, OZ + 8.5D, 0, null);
        ServerPlayer p2 = rider(server, world, "cart_normal", 1.0D, new Vec3(OX + 9.0D, OY, OZ + 8.5D));
        InteractionResult r2 = click(cart, p2);
        check(p2.getVehicle() == cart, "a normal player clicking a normal minecart boards it (vanilla; " + r2 + ")");
        ServerPlayer p3 = rider(server, world, "cart_tiny", 0.125D, new Vec3(OX + 9.0D, OY, OZ + 9.5D));
        Entity cart2 = vehicle(world, EntityTypes.MINECART, OX + 14.5D, OZ + 8.5D, 0, null);
        InteractionResult r3 = click(cart2, p3);
        check(p3.getVehicle() == cart2, "a 1/8 player clicking a normal minecart boards it (" + r3 + ")");
        // the operator's ride (a forced startRiding, as /ride and a saved ride) isn't the size rule's
        forcedBoat = vehicle(world, EntityTypes.OAK_BOAT, OX + 22.5D, OZ + 8.5D, -3, null);
        forcedRider = rider(server, world, "forced", 1.0D, new Vec3(OX + 21.0D, OY, OZ + 8.5D));
        boolean forced = forcedRider.startRiding(forcedBoat, true, false);
        check(forced && forcedRider.getVehicle() == forcedBoat, "a forced ride of a normal player in a 1/8 boat is allowed (the operator's)");
    }

    // ------------------------------------------------------------------ living mounts: their body size (D438)

    private void mounts(MinecraftServer server, ServerLevel world) {
        Mob finePig = mob(world, EntityTypes.PIG, OX + 26.5D, OZ + 8.5D, 0.125D, null);
        ServerPlayer p = rider(server, world, "pig_normal", 1.0D, new Vec3(OX + 25.0D, OY, OZ + 8.5D));
        boolean rides = p.startRiding(finePig);
        check(!rides && p.getVehicle() == null, "a normal player can't ride a 1/8 pig (a living mount's size is its body size)");
        Mob pig = mob(world, EntityTypes.PIG, OX + 30.5D, OZ + 8.5D, 1.0D, null);
        ServerPlayer q = rider(server, world, "pig_tiny", 0.125D, new Vec3(OX + 29.0D, OY, OZ + 8.5D));
        check(q.startRiding(pig) && q.getVehicle() == pig, "a 1/8 player rides a normal pig");
        Mob halfPig = mob(world, EntityTypes.PIG, OX + 34.5D, OZ + 8.5D, 0.75D, null);
        ServerPlayer h = rider(server, world, "pig_own", 1.0D, new Vec3(OX + 33.0D, OY, OZ + 8.5D));
        check(h.startRiding(halfPig) && h.getVehicle() == halfPig, "a normal player rides a 3/4 pig (its own lattice: the rule's window is 2^(1/2))");
    }

    // ------------------------------------------------------------------ /ride, outgrowing (D438)

    private void ride(MinecraftServer server, ServerLevel world) {
        rideBoat = vehicle(world, EntityTypes.OAK_BOAT, OX + 2.5D, OZ + 12.5D, -3, TAG + "_rideboat");
        rideZombie = mob(world, EntityTypes.ZOMBIE, OX + 2.5D, OZ + 14.5D, 1.0D, TAG + "_ridezombie");
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(),
                "ride @e[tag=" + TAG + "_ridezombie,limit=1] mount @e[tag=" + TAG + "_rideboat,limit=1]");
        check(rideZombie.getVehicle() == rideBoat, "/ride puts a normal zombie in a 1/8 boat (the operator's)");
        outgrowBoat = vehicle(world, EntityTypes.OAK_BOAT, OX + 6.5D, OZ + 12.5D, -3, null);
        outgrow = mob(world, EntityTypes.ZOMBIE, OX + 6.5D, OZ + 14.5D, 0.125D, null);
        check(outgrow.startRiding(outgrowBoat) && outgrow.getVehicle() == outgrowBoat, "a 1/8 zombie gets into a 1/8 boat");
    }

    private void outgrown() {
        check(outgrow != null && outgrow.getVehicle() == null && outgrowBoat.getPassengers().isEmpty(),
                "a 1/8 zombie that grows to normal size in its 1/8 boat is put off (" + (outgrow == null ? null : outgrow.getVehicle()) + ")");
    }

    private void ridesKept() {
        check(rideZombie != null && rideZombie.getVehicle() == rideBoat, "the /ride zombie is still in its 1/8 boat after 20 ticks (a forced ride isn't put off)");
        check(forcedRider != null && forcedRider.getVehicle() == forcedBoat, "the forced normal player is still in its 1/8 boat after 20 ticks");
    }

    // ------------------------------------------------------------------ boats pick up mobs they bump (D438)

    private void boatPickups(ServerLevel world) {
        // row z = 18, x = 2, 6, ...: {boat lattice, zombie size, picked up}
        double[][] cases = {{-1, 1, 0}, {-3, 1, 0}, {-3, 0.125, 1}, {0, 1, 1}, {0, 0.125, 1}, {0, 2, 0}, {1, 1, 1}};
        for (int i = 0; i < cases.length; i++) {
            int k = (int) cases[i][0];
            double size = cases[i][1];
            double x = OX + 2.5D + 5 * i, z = OZ + 18.5D;
            Entity boat = vehicle(world, EntityTypes.OAK_BOAT, x, z, k, null);
            Mob zombie = mob(world, EntityTypes.ZOMBIE, x, z, size, null);
            pickups.add(new Pickup("a " + size(Math.scalb(1.0D, k)) + " boat " + (cases[i][2] != 0 ? "picks up" : "doesn't pick up") + " a "
                    + size(size) + " zombie it touches" + (k == -1 && size == 1.0D ? " (vanilla would: it fits its width)" : k == 0 && size == 2.0D ? " (vanilla would: it fits its width)" : ""),
                    boat, zombie, cases[i][2] != 0));
        }
    }

    // ------------------------------------------------------------------ carts pick up mobs in their way (D438, D441)

    private void cartPickups(ServerLevel world, LatticeWorld w) {
        BlockState rail = Blocks.RAIL.defaultBlockState().setValue(RailBlock.SHAPE, RailShape.EAST_WEST);
        // {cart lattice, zombie size, picked up}: rows z = 22, 24, 26, 28 along +x
        double[][] cases = {{0, 1, 1}, {0, 2, 0}, {-3, 0.125, 1}, {-3, 1, 0}};
        for (int i = 0; i < cases.length; i++) {
            int k = (int) cases[i][0];
            double size = cases[i][1];
            int z = OZ + 22 + 2 * i;
            double s = Math.scalb(1.0D, k);
            if (k == 0) {
                for (int x = OX + 1; x <= OX + 8; x++) world.setBlock(new BlockPos(x, OY, z), rail, Block.UPDATE_CLIENTS);
            } else {
                int cz = (z << 3) + 4;
                for (int cx = (OX + 1) << 3; cx < (OX + 4) << 3; cx++) w.place(k, cx, OY << 3, cz, rail, true);
            }
            double cz = k == 0 ? z + 0.5D : (((z << 3) + 4) + 0.5D) * s;
            double cx = k == 0 ? OX + 1.5D : (((OX + 1) << 3) + 0.5D) * s;
            Entity cart = EntityTypes.MINECART.create(world, EntitySpawnReason.COMMAND);
            cart.snapTo(cx, OY, cz, 0.0F, 0.0F);
            if (k != 0) cart.addTag(Exporter.HOME + k);
            cart.addTag(TAG);
            // 0.18 of its own blocks a tick along the rail: fast enough to pick up (0.1), slower than its pickup zone is wide
            // (0.2), so it is inside the zone for a tick before it touches the mob (a cart that bumps into a mob stops)
            cart.setDeltaMovement(0.18D * s, 0.0D, 0.0D);
            world.addFreshEntity(cart);
            made.add(cart);
            // the zombie one of the cart's blocks ahead of it
            Mob zombie = mob(world, EntityTypes.ZOMBIE, cx + (0.49D + 1.0D) * s + 0.3D * size, cz, size, null);
            pickups.add(new Pickup("a " + size(s) + " minecart rolling into a " + size(size) + " zombie " + (cases[i][2] != 0 ? "picks it up" : "doesn't pick it up")
                    + (k == 0 && size == 2.0D ? " (vanilla would)" : ""), cart, zombie, cases[i][2] != 0));
        }
    }

    // ------------------------------------------------------------------ D440: a boat's contact in the smaller body's units

    /**
     * A normal iron golem 0.1 from a 1/8 boat's box isn't pushed (the zone is 0.2 of the smaller's blocks: 0.025), 0.1 from
     * a normal boat's it is (vanilla's 0.2); a scaled boat's watchers get its exact position, a normal boat's vanilla's.
     */
    private void contact(ServerLevel world) {
        double z = OZ + 30.5D;
        pushFine = vehicle(world, EntityTypes.OAK_BOAT, OX + 4.5D, z, -3, null);
        pushNormal = vehicle(world, EntityTypes.OAK_BOAT, OX + 12.5D, z, 0, null);
        // iron golems: too wide for a normal boat to take aboard, so a normal boat pushes it (vanilla's reference)
        nearFine = mob(world, EntityTypes.IRON_GOLEM, OX + 4.5D - 1.375D / 16.0D - 0.7D - 0.1D, z, 1.0D, null);
        nearNormal = mob(world, EntityTypes.IRON_GOLEM, OX + 12.5D - 1.375D / 2.0D - 0.7D - 0.1D, z, 1.0D, null);
        nearFineAt = nearFine.position();
        nearNormalAt = nearNormal.position();
    }

    private void judgeContact() {
        // a golem without AI doesn't move: the pushes it got add up in its velocity
        double fine = nearFine.position().distanceTo(nearFineAt) + nearFine.getDeltaMovement().horizontalDistance();
        double normal = nearNormal.position().distanceTo(nearNormalAt) + nearNormal.getDeltaMovement().horizontalDistance();
        check(fine < 1.0E-6D, "a 1/8 boat doesn't push a normal iron golem standing 0.1 from it (its push zone is 0.2 of the smaller's blocks; pushed " + fine + ")");
        check(normal > 0.003D, "a normal boat pushes a normal iron golem standing 0.1 from it (vanilla's 0.2 zone; pushed " + normal + ")");
        check(pushFine.getRequiresPrecisePosition() && !pushNormal.getRequiresPrecisePosition(),
                "a 1/8 boat's watchers get its exact position, a normal boat's vanilla's (" + pushFine.getRequiresPrecisePosition() + ", " + pushNormal.getRequiresPrecisePosition() + ")");
    }

    private void judgePickups() {
        for (Pickup p : pickups) {
            boolean picked = p.mob.getVehicle() == p.vehicle;
            check(picked == p.want, p.what + " (riding " + picked + ", vehicle at " + fmt(p.vehicle.position()) + " width " + p.vehicle.getBbWidth()
                    + ", zombie at " + fmt(p.mob.position()) + " width " + p.mob.getBbWidth() + ")");
        }
    }

    private static String fmt(Vec3 v) {
        return String.format(java.util.Locale.ROOT, "%.3f %.3f %.3f", v.x, v.y, v.z);
    }

    private void cleanUp(ServerLevel world) {
        for (ServerPlayer p : riders) {
            p.stopRiding();
            Bodies.setTestSize(p, null);
        }
        riders.clear();
        for (Entity e : made) {
            Bodies.setTestSize(e, null);
            // the /ride pair stays for the verify phase (a saved ride is a forced ride)
            if (e == rideBoat || e == rideZombie) continue;
            if (!e.isRemoved()) e.discard();
        }
        made.clear();
        AABB area = new AABB(OX - 4, OY - 2, OZ + 16, OX + 42, OY + 12, OZ + 34);
        for (Entity e : world.getEntitiesOfClass(Entity.class, area, e -> !(e instanceof Player))) e.discard();
        SelfTest.forceArea(world, OX - 2, OZ - 2, OX + 40, OZ + 32, false);
    }

    @Override
    public void verify(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        // starts at tick 20: forcing chunks at tick 0 disturbs P5's tick-1 export checks (SESSION_PROMPT gotchas)
        if (tick == 20) {
            SelfTest.forceArea(world, OX - 2, OZ - 2, OX + 12, OZ + 16, true);
        } else if (tick == 60) {
            AABB box = new AABB(OX, OY - 1, OZ + 10, OX + 6, OY + 3, OZ + 16);
            List<Entity> boats = world.getEntitiesOfClass(Entity.class, box, e -> e.entityTags().contains(TAG + "_rideboat"));
            List<Entity> zombies = world.getEntitiesOfClass(Entity.class, box, e -> e.entityTags().contains(TAG + "_ridezombie"));
            Entity b = boats.size() == 1 ? boats.get(0) : null;
            Entity z = zombies.size() == 1 ? zombies.get(0) : null;
            check(b != null && z != null && z.getVehicle() == b && b.getBbWidth() < 0.2F,
                    "after the restart the /ride zombie is still in its 1/8 boat (a saved ride is the operator's; " + boats + ", " + zombies + ")");
            for (Entity e : boats) e.discard();
            for (Entity e : zombies) e.discard();
            SelfTest.forceArea(world, OX - 2, OZ - 2, OX + 12, OZ + 16, false);
        }
    }
}
