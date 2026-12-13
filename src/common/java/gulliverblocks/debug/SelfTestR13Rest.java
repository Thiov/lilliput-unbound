package gulliverblocks.debug;

import com.mojang.authlib.GameProfile;
import gulliverblocks.hands.LatticeBlockHitResult;
import gulliverblocks.api.ItemScale;
import gulliverblocks.lattice.LatticeChunkTracker;
import gulliverblocks.lattice.LatticeEffects;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import gulliverblocks.matter.ItemUse;
import gulliverblocks.network.EffectPayloads;
import gulliverblocks.network.GBPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BrushableBlockEntity;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;

/**
 * The rest of round 13 (part 38, {@code docs/status/R13-rest.md}): a lattice's sound beyond vanilla's pitch limits goes
 * to the client as our payload (D532); a brush works on 1/8 and 2x suspicious sand and its find has the sand's scale (D533).
 */
public final class SelfTestR13Rest implements SelfTestPart {
    private static final int OX = SelfTestPart.origin(38), OY = 104, OZ = SelfTestPart.origin(38);
    private static final int FORCE = 21, BUILD = 23, START = 60, END = 190;

    /** One brush at work: its block, its user, the use's remaining ticks. */
    private static final class Brush {
        final Cell cell;
        final ServerPlayer user;
        int remaining = 200;
        boolean started;

        Brush(Cell cell, ServerPlayer user) {
            this.cell = cell;
            this.user = user;
        }
    }

    private final List<Brush> brushes = new ArrayList<>();

    @Override
    public String name() {
        return "R13 rest";
    }

    private static void check(boolean ok, String what) {
        SelfTest.check(ok, "R13 rest: " + what);
    }

    private static ServerPlayer player(MinecraftServer server, ServerLevel world, String name, double x, double z) {
        ServerPlayer p = new ServerPlayer(server, world, new GameProfile(UUID.nameUUIDFromBytes(("lilliput_unbound_r13r_" + name).getBytes()), "gb_r13r_" + name), ClientInformation.createDefault()) {
            @Override
            public void sendSystemMessage(net.minecraft.network.chat.Component message, boolean overlay) {
            }
        };
        p.setPos(x, OY, z);
        return p;
    }

    private static Vec3 top(Cell c) {
        double s = Math.scalb(1.0D, c.k());
        return new Vec3((c.x() + 0.5D) * s, (c.y() + 1) * s, (c.z() + 0.5D) * s);
    }

    @Override
    public void place(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        if (tick == FORCE) {
            SelfTest.forceArea(world, OX - 16, OZ - 16, OX + 32, OZ + 32, true);
        } else if (tick == BUILD) {
            BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
            for (int x = OX - 2; x <= OX + 18; x++)
                for (int z = OZ - 2; z <= OZ + 8; z++)
                    for (int y = OY - 1; y <= OY + 4; y++)
                        world.setBlock(m.set(x, y, z), y == OY - 1 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            brushes.add(new Brush(new Cell(-3, 8 * (OX + 2) + 4, 8 * OY, 8 * (OZ + 2) + 4), player(server, world, "fine", OX + 1.5D, OZ + 2.5D)));
            brushes.add(new Brush(new Cell(1, (OX + 10) / 2, OY / 2, (OZ + 2) / 2), player(server, world, "coarse", OX + 8.5D, OZ + 3.0D)));
            for (Brush b : brushes) {
                String err = w.place(b.cell.k(), b.cell.x(), b.cell.y(), b.cell.z(), Blocks.SUSPICIOUS_SAND.defaultBlockState(), false);
                check(err == null, "suspicious sand of lattice " + b.cell.k() + " placed (" + err + ")");
            }
        } else if (tick == START) {
            pitch(server, world, w);
            for (Brush b : brushes) start(w, b);
        } else if (tick > START && tick < END) {
            for (Brush b : brushes) if (b.started && b.user.isUsingItem()) b.user.getUseItem().onUseTick(world, b.user, --b.remaining);
        } else if (tick == END) {
            for (Brush b : brushes) judge(world, w, b);
            SelfTest.forceArea(world, OX - 16, OZ - 16, OX + 32, OZ + 32, false);
        }
    }

    private static void start(LatticeWorld w, Brush b) {
        LatticeWorld.At at = w.at(b.cell);
        if (at == null || !(at.level().getBlockEntity(at.pos()) instanceof BrushableBlockEntity sand)) {
            check(false, "suspicious sand of lattice " + b.cell.k() + " has its block entity (" + at + ")");
            return;
        }
        sand.setLootTable(BuiltInLootTables.DESERT_WELL_ARCHAEOLOGY, 7L);
        ItemStack brush = new ItemStack(Items.BRUSH);
        b.user.setItemInHand(InteractionHand.MAIN_HAND, brush);
        Vec3 look = top(b.cell).subtract(b.user.getEyePosition()); // ServerPlayer.lookAt would tell the client it hasn't got
        b.user.setYRot((float) Math.toDegrees(Math.atan2(-look.x, look.z)));
        b.user.setYHeadRot(b.user.getYRot());
        b.user.setXRot((float) -Math.toDegrees(Math.atan2(look.y, Math.hypot(look.x, look.z))));
        b.user.yHeadRotO = b.user.yRotO = b.user.getYRot(); // the brush looks along the last tick's rotation; this body never ticks
        b.user.xRotO = b.user.getXRot();
        ItemUse.useOn(b.user, InteractionHand.MAIN_HAND, new LatticeBlockHitResult(top(b.cell), Direction.UP, b.cell, false));
        b.started = b.user.isUsingItem();
        check(b.started, "a normal brush starts on suspicious sand of lattice " + b.cell.k());
    }

    private static void judge(ServerLevel world, LatticeWorld w, Brush b) {
        LatticeWorld.At at = w.at(b.cell);
        List<ItemEntity> finds = world.getEntitiesOfClass(ItemEntity.class, new AABB(top(b.cell), top(b.cell)).inflate(2.5D));
        boolean scaled = finds.size() == 1 && ItemScale.of(finds.get(0).getItem()) == b.cell.k();
        check(at != null && at.state().is(Blocks.SAND) && scaled, "lattice " + b.cell.k() + ": brushed to " + (at == null ? "nothing" : at.state()) + " with "
                + finds.size() + " find(s)" + (finds.isEmpty() ? "" : " " + finds.get(0).getItem() + " of scale " + ItemScale.of(finds.get(0).getItem())));
        int wear = b.user.getMainHandItem().getDamageValue();
        check(wear == 1, "lattice " + b.cell.k() + ": the brush wore by " + wear);
        finds.forEach(e -> e.discard());
    }

    /** What a size-1 listener is sent for the same note of a 1/8, a 1/2 and an 8x note block. */
    private static void pitch(MinecraftServer server, ServerLevel world, LatticeWorld w) {
        ServerPlayer p = player(server, world, "ear", OX + 4.5D, OZ + 4.5D);
        BiConsumer<ServerPlayer, Packet<?>> probe = LatticeEffects.probe;
        BiConsumer<ServerPlayer, GBPayload> sink = LatticeChunkTracker.sink();
        List<Float> wide = new ArrayList<>(), vanilla = new ArrayList<>();
        LatticeEffects.TEST_LISTENERS.add(p);
        LatticeEffects.probe = (to, packet) -> {
            if (to == p && packet instanceof ClientboundSoundPacket s) vanilla.add(s.getPitch());
        };
        LatticeChunkTracker.setSink((to, payload) -> {
            if (to == p && payload instanceof EffectPayloads.Sound s && s.at() != null) wide.add(s.at().getPitch());
        });
        try {
            for (int k : new int[] {-3, -1, 3}) {
                wide.clear();
                vanilla.clear();
                double s = Math.scalb(1.0D, k);
                Cell c = new Cell(k, (int) Math.floor((OX + 4) / s), (int) Math.floor((OY + 1) / s), (int) Math.floor((OZ + 4) / s));
                LatticeLevel l = w.levelOrCreate(k, c.x(), c.y(), c.z());
                BlockPos pos = l.levelPos(c.x(), c.y(), c.z());
                LatticeEffects.sound(l, null, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D, SoundEvents.NOTE_BLOCK_HARP, SoundSource.RECORDS, 3.0F, 1.0F, 1L);
                float want = (float) (1.0D / Math.sqrt(s));
                boolean beyond = want > 2.0F || want < 0.5F;
                check(vanilla.size() == 1 && wide.size() == (beyond ? 1 : 0) && Math.abs((beyond ? wide : vanilla).get(0) - want) < 1.0e-3F,
                        "a note of a block of size " + s + " at pitch " + want + (beyond ? " goes as our payload " : " stays vanilla's packet ") + wide + " " + vanilla);
            }
        } finally {
            LatticeEffects.TEST_LISTENERS.remove(p);
            LatticeEffects.probe = probe;
            LatticeChunkTracker.setSink(sink);
        }
    }

    @Override
    public void verify(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
    }
}
