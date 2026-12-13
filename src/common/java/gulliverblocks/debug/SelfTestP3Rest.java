package gulliverblocks.debug;

import com.mojang.authlib.GameProfile;
import gulliverblocks.api.Bodies;
import gulliverblocks.frame.ScaleFrame;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.LatticeOctree;
import gulliverblocks.matter.Exporter;
import gulliverblocks.mixin.PrimedTntAccessor;
import gulliverblocks.mixin.ServerGamePacketListenerAccessor;
import net.minecraft.core.BlockPos;
//#if MC >= 26.3
import net.minecraft.core.PositionAndRotation;
//#endif
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundAcceptTeleportationPacket;
import net.minecraft.network.protocol.game.ServerboundMoveVehiclePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DetectorRailBlock;
import net.minecraft.world.level.block.PressurePlateBlock;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * P3 rest self-test (part of P3's area, index 1; regions 256 blocks south
 * of P3's): projectiles, primed TNT, TNT minecarts, falling anvils,
 * pressure plates and detector rails, and a boat steered by a player's
 * packets, each as a size-1 body in region A (the world) and as a body of
 * lattice k in region B (built through the octree so that B's frame
 * coordinates are A's world coordinates), with the harness of
 * {@link SelfTestP3}: every tick B's frame position and velocity must
 * equal A's bit for bit.
 */
final class SelfTestP3Rest {
    private static final int X0 = SelfTestPart.origin(1), Z0 = SelfTestPart.origin(1) + 256;
    private static final int[] LATTICES = {-1, -2, -3, 1, 2};
    private static final String[] SCENARIOS = {"arrow into a wall", "arrow into a body", "snowball", "fireball", "primed TNT", "TNT minecart",
            "falling anvil", "pressure plate", "detector rail", "steered boat"};
    private static final int ARROW = 0, ARROW_BODY = 1, SNOWBALL = 2, FIREBALL = 3, TNT = 4, TNT_CART = 5, ANVIL = 6, PLATE = 7, DETECTOR = 8, BOAT = 9;
    /** Built after the gaps scenarios, started after they have finished (tick 171). */
    private static final int BUILD = 3, START = 175, TICKS = 60;
    /** The bodies on the plate and the rail are taken away at this tick: both must release. */
    private static final int LEAVE = 30;
    private static final float HEALTH = 200.0F;

    private final List<Pair> pairs = new ArrayList<>();
    private final SelfTestP3Portals portals = new SelfTestP3Portals();

    private record Cell(int dx, int dy, int dz, BlockState state) {}

    private static final class Pair {
        final int k, s, ax, ay, az;
        Entity a, b;
        /** The bodies that are hit (an arrow's target, the pig beside the TNT, the pig under the anvil). */
        Pig pigA, pigB;
        int same, goneAt = -1;
        String mismatch;
        double maxX = -1e9, startX;
        Vec3 lastVa = Vec3.ZERO, lastVb = Vec3.ZERO, endA = Vec3.ZERO;
        boolean stuck, wide = true, exact = true, riderNear = true, fireA, fireB;
        int powered, flicker = -1, differs = -1;
        boolean poweredAtEnd;
        float tntPower = -1.0F, cartPower = -1.0F, seenA = HEALTH, seenB = HEALTH;
        String hits = "";
        float tookA = -1.0F, tookB = -1.0F;

        Pair(int k, int s, int ax, int ay, int az) {
            this.k = k;
            this.s = s;
            this.ax = ax;
            this.ay = ay;
            this.az = az;
        }

        String name() {
            return SCENARIOS[s] + " at lattice " + k;
        }
    }

    private static List<Cell> template(int s) {
        List<Cell> c = new ArrayList<>();
        BlockState stone = Blocks.STONE.defaultBlockState();
        for (int x = 0; x < 12; x++) for (int z = 0; z < 4; z++) c.add(new Cell(x, -1, z, stone));
        switch (s) {
            case ARROW -> wall(c, 8, 4);
            case SNOWBALL, FIREBALL -> wall(c, 6, 4);
            case BOAT -> wall(c, 4, 3);
            case PLATE -> c.add(new Cell(2, 0, 1, Blocks.STONE_PRESSURE_PLATE.defaultBlockState()));
            case DETECTOR -> {
                BlockState flat = Blocks.RAIL.defaultBlockState().setValue(RailBlock.SHAPE, RailShape.EAST_WEST);
                c.add(new Cell(1, 0, 1, flat));
                c.add(new Cell(3, 0, 1, flat));
                c.add(new Cell(2, 0, 1, Blocks.DETECTOR_RAIL.defaultBlockState().setValue(DetectorRailBlock.SHAPE, RailShape.EAST_WEST)));
            }
            default -> {
            }
        }
        return c;
    }

    private static void wall(List<Cell> c, int x, int height) {
        for (int z = 0; z < 4; z++) for (int y = 0; y < height; y++) c.add(new Cell(x, y, z, Blocks.STONE.defaultBlockState()));
    }

    /** Where the body starts, relative to the region's corner (frame units). */
    private static Vec3 start(int s) {
        return switch (s) {
            case ARROW, SNOWBALL -> new Vec3(1.5D, 1.5D, 1.5D);
            case ARROW_BODY -> new Vec3(1.5D, 0.5D, 1.5D);
            case FIREBALL -> new Vec3(1.5D, 0.5D, 1.5D);
            case TNT -> new Vec3(1.5D, 2.0D, 1.5D);
            case TNT_CART -> new Vec3(1.5D, 4.0D, 1.5D);
            case ANVIL -> new Vec3(1.5D, 3.625D, 1.5D);
            case PLATE -> new Vec3(2.5D, 0.0D, 1.5D);
            case DETECTOR -> new Vec3(2.5D, 0.0625D, 1.5D);
            default -> new Vec3(0.75D, 0.0D, 1.5D);
        };
    }

    /** The body's starting velocity (frame units). */
    private static Vec3 velocity(int s) {
        return switch (s) {
            case ARROW -> new Vec3(1.0D, 0.125D, 0.0D);
            case ARROW_BODY -> new Vec3(1.5D, 0.0D, 0.0D);
            case SNOWBALL -> new Vec3(0.75D, 0.25D, 0.0D);
            case FIREBALL -> new Vec3(0.5D, 0.0D, 0.0D);
            default -> Vec3.ZERO;
        };
    }

    /** Where the hit body stands (frame units), or null. */
    private static @Nullable Vec3 target(int s) {
        return switch (s) {
            //#if MC >= 1.21.11
            case ARROW_BODY -> new Vec3(6.5D, 0.0D, 1.5D);
            //#else
            //$$ // Before 1.21.11 an arrow's step clips only the margin-inflated box and misses a body whose inflated box
            //$$ // holds the step's start (vanilla's tunnelling): at 6.5 the fourth step starts 0.095 before the box with
            //$$ // a 0.1 margin. Half a block further the step starts outside it (D421).
            //$$ case ARROW_BODY -> new Vec3(7.0D, 0.0D, 1.5D);
            //#endif
            case TNT -> new Vec3(5.5D, 0.0D, 1.5D);
            case ANVIL -> new Vec3(1.5D, 0.0D, 1.5D);
            default -> null;
        };
    }

    void place(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        if (tick == BUILD) build(world, w);
        else if (tick == START) spawn(server, world, w);
        else if (tick > START && tick <= START + TICKS) {
            int t = tick - START;
            for (Pair p : pairs) {
                if (p.s == BOAT) drive(w, p, t);
                else compare(world, w, p, t);
            }
        } else if (tick == START + TICKS + 1) finish(world, w);
        portals.place(server, world, w, tick);
    }

    void verify(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        portals.verify(server, world, w, tick);
    }

    // ------------------------------------------------------------------ building

    private void build(ServerLevel world, LatticeWorld w) {
        LatticeLevel.blastProbe = this::noteBlast;
        boolean placed = true;
        for (int li = 0; li < LATTICES.length; li++) {
            int k = LATTICES[li];
            for (int s = 0; s < SCENARIOS.length; s++) {
                int ax = X0 + 16 * s, ay = SelfTestP3.baseY(k), az = Z0 + 16 * li;
                Pair p = new Pair(k, s, ax, ay, az);
                pairs.add(p);
                SelfTest.forceArea(world, ax - 2, az - 2, ax + 14, az + 6, true);
                SelfTestP3.clear(world, new AABB(ax - 2, ay - 3, az - 2, ax + 14, ay + 8, az + 6));
                AABB b = SelfTestP3.worldBox(w, k, ax - 2, ay - 3, az - 2, ax + 14, ay + 8, az + 6);
                SelfTest.forceArea(world, (int) Math.floor(b.minX), (int) Math.floor(b.minZ), (int) Math.floor(b.maxX), (int) Math.floor(b.maxZ), true);
                SelfTestP3.clear(world, b);
            }
        }
        for (Pair p : pairs) {
            int ox = SelfTestP3.offX(p.k), oy = SelfTestP3.offY(w, p.k);
            for (Cell c : template(p.s)) {
                world.setBlock(new BlockPos(p.ax + c.dx, p.ay + c.dy, p.az + c.dz), c.state, Block.UPDATE_ALL);
                String err = w.place(p.k, p.ax + c.dx + ox, p.ay + c.dy + oy, p.az + c.dz + ox, c.state, false);
                if (err != null) {
                    placed = false;
                    SelfTest.check(false, "P3 rest " + p.name() + ": lattice placement refused (" + err + ")");
                }
            }
        }
        SelfTest.settle(w);
        SelfTest.check(placed, "P3 rest: every scenario is built in the world and through the octree at lattices -1, -2, -3, 1 and 2");
    }

    private static Vec3 worldPoint(LatticeWorld w, int k, Vec3 at) {
        int ox = SelfTestP3.offX(k), oy = SelfTestP3.offY(w, k);
        return new Vec3(Math.scalb(at.x + ox, k), Math.scalb(at.y + oy, k), Math.scalb(at.z + ox, k));
    }

    /** Region A's point as a position in region B's lattice level (the frame coordinates B's bodies move in). */
    private static Vec3 framePoint(int k, Vec3 at) {
        return at.add(0.0D, SelfTestP3.shift(k), 0.0D);
    }

    private static @Nullable LatticeLevel levelOf(LatticeWorld w, Pair p) {
        int ox = SelfTestP3.offX(p.k), oy = SelfTestP3.offY(w, p.k);
        return w.levelOrCreate(p.k, p.ax + ox, p.ay + oy, p.az + ox);
    }

    private static BlockState stateA(ServerLevel world, Pair p, int dx, int dy, int dz) {
        return world.getBlockState(new BlockPos(p.ax + dx, p.ay + dy, p.az + dz));
    }

    private static LatticeOctree.Info<BlockState> infoB(LatticeWorld w, Pair p, int dx, int dy, int dz) {
        int ox = SelfTestP3.offX(p.k), oy = SelfTestP3.offY(w, p.k);
        return w.classify(p.k, p.ax + dx + ox, p.ay + dy + oy, p.az + dz + ox);
    }

    // ------------------------------------------------------------------ bodies

    private void spawn(MinecraftServer server, ServerLevel world, LatticeWorld w) {
        for (Pair p : pairs) {
            Vec3 at = start(p.s).add(p.ax, p.ay, p.az);
            Vec3 bw = worldPoint(w, p.k, at);
            p.startX = at.x;
            Vec3 t = target(p.s);
            if (t != null) {
                p.pigA = pig(world, t.add(p.ax, p.ay, p.az), null);
                p.pigB = pig(world, worldPoint(w, p.k, t.add(p.ax, p.ay, p.az)), Math.scalb(1.0D, p.k));
            }
            if (p.s == BOAT) {
                int n = pairs.indexOf(p);
                p.a = boat(world, at, 0);
                p.b = boat(world, bw, p.k);
                p.pigA = null;
                mount(player(server, world, "gb_p3c_a" + n, at), p.a);
                mount(player(server, world, "gb_p3c_b" + n, bw), p.b);
            } else {
                p.a = body(world, w, p, at, false);
                p.b = body(world, w, p, at, true);
            }
        }
        boolean power = true;
        StringBuilder got = new StringBuilder();
        for (Pair p : pairs) {
            if (p.s != TNT) continue;
            float pa = ((PrimedTntAccessor) p.a).gb$power(), pb = ((PrimedTntAccessor) p.b).gb$power();
            p.tntPower = pb;
            power &= pa == 4.0F && pb == (float) Math.scalb(4.0D, p.k) && Exporter.home(p.b) == p.k;
            got.append(got.isEmpty() ? "" : ", ").append(pb);
        }
        SelfTest.check(power, "P3 rest: TNT primed in lattice k is a world body with home k and power 4 x 2^k in world units (" + got + ")");
    }

    private static Pig pig(ServerLevel world, Vec3 at, @Nullable Double size) {
        Pig pig = EntityTypes.PIG.create(world, EntitySpawnReason.COMMAND);
        if (size != null) Bodies.setTestSize(pig, size);
        pig.refreshDimensions();
        pig.snapTo(at.x, at.y, at.z, -90.0F, 0.0F);
        pig.setDeltaMovement(Vec3.ZERO);
        pig.setPersistenceRequired();
        pig.setSilent(true);
        pig.getGoalSelector().removeAllGoals(g -> true);
        pig.getAttribute(Attributes.MAX_HEALTH).setBaseValue(HEALTH);
        pig.setHealth(HEALTH);
        world.addFreshEntity(pig);
        return pig;
    }

    /** A body of the scenario at region A's point {@code at}: the size-1 reference, or the body of lattice k in region B. */
    private static Entity body(ServerLevel world, LatticeWorld w, Pair p, Vec3 at, boolean lattice) {
        int k = lattice ? p.k : 0;
        double f = Math.scalb(1.0D, k);
        Vec3 pos = lattice ? worldPoint(w, k, at) : at;
        Entity e;
        switch (p.s) {
            case PLATE -> {
                Pig pig = pig(world, pos, lattice ? f : null);
                pig.setPermanentlyInvulnerable(true);
                return pig;
            }
            case TNT -> {
                // through the real path: primed in the lattice level, exported by P5 (home tag, power x 2^k)
                PrimedTnt tnt;
                LatticeLevel l = lattice ? levelOf(w, p) : null;
                if (l != null) {
                    Vec3 fp = framePoint(k, at);
                    tnt = new PrimedTnt(l, fp.x, fp.y, fp.z, null);
                    l.addFreshEntity(tnt);
                    matterOnly(tnt);
                } else {
                    tnt = new PrimedTnt(world, at.x, at.y, at.z, null);
                    world.addFreshEntity(tnt);
                }
                tnt.setDeltaMovement(Vec3.ZERO);
                tnt.setFuse(30);
                return tnt;
            }
            case ANVIL -> {
                // an anvil that starts to fall: in the lattice level for B (exported with its home, as P5 does)
                FallingBlockEntity anvil;
                LatticeLevel l = lattice ? levelOf(w, p) : null;
                Vec3 fp = lattice ? framePoint(k, at) : at;
                anvil = FallingBlockEntity.fall(l != null ? l : world, BlockPos.containing(fp), Blocks.ANVIL.defaultBlockState());
                anvil.setHurtsEntities(2.0F, 40);
                if (l != null) matterOnly(anvil);
                anvil.setPos(pos.x, pos.y, pos.z);
                anvil.setDeltaMovement(Vec3.ZERO);
                return anvil;
            }
            case ARROW, ARROW_BODY -> e = EntityTypes.ARROW.create(world, EntitySpawnReason.COMMAND);
            case SNOWBALL -> e = EntityTypes.SNOWBALL.create(world, EntitySpawnReason.COMMAND);
            case FIREBALL -> e = EntityTypes.SMALL_FIREBALL.create(world, EntitySpawnReason.COMMAND);
            case TNT_CART -> e = EntityTypes.TNT_MINECART.create(world, EntitySpawnReason.COMMAND);
            default -> e = EntityTypes.MINECART.create(world, EntitySpawnReason.COMMAND);
        }
        e.snapTo(pos.x, pos.y, pos.z, 0.0F, 0.0F);
        if (k != 0) e.addTag(Exporter.HOME + k);
        e.setDeltaMovement(velocity(p.s).scale(f));
        world.addFreshEntity(e);
        return e;
    }

    /**
     * In self-tests the exporter also records a test size for what it
     * exports, computed from the body's size after the home tag is on it:
     * 2^k twice. The bodies here are matter of lattice k by their home tag
     * alone, as in a world without Gulliver.
     */
    private static void matterOnly(Entity e) {
        Bodies.setTestSize(e, null);
        e.refreshDimensions();
    }

    private void compare(ServerLevel world, LatticeWorld w, Pair p, int t) {
        if (p.pigA != null && p.pigA.getHealth() != p.seenA) {
            p.seenA = p.pigA.getHealth();
            p.hits += " [size 1: " + (HEALTH - p.seenA) + " by tick " + t + "]";
        }
        if (p.pigB != null && p.pigB.getHealth() != p.seenB) {
            p.seenB = p.pigB.getHealth();
            p.hits += " [lattice: " + (HEALTH - p.seenB) + " by tick " + t + "]";
        }
        if (p.s == PLATE || p.s == DETECTOR) switches(world, w, p, t);
        if (p.mismatch != null || p.goneAt >= 0) return;
        if (p.a.isRemoved() || p.b.isRemoved()) {
            if (p.a.isRemoved() && p.b.isRemoved()) {
                p.goneAt = p.same;
                // what the hit bodies took, read in the tick of the hit (a pig pushed out of the landed anvil may walk off the platform later)
                p.tookA = loss(p.pigA);
                p.tookB = loss(p.pigB);
                // the fire a fireball leaves, seen in the tick it lands (fire on stone may burn out later)
                p.fireA = stateA(world, p, 5, 0, 1).is(Blocks.FIRE);
                p.fireB = real(infoB(w, p, 5, 0, 1), Blocks.FIRE);
            }
            else {
                p.mismatch = "tick " + p.same + ": one body was removed (size 1 " + p.a.isRemoved() + ", lattice " + p.b.isRemoved() + ")";
                if (p.s == ARROW_BODY && !p.b.isRemoved() && p.pigB != null && ScaleFrame.enterBody(p.b)) {
                    try {
                        p.mismatch += " [lattice arrow in its frame at " + p.b.position() + " moving " + p.b.getDeltaMovement() + ", sees "
                                + p.b.level().getEntities(p.b, p.b.getBoundingBox().inflate(8.0D), e -> true).size() + " bodies, the target's box there "
                                + gulliverblocks.frame.EntityWindow.frameBox(p.pigB) + ", in the world " + p.pigB.getBoundingBox() + "]";
                    } finally {
                        ScaleFrame.exit(p.b);
                    }
                }
            }
            return;
        }
        String m = difference(p);
        if (m != null) {
            p.mismatch = "tick " + p.same + ": " + m;
            return;
        }
        if (Math.abs(p.b.getBbWidth() - p.a.getBbWidth() * Math.scalb(1.0F, p.k)) > 1e-6F) p.wide = false;
        p.same++;
        p.maxX = Math.max(p.maxX, p.a.getX() - p.startX);
        p.lastVa = p.a.getDeltaMovement();
        p.lastVb = p.b.getDeltaMovement();
        p.endA = p.a.position();
        //#if MC >= 1.21.2
        p.stuck = p.a.getDeltaMovement().equals(Vec3.ZERO) && p.b.getDeltaMovement().equals(Vec3.ZERO);
        //#else
        //$$ // before 1.21.2 an arrow at rest keeps a velocity: its in-ground flag says it stuck (D452)
        //$$ p.stuck = (p.a.getDeltaMovement().equals(Vec3.ZERO) || p.a instanceof net.minecraft.world.entity.projectile.AbstractArrow aa
        //$$         && ((gulliverblocks.mixin.projectile.AbstractArrowGroundAccessorClassic) aa).gb$inGround())
        //$$         && (p.b.getDeltaMovement().equals(Vec3.ZERO) || p.b instanceof net.minecraft.world.entity.projectile.AbstractArrow ab
        //$$         && ((gulliverblocks.mixin.projectile.AbstractArrowGroundAccessorClassic) ab).gb$inGround());
        //#endif
    }

    /** The plate or rail under the body: powered alike every tick; the bodies leave at {@link #LEAVE}. */
    private void switches(ServerLevel world, LatticeWorld w, Pair p, int t) {
        BlockState a = stateA(world, p, 2, 0, 1), b = infoB(w, p, 2, 0, 1).state();
        boolean pa = powered(a), pb = powered(b);
        if (pa != pb && p.differs < 0) p.differs = t;
        if (pa && pb) p.powered++;
        if (t > 3 && t <= LEAVE && !pb && p.flicker < 0) p.flicker = t;
        p.poweredAtEnd = pa || pb;
        if (t == LEAVE) {
            if (p.goneAt < 0 && p.mismatch == null) p.goneAt = p.same;
            p.a.discard();
            p.b.discard();
        }
    }

    private static boolean powered(BlockState s) {
        if (s.is(Blocks.STONE_PRESSURE_PLATE)) return s.getValue(PressurePlateBlock.POWERED);
        return s.is(Blocks.DETECTOR_RAIL) && s.getValue(DetectorRailBlock.POWERED);
    }

    /** What differs between the size-1 body and the lattice body in its frame, or null. */
    private static @Nullable String difference(Pair p) {
        ScaleFrame.State st = ScaleFrame.state(p.b);
        if (st == null || st.lattice() != p.k || st.frameLevel() == null || st.frameLevel().lattice() != p.k)
            return "the lattice body is not in lattice " + p.k + "'s frame (" + (st == null ? "no frame" : st.lattice()) + ")";
        Vec3 pa = p.a.position().add(0.0D, SelfTestP3.shift(p.k), 0.0D), fb = st.framePosition();
        Vec3 va = p.a.getDeltaMovement(), vb = p.b.getDeltaMovement().scale(Math.scalb(1.0D, -p.k));
        Vec3 wb = p.b.position(), wexp = ScaleFrame.toWorld(st.frameLevel(), pa);
        if (!SelfTestP3.bits(pa, fb)) return "position " + pa + " vs frame " + fb;
        if (!SelfTestP3.bits(va, vb)) return "velocity " + va + " vs " + vb;
        if (Math.abs(wb.x - wexp.x) > Math.ulp(wexp.x) || Math.abs(wb.y - wexp.y) > Math.ulp(wexp.y) || Math.abs(wb.z - wexp.z) > Math.ulp(wexp.z))
            return "world position " + wb + " vs " + wexp;
        if (p.a.onGround() != p.b.onGround()) return "onGround " + p.a.onGround() + " vs " + p.b.onGround();
        if (p.a.horizontalCollision != p.b.horizontalCollision) return "horizontalCollision";
        if (p.a.isInWater() != p.b.isInWater()) return "isInWater " + p.a.isInWater() + " vs " + p.b.isInWater();
        if (Double.compare(p.a.fallDistance, Math.scalb(p.b.fallDistance, -p.k)) != 0)
            return "fallDistance " + p.a.fallDistance + " vs " + Math.scalb(p.b.fallDistance, -p.k);
        return null;
    }

    // ------------------------------------------------------------------ the steered boat

    private static Entity boat(ServerLevel world, Vec3 at, int k) {
        Entity e = EntityTypes.OAK_BOAT.create(world, EntitySpawnReason.COMMAND);
        e.snapTo(at.x, at.y, at.z, 0.0F, 0.0F);
        if (k != 0) e.addTag(Exporter.HOME + k);
        world.addFreshEntity(e);
        return e;
    }

    /** A player with a listener but no channel, outside the level's entity sections (as in the gaps test). */
    private static ServerPlayer player(MinecraftServer server, ServerLevel world, String name, Vec3 at) {
        GameProfile profile = new GameProfile(UUID.nameUUIDFromBytes(name.getBytes()), name);
        ServerPlayer p = new ServerPlayer(server, world, profile, ClientInformation.createDefault());
        p.snapTo(at.x, at.y, at.z, 0.0F, 0.0F);
        ServerGamePacketListenerImpl listener = new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND), p, CommonListenerCookie.createInitial(profile, false));
        listener.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
        return p;
    }

    /** Seats the player and answers the teleport the server sends a new rider, as its client would. */
    private static void mount(ServerPlayer p, Entity boat) {
        p.startRiding(boat, true, false);
        int id = ((ServerGamePacketListenerAccessor) p.connection).gb$p3cAwaitingTeleport();
        //#if MC >= 26.3
        p.connection.handleAcceptTeleportPacket(new ServerboundAcceptTeleportationPacket(id, p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot()));
        //#else
        //$$ p.connection.handleAcceptTeleportPacket(new ServerboundAcceptTeleportationPacket(id));
        //#endif
    }

    /**
     * The client's boat position at tick t (x relative to the region's
     * corner, frame units), NaN = no packet: along the floor, one move into
     * the wall (the boat is 1.375 wide: rejected, back to 3.0), one more
     * move, then nothing.
     */
    private static double script(int t) {
        if (t <= 9) return 0.75D + 0.25D * t;
        if (t == 10) return 4.0D;
        if (t == 11) return 3.25D;
        return Double.NaN;
    }

    private void drive(LatticeWorld w, Pair p, int t) {
        if (p.mismatch != null) return;
        ServerPlayer a = (ServerPlayer) p.a.getFirstPassenger(), b = (ServerPlayer) p.b.getFirstPassenger();
        if (a == null || b == null) {
            p.mismatch = "tick " + p.same + ": a rider left its boat";
            return;
        }
        a.connection.tick();
        b.connection.tick();
        double x = script(t);
        Vec3 wTarget = null;
        if (!Double.isNaN(x)) {
            Vec3 at = new Vec3(x + p.ax, p.ay, 1.5D + p.az);
            wTarget = worldPoint(w, p.k, at);
            //#if MC >= 26.3
            a.connection.handleMoveVehicle(new ServerboundMoveVehiclePacket(PositionAndRotation.of(at, 0.0F, 0.0F), true));
            b.connection.handleMoveVehicle(new ServerboundMoveVehiclePacket(PositionAndRotation.of(wTarget, 0.0F, 0.0F), true));
            //#else
            //$$ a.connection.handleMoveVehicle(new ServerboundMoveVehiclePacket(at, 0.0F, 0.0F, true));
            //$$ b.connection.handleMoveVehicle(new ServerboundMoveVehiclePacket(wTarget, 0.0F, 0.0F, true));
            //#endif
        }
        String m = difference(p);
        if (m != null) {
            p.mismatch = "tick " + p.same + ": " + m;
            return;
        }
        // an accepted move leaves the boat exactly where its client said, in world coordinates
        if (wTarget != null && t != 10 && !p.b.position().equals(wTarget)) p.exact = false;
        if (Math.abs(p.b.getBbWidth() - p.a.getBbWidth() * Math.scalb(1.0F, p.k)) > 1e-6F) p.wide = false;
        // the rider stays a world body: seated on the boat in world coordinates, never at frame coordinates
        if (b.position().distanceTo(p.b.position()) > 3.0D * Math.max(1.0D, Math.scalb(1.0D, p.k))) p.riderNear = false;
        p.same++;
        p.maxX = Math.max(p.maxX, p.a.getX() - p.startX);
        p.endA = p.a.position();
    }

    // ------------------------------------------------------------------ results

    private void finish(ServerLevel world, LatticeWorld w) {
        LatticeLevel.blastProbe = null;
        boolean wide = true;
        for (Pair p : pairs) {
            boolean ends = p.s != ARROW && p.s != BOAT;
            boolean all = p.mismatch == null && (ends ? p.goneAt > 2 : p.same == TICKS);
            SelfTest.check(all, "P3 rest " + p.name() + ": the lattice body moves bit-identically to size 1 in its frame for " + p.same + "/"
                    + (ends && p.goneAt >= 0 ? p.goneAt : TICKS) + " ticks" + (ends ? " and both end in the same tick" : "")
                    + (p.mismatch == null ? "" : " (first mismatch at " + p.mismatch + ")"));
            String what = what(world, w, p);
            SelfTest.check(what == null, "P3 rest " + p.name() + ": the scenario happened" + (what == null ? "" : " - " + what));
            wide &= p.wide;
        }
        SelfTest.check(wide, "P3 rest: projectiles, TNT, anvils and steered boats of lattice k have real dimensions (width x 2^k)");
        for (Pair p : pairs) {
            for (Entity e : new Entity[]{p.a, p.b, p.pigA, p.pigB}) {
                if (e == null) continue;
                for (Entity rider : List.copyOf(e.getPassengers())) rider.stopRiding();
                Bodies.setTestSize(e, null);
                if (!e.isRemoved()) e.discard();
            }
            SelfTest.forceArea(world, p.ax - 2, p.az - 2, p.ax + 14, p.az + 6, false);
            AABB b = SelfTestP3.worldBox(w, p.k, p.ax - 2, p.ay - 3, p.az - 2, p.ax + 14, p.ay + 8, p.az + 6);
            SelfTest.forceArea(world, (int) Math.floor(b.minX), (int) Math.floor(b.minZ), (int) Math.floor(b.maxX), (int) Math.floor(b.maxZ), false);
        }
    }

    private static float loss(@Nullable Pig pig) {
        return pig == null ? -1.0F : HEALTH - pig.getHealth();
    }

    private static boolean real(LatticeOctree.Info<BlockState> info, Block block) {
        return info.kind() == LatticeOctree.Kind.REAL && info.state().is(block);
    }

    private @Nullable String what(ServerLevel world, LatticeWorld w, Pair p) {
        double f = Math.scalb(1.0D, p.k);
        float la = p.tookA, lb = p.tookB;
        switch (p.s) {
            case ARROW: {
                double x = p.endA.x - p.ax;
                return p.stuck && x > 7.8D && x <= 8.0D ? null : "the arrows don't stick in the wall (x " + x + ", at rest " + p.stuck + ")";
            }
            case ARROW_BODY: {
                // vanilla: ceil(speed x base damage 2), on each arrow's speed in its own frame, times sqrt(arrow size / body
                // size) (R6 projectiles, D347): the arrow of lattice k hits the body of lattice k as size 1 hits size 1
                float ea = net.minecraft.util.Mth.ceil((float) p.lastVa.length() * 2.0D);
                float eb = net.minecraft.util.Mth.ceil((float) p.lastVb.scale(1.0D / f).length() * 2.0D);
                return la == ea && lb == eb && la >= 3.0F ? null
                        : "the bodies took " + la + " and " + lb + ", expected " + ea + " and " + eb + " (by the arrows' frame speed and size;"
                        + " the size-1 arrow ended at " + p.endA + ", its pig at " + (p.pigA == null ? "-" : p.pigA.position()) + p.hits + ")";
            }
            case SNOWBALL:
                return p.maxX > 3.0D ? null : "the snowballs didn't fly to the wall (" + p.maxX + ")";
            case FIREBALL: {
                return p.fireA && p.fireB ? null : "no fire where the fireballs hit the wall (world " + p.fireA + ", lattice " + p.fireB + ": "
                        + infoB(w, p, 5, 0, 1).kind() + " " + infoB(w, p, 5, 0, 1).state() + ")";
            }
            case TNT: {
                boolean a = stateA(world, p, 1, -1, 1).isAir(), b = !real(infoB(w, p, 1, -1, 1), Blocks.STONE);
                // entity damage is (e^2 + e) / 2 x 7 x 2 x power + 1 with the same e in both: B's power is 4 x 2^k
                float eb = (la - 1.0F) * (float) f + 1.0F;
                //#if MC >= 1.20.5
                return a && b && la > 5.0F && Math.abs(lb - eb) <= 0.03F * eb + 0.01F ? null
                //#else
                //$$ // before 1.20.5 vanilla cuts the damage to whole points: A's true damage is between la and la + 1, B's that times the power (cut too)
                //$$ double low = Math.floor((la - 1.0F) * f) + 1.0D, high = Math.floor(la * f) + 1.0D;
                //$$ return a && b && la > 5.0F && lb >= low && lb <= high ? null
                //#endif
                        : "floor under the TNT gone: world " + a + ", lattice " + b + "; the bodies 4 blocks away took " + la + " and " + lb
                        + " (expected " + eb + " for power " + p.tntPower + ")" + p.hits;
            }
            case TNT_CART: {
                boolean a = stateA(world, p, 1, -1, 1).isAir(), b = !real(infoB(w, p, 1, -1, 1), Blocks.STONE);
                float lo = (float) (4.0D * f), hi = (float) (11.5D * f);
                return a && b && p.cartPower >= lo && p.cartPower <= hi ? null
                        : "floor under the cart gone: world " + a + ", lattice " + b + "; world power " + p.cartPower + " (expected " + lo + " to " + hi + ")";
            }
            case ANVIL: {
                //#if MC >= 1.21.2
                // vanilla: 2 per block beyond the first, counted in world blocks: the anvil of lattice k fell 3.625 x 2^k
                float eb = 2.0F * Math.max(0, net.minecraft.util.Mth.ceil(3.625D * f - 1.0D));
                //#else
                //$$ // vanilla: 2 per block beyond the first, counted in world blocks; before 1.21.2 a fall counts up to the landing
                //$$ // move (gravity 0.04, drag 0.98 a tick): the drops before it, the same in the anvil's frame (D452)
                //$$ double v = 0.0D, counted = 0.0D;
                //$$ while (counted + (v = v * 0.98D + 0.04D) < 3.625D) counted += v;
                //$$ float eb = 2.0F * Math.max(0, net.minecraft.util.Mth.ceil(counted * f - 1.0D));
                //#endif
                boolean a = stateA(world, p, 1, 0, 1).is(net.minecraft.tags.BlockTags.ANVIL);
                boolean b = infoB(w, p, 1, 0, 1).kind() == LatticeOctree.Kind.REAL && infoB(w, p, 1, 0, 1).state().is(net.minecraft.tags.BlockTags.ANVIL);
                return la == 6.0F && lb == eb && a && b ? null
                        : "the bodies under the anvils took " + la + " (6) and " + lb + " (" + eb + "); landed as blocks: world " + a + ", lattice " + b + p.hits;
            }
            case PLATE, DETECTOR:
                return p.differs < 0 && p.flicker < 0 && p.powered >= LEAVE - 4 && !p.poweredAtEnd ? null
                        : "powered alike for " + p.powered + " ticks; first difference at tick " + p.differs + ", the lattice one lost its body at tick "
                        + p.flicker + " (the scheduled re-check), still powered at the end " + p.poweredAtEnd;
            default: {
                double x = p.endA.x - p.startX;
                return p.maxX == 2.5D && x == 2.5D && p.exact && p.riderNear ? null
                        : "the boats end at " + x + " (2.5: 3.25 after the move into the wall was sent back to 3.0), furthest " + p.maxX
                        + "; accepted moves exact in the world: " + p.exact + ", the rider stays seated in world coordinates: " + p.riderNear;
            }
        }
    }

    /** Called by the lattice level when an explosion set off in a frame is passed to the world: the TNT minecarts' world power. */
    void noteBlast(Entity source, Float worldPower) {
        for (Pair p : pairs) if (p.s == TNT_CART && p.b == source) p.cartPower = worldPower;
    }
}
