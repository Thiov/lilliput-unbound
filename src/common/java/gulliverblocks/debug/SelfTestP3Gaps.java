package gulliverblocks.debug;

import com.mojang.authlib.GameProfile;
import gulliverblocks.api.Bodies;
import gulliverblocks.api.ItemScale;
import gulliverblocks.frame.ScaleFrame;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.LatticeOctree;
import gulliverblocks.matter.Exporter;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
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
 * P3 gaps self-test (part of P3's area, index 1): non-living bodies and
 * server players in their Scale Frames, with the harness of
 * {@link SelfTestP3}. Region A is built in the world, region B through the
 * octree at lattice k so that B's frame coordinates are A's world
 * coordinates.
 *
 * Non-living bodies (an item entity, a falling block, a boat, a minecart)
 * run at size 1 in A and as matter of lattice k in B (a scaled item, a
 * home tag: no test size, the path a world without Gulliver takes); every
 * tick B's frame position and velocity must equal A's bit for bit.
 *
 * Players are driven by the same position packets, B's mapped to the
 * world: after every packet the server's result for B, in its frame, must
 * equal the result for A bit for bit, also when the move is rejected.
 */
final class SelfTestP3Gaps {
    private static final int X0 = SelfTestPart.origin(1), Z0 = SelfTestPart.origin(1) + 128;
    private static final int[] LATTICES = {-1, -2, -3, 1, 2};
    private static final String[] SCENARIOS = {"item", "item in a hole", "item in water", "falling sand", "boat on water", "boat on ice",
            "minecart", "player walk", "player fall", "player wall", "player on world blocks"};
    private static final int ITEM = 0, HOLE = 1, FLOAT = 2, SAND = 3, BOAT = 4, BOAT_ICE = 5, CART = 6, WALK = 7, FALL = 8, WALL = 9, COVERS = 10;
    /** Built one tick after P3's scenarios, started after P3 has finished. */
    private static final int BUILD = 2, START = 110, TICKS = 60;

    /**
     * Water gets a roof: open to the sky it freezes at random where the
     * biome is cold at the region's height (random ticks; the world's
     * biome for A, the mapped one for B), and the bodies would meet ice in
     * one region only.
     */
    private static final int ROOF = 6;

    private final List<Pair> pairs = new ArrayList<>();
    private ItemEntity onCovers;
    private FallingBlockEntity exported;
    private int coverY;

    private record Cell(int dx, int dy, int dz, BlockState state) {}

    private static final class Pair {
        final int k, s, ax, ay, az;
        Entity a, b;
        int same, landedAt = -1;
        String mismatch;
        double maxX = -1e9, endY, startX;
        boolean wet, endWet, ground, wide = true, exact = true, floating;
        double endVy;
        float healthA = -1, healthB = -1;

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

        boolean player() {
            return s >= WALK;
        }
    }

    private static List<Cell> template(int s) {
        List<Cell> c = new ArrayList<>();
        BlockState stone = Blocks.STONE.defaultBlockState(), water = Blocks.WATER.defaultBlockState();
        switch (s) {
            case ITEM, SAND -> square(c, 3, -1, stone);
            case HOLE -> {
                square(c, 3, -2, stone);
                for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) if (x != 1 || z != 1) c.add(new Cell(x, -1, z, stone));
            }
            case FLOAT -> {
                square(c, 3, -1, stone);
                for (int y = 0; y < 2; y++) for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) c.add(new Cell(x, y, z, x == 1 && z == 1 ? water : stone));
                square(c, 3, ROOF, stone);
            }
            case BOAT -> {
                square(c, 5, -1, stone);
                for (int y = 0; y < 2; y++) for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++)
                    c.add(new Cell(x, y, z, x == 0 || x == 4 || z == 0 || z == 4 ? stone : water));
                square(c, 5, ROOF, stone);
            }
            case BOAT_ICE -> floor(c, Blocks.ICE.defaultBlockState());
            case CART -> {
                // two rails on a step, a slope down to the east, a straight run and a block at its end
                floor(c, stone);
                c.add(new Cell(0, 0, 1, stone));
                c.add(new Cell(1, 0, 1, stone));
                c.add(new Cell(11, 0, 1, stone));
                BlockState flat = Blocks.RAIL.defaultBlockState().setValue(RailBlock.SHAPE, RailShape.EAST_WEST);
                c.add(new Cell(0, 1, 1, flat));
                c.add(new Cell(1, 1, 1, flat));
                for (int x = 10; x >= 3; x--) c.add(new Cell(x, 0, 1, flat));
                c.add(new Cell(2, 0, 1, Blocks.RAIL.defaultBlockState().setValue(RailBlock.SHAPE, RailShape.ASCENDING_WEST)));
            }
            case FALL -> {
                floor(c, stone);
                for (int x = 0; x < 2; x++) for (int z = 0; z < 4; z++) for (int y = 0; y < 4; y++) c.add(new Cell(x, y, z, stone));
            }
            case WALL -> {
                floor(c, stone);
                for (int z = 0; z < 4; z++) for (int y = 0; y < 3; y++) c.add(new Cell(4, y, z, stone));
            }
            default -> floor(c, stone);
        }
        return c;
    }

    private static void floor(List<Cell> c, BlockState state) {
        for (int x = 0; x < 12; x++) for (int z = 0; z < 4; z++) c.add(new Cell(x, -1, z, state));
    }

    private static void square(List<Cell> c, int n, int dy, BlockState state) {
        for (int x = 0; x < n; x++) for (int z = 0; z < n; z++) c.add(new Cell(x, dy, z, state));
    }

    /** Where the body starts, relative to the region's corner (frame units). */
    private static Vec3 start(int s) {
        return switch (s) {
            case ITEM -> new Vec3(1.5D, 2.0D, 1.5D);
            case HOLE -> new Vec3(1.5D, 1.0D, 1.5D);
            case FLOAT, SAND -> new Vec3(1.5D, 3.0D, 1.5D);
            case BOAT -> new Vec3(2.5D, 2.5D, 2.5D);
            case BOAT_ICE -> new Vec3(1.5D, 0.0D, 1.5D);
            case CART -> new Vec3(1.5D, 1.0625D, 1.5D);
            case FALL -> new Vec3(0.5D, 4.0D, 1.5D);
            default -> new Vec3(0.5D, 0.0D, 1.5D);
        };
    }

    void place(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        if (tick == BUILD) build(world, w);
        else if (tick == START) spawn(server, world, w);
        else if (tick > START && tick <= START + TICKS) {
            int t = tick - START;
            for (Pair p : pairs) {
                if (p.player()) drive(w, p, t);
                else compare(p);
            }
        } else if (tick == START + TICKS + 1) finish(world, w);
    }

    // ------------------------------------------------------------------ building

    private void build(ServerLevel world, LatticeWorld w) {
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
            if (p.s == COVERS) {
                // B has no lattice content: its floor is one layer of world stone whose top is at frame y = ay (covers or split cells in the frame)
                AABB f = SelfTestP3.worldBox(w, p.k, p.ax, p.ay - 1, p.az, p.ax + 12, p.ay, p.az + 4);
                int y = (int) Math.ceil(f.maxY) - 1;
                for (int x = (int) Math.floor(f.minX); x < Math.ceil(f.maxX); x++)
                    for (int z = (int) Math.floor(f.minZ); z < Math.ceil(f.maxZ); z++)
                        world.setBlock(new BlockPos(x, y, z), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
            }
            for (Cell c : template(p.s)) {
                world.setBlock(new BlockPos(p.ax + c.dx, p.ay + c.dy, p.az + c.dz), c.state, Block.UPDATE_ALL);
                if (p.s == COVERS) continue;
                String err = w.place(p.k, p.ax + c.dx + ox, p.ay + c.dy + oy, p.az + c.dz + ox, c.state, false);
                if (err != null) {
                    placed = false;
                    SelfTest.check(false, "P3 gaps " + p.name() + ": lattice placement refused (" + err + ")");
                }
            }
        }
        SelfTest.settle(w);
        SelfTest.check(placed, "P3 gaps: every scenario is built in the world and through the octree at lattices -1, -2, -3, 1 and 2");
    }

    private static Vec3 worldPoint(LatticeWorld w, int k, Vec3 at) {
        int ox = SelfTestP3.offX(k), oy = SelfTestP3.offY(w, k);
        return new Vec3(Math.scalb(at.x + ox, k), Math.scalb(at.y + oy, k), Math.scalb(at.z + ox, k));
    }

    // ------------------------------------------------------------------ bodies

    private void spawn(MinecraftServer server, ServerLevel world, LatticeWorld w) {
        boolean rails = true;
        for (Pair p : pairs) {
            if (p.s == CART) {
                int ox = SelfTestP3.offX(p.k), oy = SelfTestP3.offY(w, p.k);
                for (Cell c : template(CART)) {
                    BlockState a = world.getBlockState(new BlockPos(p.ax + c.dx, p.ay + c.dy, p.az + c.dz));
                    BlockState b = w.classify(p.k, p.ax + c.dx + ox, p.ay + c.dy + oy, p.az + c.dz + ox).state();
                    rails &= a == b && a == c.state;
                }
            }
            Vec3 at = start(p.s).add(p.ax, p.ay, p.az);
            Vec3 bw = worldPoint(w, p.k, at);
            p.startX = at.x;
            if (p.player()) {
                int n = pairs.indexOf(p);
                p.a = player(server, world, "gb_p3b_a" + n, at, null);
                p.b = player(server, world, "gb_p3b_b" + n, bw, Math.scalb(1.0D, p.k));
            } else {
                p.a = body(world, p, at, null);
                p.b = body(world, p, bw, p.a);
            }
        }
        SelfTest.check(rails, "P3 gaps: the minecart track has the same rail shapes in the world and in every lattice");

        // a 1/8 item over plain world blocks: no lattice content anywhere near, its frame sees the world as covers
        Pair first = pairs.get(0);
        coverY = first.ay;
        onCovers = new ItemEntity(world, first.ax + 6.5D, first.ay + 0.5D, first.az + 1.5D, ItemScale.with(new ItemStack(Items.STONE), -3), 0.0D, 0.0D, 0.0D);
        onCovers.setNeverPickUp();
        for (int x = 5; x < 8; x++) for (int z = 0; z < 3; z++) world.setBlock(new BlockPos(first.ax + x, first.ay - 1, first.az + z), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        world.addFreshEntity(onCovers);

        // sand that starts to fall inside lattice -3 is exported (P5) and must come back to lattice -3 when it lands
        Pair sand = pair(-3, SAND);
        if (sand != null) {
            int ox = SelfTestP3.offX(-3), oy = SelfTestP3.offY(w, -3);
            LatticeLevel l = w.levelOrCreate(-3, sand.ax + ox, sand.ay + 3 + oy, sand.az + ox);
            if (l != null) exported = FallingBlockEntity.fall(l, l.levelPos(sand.ax + ox, sand.ay + 3 + oy, sand.az + ox), Blocks.SAND.defaultBlockState());
        }
    }

    private @org.jspecify.annotations.Nullable Pair pair(int k, int s) {
        for (Pair p : pairs) if (p.k == k && p.s == s) return p;
        return null;
    }

    /** A body of the scenario; {@code a} null makes the size-1 reference, else the lattice-k body of matter. */
    private static Entity body(ServerLevel world, Pair p, Vec3 at, @org.jspecify.annotations.Nullable Entity a) {
        int k = a == null ? 0 : p.k;
        double f = Math.scalb(1.0D, k);
        Entity e;
        switch (p.s) {
            case ITEM, HOLE, FLOAT -> {
                ItemStack stack = ItemScale.with(new ItemStack(Items.STONE), k);
                ItemEntity item = new ItemEntity(world, at.x, at.y, at.z, stack, 0.0D, 0.0D, 0.0D);
                // a resting item moves only when (tickCount + id) % 4 == 0: both bodies must share that phase
                while (a != null && ((item.getId() - a.getId()) & 3) != 0) item = new ItemEntity(world, at.x, at.y, at.z, stack, 0.0D, 0.0D, 0.0D);
                item.setNeverPickUp();
                e = item;
            }
            case SAND -> e = EntityTypes.FALLING_BLOCK.create(world, EntitySpawnReason.COMMAND);
            case BOAT, BOAT_ICE -> e = EntityTypes.OAK_BOAT.create(world, EntitySpawnReason.COMMAND);
            default -> e = EntityTypes.MINECART.create(world, EntitySpawnReason.COMMAND);
        }
        if (!(e instanceof ItemEntity)) {
            e.snapTo(at.x, at.y, at.z, 0.0F, 0.0F);
            if (k != 0) e.addTag(Exporter.HOME + k);
        }
        e.setDeltaMovement(p.s == BOAT_ICE ? new Vec3(0.2D * f, 0.0D, 0.0D) : p.s == CART ? new Vec3(0.05D * f, 0.0D, 0.0D) : Vec3.ZERO);
        world.addFreshEntity(e);
        return e;
    }

    private void compare(Pair p) {
        if (p.mismatch != null || p.landedAt >= 0) return;
        if (p.a.isRemoved() || p.b.isRemoved()) {
            if (p.s == SAND && p.a.isRemoved() && p.b.isRemoved()) p.landedAt = p.same;
            else p.mismatch = "tick " + p.same + ": one body was removed (size 1 " + p.a.isRemoved() + ", lattice " + p.b.isRemoved() + ")";
            return;
        }
        String m = difference(p);
        if (m != null) {
            p.mismatch = "tick " + p.same + ": " + m;
            return;
        }
        if (Math.abs(p.b.getBbWidth() - p.a.getBbWidth() * Math.scalb(1.0F, p.k)) > 1e-6F) p.wide = false;
        p.same++;
        record(p);
    }

    private static void record(Pair p) {
        p.maxX = Math.max(p.maxX, p.a.getX() - p.startX);
        p.endY = p.a.getY() - p.ay;
        p.wet |= p.a.isInWater();
        p.endWet = p.a.isInWater();
        p.ground = p.a.onGround();
        p.endVy = p.a.getDeltaMovement().y;
    }

    /** What differs between the size-1 body and the lattice body in its frame, or null. */
    private static String difference(Pair p) {
        ScaleFrame.State st = ScaleFrame.state(p.b);
        if (st == null || st.lattice() != p.k || st.frameLevel() == null || st.frameLevel().lattice() != p.k)
            return "the lattice body is not in lattice " + p.k + "'s frame (" + (st == null ? "no frame" : st.lattice()) + ")";
        int shift = SelfTestP3.shift(p.k);
        Vec3 pa = p.a.position().add(0.0D, shift, 0.0D), fb = st.framePosition();
        Vec3 va = p.a.getDeltaMovement(), vb = p.b.getDeltaMovement().scale(Math.scalb(1.0D, -p.k));
        Vec3 wb = p.b.position(), wexp = ScaleFrame.toWorld(st.frameLevel(), pa);
        if (!SelfTestP3.bits(pa, fb)) return "position " + pa + " vs frame " + fb + " [size 1: ground " + p.a.onGround() + ", width " + p.a.getBbWidth()
                + ", on " + p.a.level().getBlockState(p.a.getOnPos()) + ", in " + p.a.level().getBlockState(p.a.blockPosition()) + ", others "
                + p.a.level().getEntities(p.a, p.a.getBoundingBox().inflate(1.0D)) + "; lattice: ground " + p.b.onGround() + ", width " + p.b.getBbWidth() + "]";
        if (!SelfTestP3.bits(va, vb)) return "velocity " + va + " vs " + vb;
        if (Math.abs(wb.x - wexp.x) > Math.ulp(wexp.x) || Math.abs(wb.y - wexp.y) > Math.ulp(wexp.y) || Math.abs(wb.z - wexp.z) > Math.ulp(wexp.z))
            return "world position " + wb + " vs " + wexp;
        if (p.a.onGround() != p.b.onGround()) return "onGround " + p.a.onGround() + " vs " + p.b.onGround();
        if (p.a.horizontalCollision != p.b.horizontalCollision) return "horizontalCollision";
        if (p.a.verticalCollisionBelow != p.b.verticalCollisionBelow) return "verticalCollisionBelow";
        if (p.a.isInWater() != p.b.isInWater()) return "isInWater " + p.a.isInWater() + " vs " + p.b.isInWater();
        if (Double.compare(p.a.fallDistance, Math.scalb(p.b.fallDistance, -p.k)) != 0)
            return "fallDistance " + p.a.fallDistance + " vs " + Math.scalb(p.b.fallDistance, -p.k);
        return null;
    }

    // ------------------------------------------------------------------ players

    /** A player with a listener but no channel, outside the level's entity sections: only its own packets and ticks move it. */
    private static ServerPlayer player(MinecraftServer server, ServerLevel world, String name, Vec3 at, Double size) {
        GameProfile profile = new GameProfile(UUID.nameUUIDFromBytes(name.getBytes()), name);
        ServerPlayer p = new ServerPlayer(server, world, profile, ClientInformation.createDefault());
        if (size != null) Bodies.setTestSize(p, size);
        p.refreshDimensions();
        p.snapTo(at.x, at.y, at.z, -90.0F, 0.0F);
        ServerGamePacketListenerImpl listener = new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND), p,
                CommonListenerCookie.createInitial(profile, false));
        listener.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
        return p;
    }

    /** The client's position at tick t (relative to the region's corner, frame units; x, y, z, then 1 = on ground), null = no packet. */
    private static double[] script(int s, int t) {
        switch (s) {
            case WALK, COVERS:
                return new double[]{0.5D + 0.25D * Math.min(t, 20), 0.0D, 1.5D, 1};
            case FALL: {
                // off the 4-high step, then down in five moves: a 4-block fall
                if (t <= 8) return new double[]{0.5D + 0.25D * t, 4.0D, 1.5D, t <= 7 ? 1 : 0};
                double[] ys = {3.75D, 3.25D, 2.5D, 1.5D, 0.0D};
                int i = Math.min(t - 9, 4);
                return new double[]{2.5D, ys[i], 1.5D, i == 4 ? 1 : 0};
            }
            default: {
                // up to the wall, one move into it (rejected: back to 3.5), one more move (ignored: a teleport is pending)
                if (t <= 12) return new double[]{0.5D + 0.25D * t, 0.0D, 1.5D, 1};
                if (t == 13) return new double[]{4.5D, 0.0D, 1.5D, 1};
                if (t == 14) return new double[]{3.25D, 0.0D, 1.5D, 1};
                return null;
            }
        }
    }

    private void drive(LatticeWorld w, Pair p, int t) {
        if (p.mismatch != null) return;
        ServerPlayer a = (ServerPlayer) p.a, b = (ServerPlayer) p.b;
        a.connection.tick();
        b.connection.tick();
        double[] sc = script(p.s, t);
        Vec3 wTarget = null;
        if (sc != null) {
            Vec3 at = new Vec3(sc[0] + p.ax, sc[1] + p.ay, sc[2] + p.az);
            wTarget = worldPoint(w, p.k, at);
            a.connection.handleMovePlayer(new ServerboundMovePlayerPacket.Pos(at.x, at.y, at.z, sc[3] == 1, false));
            b.connection.handleMovePlayer(new ServerboundMovePlayerPacket.Pos(wTarget.x, wTarget.y, wTarget.z, sc[3] == 1, false));
        }
        a.connection.handleClientTickEnd(net.minecraft.network.protocol.game.ServerboundClientTickEndPacket.INSTANCE);
        b.connection.handleClientTickEnd(net.minecraft.network.protocol.game.ServerboundClientTickEndPacket.INSTANCE);
        String m = difference(p);
        if (m != null) {
            p.mismatch = "tick " + p.same + ": " + m;
            return;
        }
        // an accepted move leaves the player exactly where its client said, in world coordinates
        boolean accepted = sc != null && !(p.s == WALL && t >= 13);
        if (accepted && !b.position().equals(wTarget)) p.exact = false;
        if (Math.abs(b.getBbWidth() - a.getBbWidth() * Math.scalb(1.0F, p.k)) > 1e-6F) p.wide = false;
        p.floating |= ((gulliverblocks.mixin.ServerGamePacketListenerAccessor) a.connection).gb$p3bClientIsFloating()
                || ((gulliverblocks.mixin.ServerGamePacketListenerAccessor) b.connection).gb$p3bClientIsFloating();
        p.same++;
        record(p);
        if (p.s == FALL && t == 13) {
            p.healthA = a.getHealth();
            p.healthB = b.getHealth();
        }
    }

    // ------------------------------------------------------------------ results

    private void finish(ServerLevel world, LatticeWorld w) {
        for (Pair p : pairs) {
            boolean all = p.mismatch == null && (p.same == TICKS || p.s == SAND && p.landedAt > 5);
            SelfTest.check(all, "P3 gaps " + p.name() + ": the lattice body " + (p.player() ? "is moved by its packets" : "moves")
                    + " bit-identically to size 1 in its frame for " + p.same + "/" + (p.s == SAND && p.landedAt >= 0 ? p.landedAt : TICKS) + " ticks"
                    + (p.mismatch == null ? "" : " (first mismatch at " + p.mismatch + ")"));
            SelfTest.check(what(world, w, p) == null, "P3 gaps " + p.name() + ": the scenario happened" + (what(world, w, p) == null ? "" : " - " + what(world, w, p)));
        }
        boolean wide = true, exact = true;
        for (Pair p : pairs) {
            wide &= p.wide;
            exact &= p.exact;
        }
        SelfTest.check(wide, "P3 gaps: matter bodies and test players have real dimensions (width x 2^k)");
        SelfTest.check(exact, "P3 gaps: an accepted move leaves the framed player exactly at the world position its client sent");
        covers();
        exportedSand(w);
        for (Pair p : pairs) {
            for (Entity e : new Entity[]{p.a, p.b}) {
                if (e == null) continue;
                Bodies.setTestSize(e, null);
                if (!e.isRemoved()) e.discard();
            }
            SelfTest.forceArea(world, p.ax - 2, p.az - 2, p.ax + 14, p.az + 6, false);
            AABB b = SelfTestP3.worldBox(w, p.k, p.ax - 2, p.ay - 3, p.az - 2, p.ax + 14, p.ay + 8, p.az + 6);
            SelfTest.forceArea(world, (int) Math.floor(b.minX), (int) Math.floor(b.minZ), (int) Math.floor(b.maxX), (int) Math.floor(b.maxZ), false);
        }
    }

    private String what(ServerLevel world, LatticeWorld w, Pair p) {
        int ox = SelfTestP3.offX(p.k), oy = SelfTestP3.offY(w, p.k);
        switch (p.s) {
            case ITEM:
                return p.ground && p.endY == 0.0D ? null : "the item didn't come to rest on the floor (" + p.endY + ")";
            case HOLE:
                return p.ground && p.endY == -1.0D ? null : "the item doesn't rest at the bottom of the one-block hole (" + p.endY + ")";
            case FLOAT:
                return p.wet && p.endWet && p.endVy > 0.0D ? null : "the item isn't floating up in the water (y " + p.endY + ", velocity " + p.endVy + ", in water " + p.endWet + ")";
            case SAND: {
                BlockState a = world.getBlockState(new BlockPos(p.ax + 1, p.ay, p.az + 1));
                LatticeOctree.Info<BlockState> b = w.classify(p.k, p.ax + 1 + ox, p.ay + oy, p.az + 1 + ox);
                boolean own = b.kind() == LatticeOctree.Kind.REAL && b.state().is(Blocks.SAND);
                return p.landedAt > 5 && a.is(Blocks.SAND) && own ? null
                        : "the sand didn't land as a block of its own lattice (after " + p.landedAt + " ticks; world " + a + ", lattice " + b.kind() + " " + b.state() + ")";
            }
            case BOAT:
                return p.wet && p.endWet && p.endY > 1.0D && p.endY < 2.2D ? null : "the boat doesn't float (" + p.endY + ", in water " + p.endWet + ")";
            case BOAT_ICE:
                return p.maxX > 3.0D ? null : "the boat didn't slide over the ice (" + p.maxX + ")";
            case CART:
                return p.maxX > 3.0D && p.endY < 0.2D ? null : "the minecart didn't roll down the slope and along the track (" + p.maxX + ", y " + p.endY + ")";
            case WALK: {
                ServerPlayer a = (ServerPlayer) p.a, b = (ServerPlayer) p.b;
                int sa = a.getStats().getValue(Stats.CUSTOM.get(Stats.WALK_ONE_CM)), sb = b.getStats().getValue(Stats.CUSTOM.get(Stats.WALK_ONE_CM));
                int expect = 20 * Math.round((float) Math.sqrt(Math.scalb(0.25D, p.k) * Math.scalb(0.25D, p.k)) * 100.0F);
                return p.maxX == 5.0D && sa == 500 && sb == expect ? null
                        : "walked " + p.maxX + ", walk statistic " + sa + " (500) and in world distance " + sb + " (" + expect + ")";
            }
            case FALL: {
                ServerPlayer a = (ServerPlayer) p.a, b = (ServerPlayer) p.b;
                //#if MC >= 1.21.2
                double fell = Math.scalb(4.0D, p.k);
                float expect = 20.0F - Math.max(0, (int) Math.floor(fell + 1.0E-6D - 3.0D));
                int sa = a.getStats().getValue(Stats.CUSTOM.get(Stats.FALL_ONE_CM)), sb = b.getStats().getValue(Stats.CUSTOM.get(Stats.FALL_ONE_CM));
                int stat = fell >= 2.0D ? (int) Math.round(fell * 100.0D) : 0;
                return p.ground && p.endY == 0.0D && p.healthA == 19.0F && p.healthB == expect && sa == 400 && sb == stat ? null
                        : "landed at " + p.endY + ", health " + p.healthA + " (19) and " + p.healthB + " (" + expect + "), fall statistic " + sa
                        + " (400) and " + sb + " (" + stat + ")";
                //#else
                //$$ // before 1.21.2 vanilla counts a fall up to its landing move (whose own drop isn't added): 2.5 of the 4 blocks,
                //$$ // no damage at size 1; the lattice body's count is the same 2.5 of its blocks (D452)
                //$$ double fell = Math.scalb(2.5D, p.k);
                //$$ float expect = 20.0F - Math.max(0, (int) Math.floor(fell + 1.0E-6D - 3.0D));
                //$$ int sa = a.getStats().getValue(Stats.CUSTOM.get(Stats.FALL_ONE_CM)), sb = b.getStats().getValue(Stats.CUSTOM.get(Stats.FALL_ONE_CM));
                //$$ int stat = fell >= 2.0D ? (int) Math.round(fell * 100.0D) : 0;
                //$$ return p.ground && p.endY == 0.0D && p.healthA == 20.0F && p.healthB == expect && sa == 250 && sb == stat ? null
                //$$         : "landed at " + p.endY + ", health " + p.healthA + " (20) and " + p.healthB + " (" + expect + "), fall statistic " + sa
                //$$         + " (250) and " + sb + " (" + stat + ")";
                //#endif
            }
            case COVERS:
                return p.maxX == 5.0D && p.ground && !p.floating ? null
                        : "walked " + p.maxX + " over world blocks seen from the frame, counted as floating: " + p.floating;
            default:
                return p.maxX == 3.0D && p.a.getX() - p.startX == 3.0D ? null : "the move into the wall wasn't sent back (" + (p.a.getX() - p.startX) + ")";
        }
    }

    /** The 1/8 item dropped on plain world stone rests on it, in lattice -3's frame; a portal met in the frame is recorded in world blocks. */
    private void covers() {
        ItemEntity e = onCovers;
        ScaleFrame.State st = ScaleFrame.state(e);
        boolean framed = st != null && st.lattice() == -3;
        SelfTest.check(framed && !e.isRemoved() && e.onGround() && Math.abs(e.getY() - coverY) < 1e-9 && Math.abs(e.getBbWidth() - 0.25F / 8.0F) < 1e-6F,
                "P3 gaps: a 1/8 item rests on plain world blocks, in lattice -3's frame, 1/8 as wide (y " + e.getY() + " vs " + coverY + ", framed " + framed
                        + ", width " + e.getBbWidth() + ")");
        BlockPos seen = null, expect = e.blockPosition();
        if (ScaleFrame.enter(e)) {
            try {
                e.setAsInsidePortal((net.minecraft.world.level.block.Portal) Blocks.NETHER_PORTAL, e.blockPosition());
                if (e.portalProcess != null) seen = e.portalProcess.getEntryPosition();
            } finally {
                ScaleFrame.exit(e);
            }
        }
        e.portalProcess = null;
        SelfTest.check(expect.equals(seen), "P3 gaps: a portal a framed body stands in is recorded at its world block (" + seen + " vs " + expect + ")");
        e.discard();
    }

    private void exportedSand(LatticeWorld w) {
        Pair sand = pair(-3, SAND);
        if (sand == null) return;
        int ox = SelfTestP3.offX(-3), oy = SelfTestP3.offY(w, -3);
        LatticeOctree.Info<BlockState> at = w.classify(-3, sand.ax + ox, sand.ay + oy, sand.az + ox);
        boolean ok = exported != null && exported.isRemoved() && at.kind() == LatticeOctree.Kind.REAL && at.state().is(Blocks.SAND);
        SelfTest.check(ok, "P3 gaps: 1/8 sand that starts to fall in its lattice is exported and lands back as a 1/8 block of lattice -3 ("
                + (exported == null ? "not exported" : exported.isRemoved() ? "landed" : "still falling at " + exported.position()) + ", cell " + at.kind() + " " + at.state() + ")");
    }
}
