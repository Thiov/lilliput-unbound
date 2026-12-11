package gulliverblocks.debug;

import com.mojang.authlib.GameProfile;
import gulliverblocks.api.Bodies;
import gulliverblocks.api.ItemScale;
import gulliverblocks.hands.Hands;
import gulliverblocks.hands.LatticeBlockHitResult;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import gulliverblocks.matter.Carry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * D247, D307, D318 (DESIGN.md 24.2): what a body's own action produces comes
 * out at the biggest size the body can hold when it is more than 8 times the
 * body. A 1/8 body (self-test size) picks a normal poppy (vanilla's block
 * breaking), kills a normal chicken and takes a 2x dirt whole (a lattice
 * action, the drop is made in lattice 1 and exported): all normal, counts
 * unchanged. A normal body picking a normal poppy gets a normal one. Round
 * 5, part index 16.
 */
public final class SelfTestCarry implements SelfTestPart {
    private static final int OX = SelfTestPart.origin(16), OY = 104, OZ = SelfTestPart.origin(16);
    private static final BlockPos POPPY_TINY = new BlockPos(OX + 2, OY, OZ + 2);
    private static final BlockPos POPPY_NORMAL = new BlockPos(OX + 10, OY, OZ + 2); // far enough that the two drops never mix
    private static final BlockPos CHICKEN = new BlockPos(OX + 2, OY, OZ + 8);
    /** A 2x dirt: world x OX+8..9, y OY..OY+1, z OZ+8..9. */
    private static final Cell BIG_DIRT = new Cell(1, (OX + 8) >> 1, OY >> 1, (OZ + 8) >> 1);

    private ServerPlayer tiny, normal;

    @Override
    public String name() {
        return "R5 carry";
    }

    private static void check(boolean ok, String what) {
        SelfTest.check(ok, "R5 carry: " + what);
    }

    private static ServerPlayer player(MinecraftServer server, ServerLevel world, String name) {
        ServerPlayer p = new ServerPlayer(server, world, new GameProfile(UUID.nameUUIDFromBytes(("gulliver_blocks_" + name).getBytes()), name),
                ClientInformation.createDefault()) {
            @Override
            public void sendSystemMessage(net.minecraft.network.chat.Component message, boolean overlay) {
            }
        };
        p.setPos(OX + 4.5D, OY, OZ + 4.5D);
        return p;
    }

    @Override
    public void place(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        if (tick == 0) {
            SelfTest.forceArea(world, OX - 16, OZ - 16, OX + 32, OZ + 32, true);
            BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
            for (int x = OX - 2; x <= OX + 12; x++)
                for (int z = OZ - 2; z <= OZ + 12; z++)
                    for (int y = OY - 1; y <= OY + 4; y++)
                        world.setBlock(m.set(x, y, z), y == OY - 1 ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.AIR.defaultBlockState(),
                                Block.UPDATE_CLIENTS);
            world.setBlock(POPPY_TINY, Blocks.POPPY.defaultBlockState(), Block.UPDATE_CLIENTS);
            world.setBlock(POPPY_NORMAL, Blocks.POPPY.defaultBlockState(), Block.UPDATE_CLIENTS);
            tiny = player(server, world, "gb_r5_tiny");
            normal = player(server, world, "gb_r5_normal");
            // the holding law's arithmetic (D310, D318): up to 8 times the body as they are, bigger ones as the biggest it holds
            check(Carry.carriedLattice(0, 0.125D) == 0 && Carry.carriedLattice(1, 0.125D) == 0 && Carry.carriedLattice(3, 0.125D) == 0
                    && Carry.carriedLattice(3, 0.5D) == 2 && Carry.carriedLattice(2, 0.5D) == 2
                    && Carry.carriedLattice(-3, 1.0D) == -3 && Carry.carriedLattice(-3, 0.125D) == -3 && Carry.carriedLattice(0, 1.0D) == 0
                    && Carry.carriedLattice(3, 1.0D) == 3 && Carry.carriedLattice(3, 2.0D) == 3,
                    "a body keeps items up to 8 times its size and carries bigger ones as the biggest it holds (1/8: normal, 1/2: 4x;"
                            + " D318, D307 generalised)");
        } else if (tick == 1) {
            check(w.place(BIG_DIRT.k(), BIG_DIRT.x(), BIG_DIRT.y(), BIG_DIRT.z(), Blocks.DIRT.defaultBlockState(), false) == null,
                    "place the 2x dirt");
        } else if (tick == 2) {
            Bodies.setTestSize(tiny, 0.125D);
            check(tiny.gameMode.destroyBlock(POPPY_TINY), "the 1/8 body picks the normal poppy");
            check(normal.gameMode.destroyBlock(POPPY_NORMAL), "the normal body picks the other");
            Chicken chicken = net.minecraft.world.entity.EntityTypes.CHICKEN.create(world, EntitySpawnReason.COMMAND);
            if (chicken == null) {
                check(false, "a chicken");
            } else {
                chicken.snapTo(CHICKEN.getX() + 0.5D, CHICKEN.getY(), CHICKEN.getZ() + 0.5D, 0.0F, 0.0F);
                world.addFreshEntity(chicken);
                chicken.hurtServer(world, world.damageSources().playerAttack(tiny), 1000.0F);
                check(chicken.isDeadOrDying(), "the 1/8 body kills the normal chicken");
            }
            double s = 2.0D;
            Vec3 top = new Vec3((BIG_DIRT.x() + 0.5D) * s, (BIG_DIRT.y() + 1.0D) * s, (BIG_DIRT.z() + 0.5D) * s);
            check(Hands.breakBlock(tiny, new LatticeBlockHitResult(top, Direction.UP, BIG_DIRT, false)),
                    "the 1/8 body takes the 2x dirt whole (" + Hands.target(tiny, w, BIG_DIRT, top, Direction.UP).mode() + ")");
            Bodies.setTestSize(tiny, null);
        } else if (tick == 40) {
            int tinyPoppy = near(world, POPPY_TINY, Items.POPPY, -3), bigPoppy = near(world, POPPY_TINY, Items.POPPY, 0);
            check(tinyPoppy == 0 && bigPoppy == 1, "the 1/8 body's poppy is a normal poppy, as with Gulliver alone (" + where(world, POPPY_TINY) + ")");
            check(near(world, POPPY_NORMAL, Items.POPPY, 0) == 1, "the normal body's poppy is a normal poppy (" + where(world, POPPY_NORMAL) + ")");
            int meat = near(world, CHICKEN, Items.CHICKEN, -3), bigMeat = near(world, CHICKEN, Items.CHICKEN, 0);
            check(meat == 0 && bigMeat >= 1, "the 1/8 body's kill of a normal chicken drops normal chicken (" + where(world, CHICKEN) + ")");
            BlockPos dirtAt = new BlockPos(OX + 9, OY, OZ + 9);
            int normalDirt = near(world, dirtAt, Items.DIRT, 0), big = near(world, dirtAt, Items.DIRT, 1);
            check(normalDirt == 1 && big == 0, "the 2x dirt taken whole by the 1/8 body comes out of lattice 1 as one normal dirt ("
                    + where(world, dirtAt) + ")");
        } else if (tick == 41) {
            SelfTest.forceArea(world, OX - 16, OZ - 16, OX + 32, OZ + 32, false);
        }
    }

    @Override
    public void verify(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
    }

    private static int near(ServerLevel world, BlockPos at, Item item, int k) {
        int n = 0;
        for (ItemEntity e : world.getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(3.0D)))
            if (e.getItem().is(item) && ItemScale.of(e.getItem()) == k) n += e.getItem().getCount();
        return n;
    }

    private static String where(ServerLevel world, BlockPos at) {
        StringBuilder b = new StringBuilder();
        for (ItemEntity e : world.getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(3.0D)))
            b.append(' ').append(e.getItem()).append('@').append(ItemScale.of(e.getItem()));
        return b.toString().isEmpty() ? "nothing" : b.toString().trim();
    }
}
