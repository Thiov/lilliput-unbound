package gulliverblocks.debug;

import com.mojang.authlib.GameProfile;
import gulliverblocks.api.ItemScale;
import gulliverblocks.hands.Hands;
import gulliverblocks.hands.LatticeBlockHitResult;
import gulliverblocks.hands.LatticeScreens;
import gulliverblocks.lattice.LatticeChunkTracker;
import gulliverblocks.lattice.LatticeEffects;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import gulliverblocks.network.GBPayload;
import gulliverblocks.network.LatticePayloads;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.CommandBlockEntity;
import net.minecraft.world.level.block.entity.StructureBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Round 8 effects (self-test part index 31, D395-D399), server side with connectionless players (packets through
 * {@link LatticeEffects#probe} and the tracker's sink): a 1/8 command block's screen data goes to the client
 * lattice level, its edit is saved on the lattice block and it runs at the mapped world position; a 1/8
 * structure block's edit is saved on it; a world structure block ends the lattice session; an accepted 1/8
 * placement plays its place sound to the placer once, a refused one none.
 */
public final class SelfTestR8Effects implements SelfTestPart {
    private static final int OX = SelfTestPart.origin(31), OY = 104, OZ = SelfTestPart.origin(31);

    private static Cell fine(int dx, int dz) {
        return new Cell(-3, ((OX + dx) << 3) + 4, OY << 3, ((OZ + dz) << 3) + 4);
    }

    private static final Cell COMMAND = fine(2, 0);
    private static final Cell STRUCTURE = fine(2, 2);
    private static final Cell JIGSAW = fine(2, 4);
    private static final BlockPos WORLD_STRUCTURE = new BlockPos(OX + 6, OY, OZ);
    /** Where 1/8 dirt goes: on top of the world floor at (OX + 4, OZ + 2); the refused spot has 1/8 stone on it already. */
    private static final BlockPos FLOOR_OK = new BlockPos(OX + 4, OY - 1, OZ + 2), FLOOR_FULL = new BlockPos(OX + 4, OY - 1, OZ + 4);

    private ServerPlayer gm, actor, listener;
    private final List<Object[]> packets = new ArrayList<>();
    private final List<GBPayload> payloads = new ArrayList<>();
    private java.util.function.BiConsumer<ServerPlayer, GBPayload> sinkBefore;

    @Override
    public String name() {
        return "R8 effects";
    }

    private static void check(boolean ok, String what) {
        SelfTest.check(ok, "R8 effects: " + what);
    }

    private static Vec3 center(Cell c, Direction face) {
        double s = Math.scalb(1.0D, c.k());
        Vec3 mid = new Vec3((c.x() + 0.5D) * s, (c.y() + 0.5D) * s, (c.z() + 0.5D) * s);
        return mid.add(face.getStepX() * s * 0.5D, face.getStepY() * s * 0.5D, face.getStepZ() * s * 0.5D);
    }

    private static LatticeBlockHitResult hit(Cell c, Direction face) {
        return new LatticeBlockHitResult(center(c, face), face, c, false);
    }

    private static ServerPlayer player(MinecraftServer server, ServerLevel world, String name, double x, double z, boolean gameMaster) {
        ServerPlayer p = new ServerPlayer(server, world, new GameProfile(UUID.nameUUIDFromBytes(("gulliver_blocks_r8_" + name).getBytes()), "gb_r8_" + name),
                ClientInformation.createDefault()) {
            @Override
            public void sendSystemMessage(net.minecraft.network.chat.Component message, boolean overlay) {
            }

            @Override
            public boolean canUseGameMasterBlocks() {
                return gameMaster;
            }
        };
        p.setPos(x, OY, z);
        return p;
    }

    private static BlockEntity be(LatticeWorld w, Cell c) {
        LatticeWorld.At at = w.at(c);
        return at == null ? null : at.level().getBlockEntity(at.pos());
    }

    private int sounds(ServerPlayer p, SoundEvent sound) {
        int n = 0;
        for (Object[] e : packets) if (e[0] == p && e[1] instanceof ClientboundSoundPacket s && s.getSound().value() == sound) n++;
        return n;
    }

    // ------------------------------------------------------------------ place

    @Override
    public void place(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        if (tick == 0) {
            SelfTest.forceArea(world, OX - 16, OZ - 16, OX + 32, OZ + 32, true);
            BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
            for (int x = OX - 2; x <= OX + 12; x++)
                for (int z = OZ - 2; z <= OZ + 12; z++)
                    for (int y = OY - 1; y <= OY + 4; y++)
                        world.setBlock(m.set(x, y, z), y == OY - 1 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            world.setBlock(WORLD_STRUCTURE, Blocks.STRUCTURE_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
            gm = player(server, world, "gm", OX + 0.5D, OZ + 0.5D, true);
            actor = player(server, world, "actor", OX + 2.5D, OZ + 2.5D, false);
            listener = player(server, world, "listener", OX + 3.5D, OZ + 0.5D, false);
        } else if (tick == 1) {
            boolean ok = true;
            ok &= w.place(-3, COMMAND.x(), COMMAND.y(), COMMAND.z(), Blocks.COMMAND_BLOCK.defaultBlockState(), false) == null;
            ok &= w.place(-3, STRUCTURE.x(), STRUCTURE.y(), STRUCTURE.z(), Blocks.STRUCTURE_BLOCK.defaultBlockState(), false) == null;
            ok &= w.place(-3, JIGSAW.x(), JIGSAW.y(), JIGSAW.z(), Blocks.JIGSAW.defaultBlockState(), false) == null;
            ok &= w.place(-3, (FLOOR_FULL.getX() << 3) + 4, (OY << 3), (FLOOR_FULL.getZ() << 3) + 4, Blocks.STONE.defaultBlockState(), false) == null;
            check(ok, "place the 1/8 test blocks");
            SelfTest.settle(w);
        } else if (tick == 250) { // the probes and the sink are shared: after part 20 (ticks 60-118) and P1, before Compat (430)
            begin();
            screens(world, w);
        } else if (tick == 252) {
            commandRan(world);
            placeSound(w);
            end(world);
        }
    }

    private void begin() {
        LatticeEffects.TEST_LISTENERS.add(gm);
        LatticeEffects.TEST_LISTENERS.add(actor);
        LatticeEffects.TEST_LISTENERS.add(listener);
        LatticeEffects.probe = (p, packet) -> packets.add(new Object[]{p, packet});
        sinkBefore = LatticeChunkTracker.sink();
        java.util.function.BiConsumer<ServerPlayer, GBPayload> before = sinkBefore;
        LatticeChunkTracker.setSink((p, payload) -> {
            if (p == gm) payloads.add(payload);
            else if (before != null) before.accept(p, payload);
        });
    }

    private void end(ServerLevel world) {
        LatticeEffects.TEST_LISTENERS.clear();
        LatticeEffects.probe = null;
        LatticeChunkTracker.setSink(sinkBefore);
        SelfTest.forceArea(world, OX - 16, OZ - 16, OX + 32, OZ + 32, false);
    }

    // ------------------------------------------------------------------ game-master blocks (D395, D396)

    private BlockPos gold;

    private void screens(ServerLevel world, LatticeWorld w) {
        LatticeWorld.At cmd = w.at(COMMAND), structure = w.at(STRUCTURE), jigsaw = w.at(JIGSAW);
        if (cmd == null || structure == null || jigsaw == null || !(cmd.level() instanceof LatticeLevel l)) {
            check(false, "the 1/8 command, structure and jigsaw blocks exist");
            return;
        }
        gm.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        payloads.clear();
        var r = Hands.use(gm, InteractionHand.MAIN_HAND, hit(COMMAND, Direction.UP));
        boolean data = false;
        for (GBPayload g : payloads) if (g instanceof LatticePayloads.BlockEntityData d && d.pos() == cmd.pos().asLong()) data = true;
        check(cmd.pos().equals(LatticeScreens.editingBlock(gm)) && data,
                "using a 1/8 command block remembers it and sends its data to the client lattice level (" + r + ", " + LatticeScreens.editingBlock(gm) + ", "
                        + payloads.size() + " payloads)");
        // what vanilla's handleSetCommandBlock does, run where the route frames the player
        boolean[] in = new boolean[1];
        boolean routed = LatticeScreens.route(gm, cmd.pos(), () -> {
            if (gm.level() == l && l.getBlockEntity(cmd.pos()) instanceof CommandBlockEntity c) {
                c.getCommandBlock().setCommand("setblock ~ ~2 ~ minecraft:gold_block");
                in[0] = true;
            }
        });
        String command = be(w, COMMAND) instanceof CommandBlockEntity c ? c.getCommandBlock().getCommand() : "?";
        check(routed && in[0] && command.startsWith("setblock") && gm.level() == world,
                "the command block screen's packet is handled on the 1/8 block (" + routed + ", " + in[0] + ", '" + command + "')");
        // it runs at the mapped world position (DESIGN 13): ~ ~2 ~ is two world blocks above the world block holding it
        Vec3 c = center(COMMAND, Direction.UP);
        gold = BlockPos.containing(c.x, c.y - 0.0625D + 2.0D, c.z);
        if (be(w, COMMAND) instanceof CommandBlockEntity cb) cb.getCommandBlock().performCommand(l);

        // a structure block: used, then its screen's packet saves on the lattice block
        Hands.use(gm, InteractionHand.MAIN_HAND, hit(STRUCTURE, Direction.UP));
        boolean remembered = structure.pos().equals(LatticeScreens.editingBlock(gm));
        boolean sRouted = LatticeScreens.route(gm, structure.pos(), () -> {
            if (gm.level().getBlockEntity(structure.pos()) instanceof StructureBlockEntity s) s.setStructureName("gulliver_blocks:r8_tiny");
        });
        String name = be(w, STRUCTURE) instanceof StructureBlockEntity s ? s.getStructureName() : "?";
        check(remembered && sRouted && name.contains("r8_tiny"), "a 1/8 structure block's screen edits the lattice block (" + remembered + ", " + sRouted + ", '"
                + name + "')");
        Hands.use(gm, InteractionHand.MAIN_HAND, hit(JIGSAW, Direction.UP));
        check(jigsaw.pos().equals(LatticeScreens.editingBlock(gm)), "a 1/8 jigsaw is remembered as the block its screen edits");
        // a game-master block of the world ends it: its packets stay the world's (a structure block: the test player has no connection)
        BlockState wc = world.getBlockState(WORLD_STRUCTURE);
        wc.useWithoutItem(world, gm, new BlockHitResult(Vec3.atCenterOf(WORLD_STRUCTURE), Direction.UP, WORLD_STRUCTURE, false));
        boolean worldRouted = LatticeScreens.route(gm, jigsaw.pos(), () -> {
        });
        check(LatticeScreens.editingBlock(gm) == null && !worldRouted, "using a world structure block ends the lattice session (" + LatticeScreens.editingBlock(gm) + ")");
    }

    private void commandRan(ServerLevel world) {
        BlockState at = gold == null ? null : world.getBlockState(gold);
        check(at != null && at.is(Blocks.GOLD_BLOCK), "a 1/8 command block runs at the mapped world position (" + gold + ": " + at + ")");
    }

    // ------------------------------------------------------------------ the place sound (D397)

    private void placeSound(LatticeWorld w) {
        packets.clear();
        actor.setItemInHand(InteractionHand.MAIN_HAND, ItemScale.with(new ItemStack(Items.DIRT, 8), -3));
        Vec3 ok = Vec3.atCenterOf(FLOOR_OK).add(0.0D, 0.5D, 0.0D), full = Vec3.atCenterOf(FLOOR_FULL).add(0.0D, 0.5D, 0.0D);
        var r1 = Hands.place(actor, InteractionHand.MAIN_HAND, new LatticeBlockHitResult(ok, Direction.UP, new Cell(0, FLOOR_OK.getX(), FLOOR_OK.getY(), FLOOR_OK.getZ()), false));
        int mine = sounds(actor, SoundEvents.GRAVEL_PLACE), theirs = sounds(listener, SoundEvents.GRAVEL_PLACE);
        check(r1.consumesAction() && mine == 1 && theirs == 1,
                "an accepted 1/8 placement plays its place sound to the placer once (the client predicts none) and to a bystander (" + r1 + ", " + mine + ", "
                        + theirs + ")");
        packets.clear();
        var r2 = Hands.place(actor, InteractionHand.MAIN_HAND, new LatticeBlockHitResult(full, Direction.UP, new Cell(0, FLOOR_FULL.getX(), FLOOR_FULL.getY(), FLOOR_FULL.getZ()), false));
        int refused = sounds(actor, SoundEvents.GRAVEL_PLACE);
        check(!r2.consumesAction() && refused == 0, "a refused 1/8 placement plays no place sound to anyone's placer (" + r2 + ", " + refused + ")");
    }

    // ------------------------------------------------------------------ verify

    @Override
    public void verify(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        if (tick == 0) SelfTest.forceArea(world, OX - 16, OZ - 16, OX + 32, OZ + 32, true);
        if (tick != 20) return;
        String command = be(w, COMMAND) instanceof CommandBlockEntity c ? c.getCommandBlock().getCommand() : "?";
        check(command.startsWith("setblock"), "the 1/8 command block's command is still there after the restart ('" + command + "')");
        SelfTest.forceArea(world, OX - 16, OZ - 16, OX + 32, OZ + 32, false);
    }
}
