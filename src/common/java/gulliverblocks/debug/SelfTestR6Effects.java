package gulliverblocks.debug;

import com.mojang.authlib.GameProfile;
import gulliverblocks.api.Bodies;
import gulliverblocks.hands.Hands;
import gulliverblocks.hands.LatticeBlockHitResult;
import gulliverblocks.hands.LatticeScreens;
import gulliverblocks.lattice.LatticeChunkTracker;
import gulliverblocks.lattice.LatticeEffects;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import gulliverblocks.network.EffectPayloads;
import gulliverblocks.network.GBPayload;
import gulliverblocks.network.LatticePayloads;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundLevelEventPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.FilteredText;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedStoneOreBlock;
import net.minecraft.world.level.block.SculkSensorBlock;
import net.minecraft.world.level.block.TntBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.CrafterBlockEntity;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
//#if MC >= 26.3
import net.minecraft.world.level.block.entity.SignTextSlot;
//#endif
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SculkSensorPhase;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Round 6 sounds, effects and menus (self-test part index 20, D320-D329), server side with connectionless
 * players: their packets go to {@link LatticeEffects#probe} and the tracker's sink. Menus of scaled ender
 * chests, crafters and lecterns stay open in frame units; a 1/8 sign is edited and its text saved, and the
 * block-entity-only update reaches a viewer; a left click reaches a 1/8 note block and lights 1/8 redstone
 * ore; the user of an axe on a 1/8 log hears it once, the user of a 1/8 trapdoor (predicted) not from the
 * server; lattice particles reach the world's players at the mapped position and scale, once; vanilla's
 * broadcasts see a framed player in its world; scaled TNT hisses at its block; game events cross between a
 * lattice and the world both ways.
 */
public final class SelfTestR6Effects implements SelfTestPart {
    private static final int OX = SelfTestPart.origin(20), OY = 104, OZ = SelfTestPart.origin(20);
    private static final BlockState STONE = Blocks.STONE.defaultBlockState();

    private static Cell fine(int dx, int dz) {
        return new Cell(-3, ((OX + dx) << 3) + 4, OY << 3, ((OZ + dz) << 3) + 4);
    }

    private static final Cell ENDER = fine(2, 0);
    private static final Cell CRAFTER = fine(2, 1);
    private static final Cell LECTERN = fine(2, 2);
    private static final Cell SIGN = fine(1, 3);
    private static final Cell NOTE = fine(3, 4);
    private static final Cell ORE = fine(3, 3); // within reach of the actor
    private static final Cell LOG = fine(4, 0);
    private static final Cell TRAPDOOR = fine(4, 2);
    private static final Cell TNT = fine(6, 6);
    /** A world sculk sensor and, 3 blocks away, a 1/8 spot whose game event it must hear. */
    private static final BlockPos WORLD_SENSOR = new BlockPos(OX + 20, OY, OZ + 20);
    private static final Cell EVENT_SPOT = fine(23, 20);
    /** A 1/8 sculk sensor that must hear a world game event half a block away. */
    private static final Cell FINE_SENSOR = fine(40, 40);

    private ServerPlayer actor, listener, far, viewer;
    private final List<Object[]> packets = new ArrayList<>();
    private final List<GBPayload> payloads = new ArrayList<>();
    private final List<Object[]> particles = new ArrayList<>();
    private java.util.function.BiConsumer<ServerPlayer, GBPayload> sinkBefore;
    private BlockPos signPos;

    @Override
    public String name() {
        return "R6 effects";
    }

    private static void check(boolean ok, String what) {
        SelfTest.check(ok, "R6 effects: " + what);
    }

    private static Vec3 center(Cell c, Direction face) {
        double s = Math.scalb(1.0D, c.k());
        Vec3 mid = new Vec3((c.x() + 0.5D) * s, (c.y() + 0.5D) * s, (c.z() + 0.5D) * s);
        return mid.add(face.getStepX() * s * 0.5D, face.getStepY() * s * 0.5D, face.getStepZ() * s * 0.5D);
    }

    private static LatticeBlockHitResult hit(Cell c, Direction face) {
        return new LatticeBlockHitResult(center(c, face), face, c, false);
    }

    private static ServerPlayer player(MinecraftServer server, ServerLevel world, String name, double x, double z) {
        ServerPlayer p = new ServerPlayer(server, world, new GameProfile(UUID.nameUUIDFromBytes(("gulliver_blocks_r6_" + name).getBytes()), "gb_r6_" + name),
                ClientInformation.createDefault()) {
            @Override
            public void sendSystemMessage(net.minecraft.network.chat.Component message, boolean overlay) {
            }
        };
        p.setPos(x, OY, z);
        return p;
    }

    private static BlockState at(LatticeWorld w, Cell c) {
        LatticeWorld.At at = w.at(c);
        return at == null ? Blocks.VOID_AIR.defaultBlockState() : at.state();
    }

    private static BlockEntity be(LatticeWorld w, Cell c) {
        LatticeWorld.At at = w.at(c);
        return at == null ? null : at.level().getBlockEntity(at.pos());
    }

    /** Sound packets of an event the probe saw for a player. */
    private int sounds(ServerPlayer p, SoundEvent sound) {
        int n = 0;
        for (Object[] e : packets) {
            if (e[0] == p && e[1] instanceof ClientboundSoundPacket s && s.getSound().value() == sound) n++;
        }
        return n;
    }

    private ClientboundSoundPacket firstSound(ServerPlayer p, SoundEvent sound) {
        for (Object[] e : packets) if (e[0] == p && e[1] instanceof ClientboundSoundPacket s && s.getSound().value() == sound) return s;
        return null;
    }

    // ------------------------------------------------------------------ place

    @Override
    public void place(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        if (tick == 0) {
            SelfTest.forceArea(world, OX - 16, OZ - 16, OX + 56, OZ + 56, true);
            BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
            for (int x = OX - 2; x <= OX + 44; x++)
                for (int z = OZ - 2; z <= OZ + 44; z++)
                    for (int y = OY - 1; y <= OY + 3; y++)
                        world.setBlock(m.set(x, y, z), y == OY - 1 ? STONE : Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            world.setBlock(WORLD_SENSOR, Blocks.SCULK_SENSOR.defaultBlockState(), Block.UPDATE_ALL);
            actor = player(server, world, "actor", OX + 0.5D, OZ + 0.5D);
            listener = player(server, world, "listener", OX + 1.5D, OZ + 1.5D);
            far = player(server, world, "far", OX + 300.5D, OZ + 0.5D);
        } else if (tick == 1) {
            boolean ok = true;
            ok &= w.place(-3, ENDER.x(), ENDER.y(), ENDER.z(), Blocks.ENDER_CHEST.defaultBlockState(), false) == null;
            ok &= w.place(-3, CRAFTER.x(), CRAFTER.y(), CRAFTER.z(), Blocks.CRAFTER.defaultBlockState(), false) == null;
            ok &= w.place(-3, LECTERN.x(), LECTERN.y(), LECTERN.z(), Blocks.LECTERN.defaultBlockState(), false) == null;
            ok &= w.place(-3, SIGN.x(), SIGN.y(), SIGN.z(), Blocks.OAK_SIGN.defaultBlockState(), false) == null;
            ok &= w.place(-3, NOTE.x(), NOTE.y(), NOTE.z(), Blocks.NOTE_BLOCK.defaultBlockState(), false) == null;
            ok &= w.place(-3, ORE.x(), ORE.y(), ORE.z(), Blocks.REDSTONE_ORE.defaultBlockState(), false) == null;
            ok &= w.place(-3, LOG.x(), LOG.y(), LOG.z(), Blocks.OAK_LOG.defaultBlockState(), false) == null;
            ok &= w.place(-3, TRAPDOOR.x(), TRAPDOOR.y(), TRAPDOOR.z(), Blocks.OAK_TRAPDOOR.defaultBlockState(), false) == null;
            ok &= w.place(-3, FINE_SENSOR.x(), FINE_SENSOR.y(), FINE_SENSOR.z(), Blocks.SCULK_SENSOR.defaultBlockState(), false) == null;
            check(ok, "place the 1/8 test blocks");
            SelfTest.settle(w);
        } else if (tick == 2) {
            if (be(w, LECTERN) instanceof LecternBlockEntity lectern) lectern.setBook(new ItemStack(Items.WRITABLE_BOOK));
        } else if (tick == 60) {
            begin(server, world);
            menus(w);
        } else if (tick == 61) {
            sign(w);
        } else if (tick == 64) {
            signText(w);
        } else if (tick == 66) {
            signSent(w);
            attack(w);
            items(w);
            particles(w);
            broadcast(world, w);
            tnt(world, w);
        } else if (tick == 68) {
            noteHeard(w);
        } else if (tick == 100) {
            gameEvents(world, w);
        } else if (tick == 118) {
            gameEventsHeard(world, w);
            end(world);
        }
    }

    private void begin(MinecraftServer server, ServerLevel world) {
        LatticeEffects.TEST_LISTENERS.add(actor);
        LatticeEffects.TEST_LISTENERS.add(listener);
        LatticeEffects.TEST_LISTENERS.add(far);
        LatticeEffects.probe = (p, packet) -> packets.add(new Object[]{p, packet});
        LatticeEffects.particleProbe = (p, payload) -> particles.add(new Object[]{p, payload});
        viewer = player(server, world, "viewer", OX + 2.5D, OZ + 2.5D);
        sinkBefore = LatticeChunkTracker.sink();
        java.util.function.BiConsumer<ServerPlayer, GBPayload> before = sinkBefore;
        LatticeChunkTracker.setSink((p, payload) -> {
            if (p == viewer || p == actor || p == listener) payloads.add(payload);
            else if (before != null) before.accept(p, payload);
        });
        LatticeChunkTracker.grant(viewer, 20);
        LatticeChunkTracker.updateFor(server, viewer);
    }

    private void end(ServerLevel world) {
        LatticeEffects.TEST_LISTENERS.clear();
        LatticeEffects.probe = null;
        LatticeEffects.particleProbe = null;
        LatticeEffects.gameEventProbe = null;
        Hands.attackProbe = null;
        LatticeChunkTracker.forget(viewer);
        LatticeChunkTracker.setSink(sinkBefore);
        SelfTest.forceArea(world, OX - 16, OZ - 16, OX + 56, OZ + 56, false);
    }

    // ------------------------------------------------------------------ menus (D320)

    private void menus(LatticeWorld w) {
        ServerPlayer p = actor;
        BlockEntity ender = be(w, ENDER), crafter = be(w, CRAFTER), lectern = be(w, LECTERN);
        if (!(ender instanceof EnderChestBlockEntity e) || !(crafter instanceof CrafterBlockEntity c) || !(lectern instanceof LecternBlockEntity l)) {
            check(false, "the 1/8 ender chest, crafter and lectern exist (" + ender + ", " + crafter + ", " + lectern + ")");
            return;
        }
        Bodies.setTestSize(p, null);
        p.getEnderChestInventory().setActiveChest(e);
        var lecternMenu = l.createMenu(0, p.getInventory(), p);
        boolean enderOpen = e.stillValid(p) && p.getEnderChestInventory().stillValid(p);
        check(enderOpen && c.stillValid(p) && lecternMenu.stillValid(p),
                "a normal player 2 blocks away keeps a 1/8 ender chest, crafter and lectern open, in frame units (" + e.stillValid(p) + ", "
                        + c.stillValid(p) + ", " + lecternMenu.stillValid(p) + ")");
        Bodies.setTestSize(p, 0.125D);
        check(!e.stillValid(p) && !c.stillValid(p) && !lecternMenu.stillValid(p), "a 1/8 player 2 blocks (16 1/8-blocks) away loses them");
        Bodies.setTestSize(p, null);
        p.getEnderChestInventory().setActiveChest(null);
    }

    // ------------------------------------------------------------------ signs and block-entity updates (D321, D322)

    private void sign(LatticeWorld w) {
        ServerPlayer p = actor;
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        LatticeWorld.At at = w.at(SIGN);
        signPos = at == null ? null : at.pos();
        payloads.clear();
        var r = Hands.use(p, InteractionHand.MAIN_HAND, hit(SIGN, Direction.NORTH));
        boolean editor = false;
        for (GBPayload g : payloads) if (g instanceof EffectPayloads.SignEditor s && signPos != null && s.pos() == signPos.asLong()) editor = true;
        check(signPos != null && signPos.equals(LatticeScreens.editing(p)) && editor,
                "using a 1/8 sign opens the client's editor on the lattice sign (" + r + ", " + LatticeScreens.editing(p) + ", " + payloads.size() + " payloads)");
    }

    private void signText(LatticeWorld w) {
        ServerPlayer p = actor;
        BlockEntity be = be(w, SIGN);
        boolean editor = be instanceof SignBlockEntity s && p.getUUID().equals(s.getPlayerWhoMayEdit());
        check(editor, "three ticks later the player may still edit it (the lattice's sign looks for its editor in the world)");
        payloads.clear();
        List<FilteredText> lines = List.of(FilteredText.passThrough("tiny"), FilteredText.passThrough("sign"), FilteredText.passThrough(""),
                FilteredText.passThrough(""));
        //#if MC >= 26.3
        boolean routed = signPos != null && LatticeScreens.updateSign(p, signPos, SignTextSlot.FRONT, lines);
        String text = be instanceof SignBlockEntity s ? s.getText(SignTextSlot.FRONT).getMessages(false).get(0).getString() : "?";
        //#else
        //$$ boolean routed = signPos != null && LatticeScreens.updateSign(p, signPos, true, lines);
        //$$ String text = be instanceof SignBlockEntity s ? s.getFrontText().getMessage(0, false).getString() : "?";
        //#endif
        check(routed && "tiny".equals(text), "the text the client sends back is saved on the 1/8 sign (" + routed + ", '" + text + "')");
    }

    private void signSent(LatticeWorld w) {
        boolean sent = false;
        for (GBPayload g : payloads) {
            if (g instanceof LatticePayloads.BlockEntityData d && signPos != null && d.pos() == signPos.asLong() && d.tag() != null
                    && d.tag().toString().contains("tiny")) sent = true;
        }
        check(sent, "the sign's block-entity-only update reaches a viewer of its chunk (" + payloads.size() + " payloads)");
    }

    // ------------------------------------------------------------------ left click (D323)

    private final List<BlockState> attacked = new ArrayList<>();

    private void attack(LatticeWorld w) {
        ServerPlayer p = actor;
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        attacked.clear();
        packets.clear();
        Hands.attackProbe = attacked::add;
        Hands.startMining(p, hit(NOTE, Direction.UP));
        Hands.abortMining(p);
        Hands.startMining(p, hit(ORE, Direction.UP));
        Hands.abortMining(p);
        Hands.attackProbe = null;
        boolean note = attacked.stream().anyMatch(s -> s.is(Blocks.NOTE_BLOCK));
        BlockState ore = at(w, ORE);
        check(note, "a left click reaches the 1/8 note block's attack (" + attacked + ")");
        check(ore.is(Blocks.REDSTONE_ORE) && ore.getValue(RedStoneOreBlock.LIT), "a left click lights 1/8 redstone ore (" + ore + ")");
    }

    private void noteHeard(LatticeWorld w) {
        ClientboundSoundPacket s = firstSound(listener, SoundEvents.NOTE_BLOCK_HARP.value());
        Vec3 want = center(NOTE, Direction.UP).subtract(0, 0.0625D, 0);
        boolean placed = s != null && new Vec3(s.getX(), s.getY(), s.getZ()).distanceTo(center(NOTE, Direction.UP)) < 0.25D;
        check(sounds(listener, SoundEvents.NOTE_BLOCK_HARP.value()) == 1 && placed,
                "the 1/8 note block's note reaches a listener once, at the block (" + sounds(listener, SoundEvents.NOTE_BLOCK_HARP.value()) + ", "
                        + (s == null ? "none" : s.getX() + " " + s.getY() + " " + s.getZ()) + " vs " + want + ")");
        boolean event = false;
        for (GBPayload g : payloads) if (g instanceof LatticePayloads.BlockEvent) event = true;
        check(event, "and its block event reaches the viewer");
    }

    // ------------------------------------------------------------------ items used on lattice blocks (D324)

    private void items(LatticeWorld w) {
        ServerPlayer p = actor;
        packets.clear();
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
        var r = gulliverblocks.matter.ItemUse.useOn(p, InteractionHand.MAIN_HAND, hit(LOG, Direction.UP));
        int mine = sounds(p, SoundEvents.AXE_STRIP.value()), theirs = sounds(listener, SoundEvents.AXE_STRIP.value());
        check(at(w, LOG).is(Blocks.STRIPPED_OAK_LOG) && mine == 1 && theirs == 1,
                "a normal axe strips a 1/8 log and its user hears it exactly once, as does a bystander (" + r + ", " + at(w, LOG) + ", " + mine + ", "
                        + theirs + ")");
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        packets.clear();
        var r2 = Hands.use(p, InteractionHand.MAIN_HAND, hit(TRAPDOOR, Direction.UP));
        BlockState door = at(w, TRAPDOOR);
        int mine2 = sounds(p, SoundEvents.WOODEN_TRAPDOOR_OPEN), theirs2 = sounds(listener, SoundEvents.WOODEN_TRAPDOOR_OPEN);
        check(door.getValue(TrapDoorBlock.OPEN) && mine2 == 0 && theirs2 == 1,
                "a 1/8 trapdoor its client predicts: the server's sound goes to the bystander only (" + r2 + ", " + mine2 + ", " + theirs2 + ")");
    }

    // ------------------------------------------------------------------ particles (D325)

    private void particles(LatticeWorld w) {
        LatticeWorld.At at = w.at(NOTE);
        if (at == null || !(at.level() instanceof LatticeLevel l)) {
            check(false, "the 1/8 note block's level exists");
            return;
        }
        particles.clear();
        Vec3 c = Vec3.atCenterOf(at.pos());
        int n = l.sendParticles(ParticleTypes.HAPPY_VILLAGER, c.x, c.y, c.z, 5, 0.8D, 0.8D, 0.8D, 0.0D);
        int mine = 0, faraway = 0;
        EffectPayloads.Particles got = null;
        for (Object[] e : particles) {
            if (e[0] == listener) {
                mine++;
                got = (EffectPayloads.Particles) e[1];
            }
            if (e[0] == far) faraway++;
        }
        Vec3 want = center(NOTE, Direction.UP).subtract(0, 0.0625D, 0);
        boolean placed = got != null && got.lattice() == -3 && new Vec3(got.packet().x(), got.packet().y(), got.packet().z()).distanceTo(want) < 1.0E-6D
                && Math.abs(got.packet().xDist() - 0.1F) < 1.0E-6F;
        check(n >= 2 && mine == 1 && faraway == 0 && placed,
                "particles sent from a 1/8 level reach a nearby player once, at the world position and 1/8 spread, not a far one (" + n + ", " + mine
                        + ", " + faraway + ", " + (got == null ? "none" : got.packet().x() + " " + got.packet().y() + " " + got.packet().z() + " "
                        + got.packet().xDist()) + " vs " + want + ")");
    }

    // ------------------------------------------------------------------ broadcasts (D326)

    private void broadcast(ServerLevel world, LatticeWorld w) {
        LatticeWorld.At at = w.at(NOTE);
        if (at == null || !(at.level() instanceof LatticeLevel l)) return;
        ServerPlayer p = actor;
        packets.clear();
        ClientboundLevelEventPacket inWorld = new ClientboundLevelEventPacket(1000, BlockPos.containing(OX + 1, OY, OZ + 1), 0, false);
        ClientboundLevelEventPacket inLattice = new ClientboundLevelEventPacket(1000, at.pos(), 0, false);
        boolean vanilla = LatticeEffects.broadcast(List.of(p, listener), null, OX + 1, OY, OZ + 1, 16.0D, world.dimension(), inWorld);
        boolean[] handled = new boolean[2];
        Hands.framed(p, l, () -> {
            handled[0] = LatticeEffects.broadcast(List.of(p, listener), null, OX + 1, OY, OZ + 1, 16.0D, world.dimension(), inWorld);
            Vec3 c = Vec3.atCenterOf(at.pos());
            handled[1] = LatticeEffects.broadcast(List.of(p, listener), null, c.x, c.y, c.z, 64.0D, l.dimension(), inLattice);
            return true;
        }, false);
        int worldToActor = 0, latticeToAnyone = 0;
        for (Object[] e : packets) {
            if (e[1] == inWorld && e[0] == p) worldToActor++;
            if (e[1] == inLattice) latticeToAnyone++;
        }
        check(!vanilla && handled[0] && handled[1] && worldToActor == 1 && latticeToAnyone == 0,
                "a framed player hears the world's broadcasts where it really is, and none of the lattice dimension's (" + vanilla + ", " + worldToActor
                        + ", " + latticeToAnyone + ")");
    }

    // ------------------------------------------------------------------ TNT (D327)

    private void tnt(ServerLevel world, LatticeWorld w) {
        LatticeLevel l = w.levelOrCreate(-3, TNT.x(), TNT.z());
        if (l == null) return;
        packets.clear();
        BlockPos pos = l.levelPos(TNT.x(), TNT.y(), TNT.z());
        //#if MC >= 1.21.2
        boolean primed = TntBlock.prime(l, pos);
        //#else
        //$$ TntBlock.explode(l, pos); // before 1.21.2 priming always spawns the TNT
        //$$ boolean primed = true;
        //#endif
        Vec3 want = new Vec3((TNT.x() + 0.5D) / 8.0D, TNT.y() / 8.0D, (TNT.z() + 0.5D) / 8.0D);
        ClientboundSoundPacket s = firstSound(listener, SoundEvents.TNT_PRIMED);
        boolean placed = s != null && new Vec3(s.getX(), s.getY(), s.getZ()).distanceTo(want) < 0.2D; // sound packets carry 1/8-block positions
        check(primed && sounds(listener, SoundEvents.TNT_PRIMED) == 1 && placed,
                "a primed 1/8 TNT hisses once, where it was primed (" + primed + ", " + (s == null ? "none" : s.getX() + " " + s.getY() + " " + s.getZ())
                        + " vs " + want + ")");
        for (PrimedTnt e : world.getEntitiesOfClass(PrimedTnt.class, new AABB(want, want).inflate(2.0D))) e.discard();
    }

    // ------------------------------------------------------------------ game events (D328)

    private SculkSensorPhase worldBefore, fineBefore;

    private void gameEvents(ServerLevel world, LatticeWorld w) {
        worldBefore = SculkSensorBlock.getPhase(world.getBlockState(WORLD_SENSOR));
        fineBefore = at(w, FINE_SENSOR).is(Blocks.SCULK_SENSOR) ? SculkSensorBlock.getPhase(at(w, FINE_SENSOR)) : null;
        LatticeWorld.At spot = w.at(EVENT_SPOT);
        LatticeLevel l = w.levelOrCreate(-3, EVENT_SPOT.x(), EVENT_SPOT.z());
        if (l != null) {
            BlockPos pos = l.levelPos(EVENT_SPOT.x(), EVENT_SPOT.y(), EVENT_SPOT.z());
            // a container in a lattice opening (no body framed): the world's sensor 3 blocks away hears it
            l.gameEvent(GameEvent.CONTAINER_OPEN, Vec3.atCenterOf(pos), GameEvent.Context.of(null, Blocks.CHEST.defaultBlockState()));
        }
        // the world: a block opening half a block from the 1/8 sensor (four 1/8 blocks)
        Vec3 near = center(FINE_SENSOR, Direction.UP).add(0.5D, 0.0D, 0.0D);
        world.gameEvent(GameEvent.BLOCK_OPEN, near, GameEvent.Context.of(null, Blocks.OAK_TRAPDOOR.defaultBlockState()));
        check(spot == null || !spot.state().is(Blocks.SCULK_SENSOR), "the event spot is free");
    }

    private void gameEventsHeard(ServerLevel world, LatticeWorld w) {
        SculkSensorPhase worldNow = SculkSensorBlock.getPhase(world.getBlockState(WORLD_SENSOR));
        BlockState fine = at(w, FINE_SENSOR);
        SculkSensorPhase fineNow = fine.is(Blocks.SCULK_SENSOR) ? SculkSensorBlock.getPhase(fine) : null;
        check(worldBefore == SculkSensorPhase.INACTIVE && worldNow != SculkSensorPhase.INACTIVE,
                "a world sculk sensor hears a container opening in a 1/8 lattice 3 blocks away (" + worldBefore + " -> " + worldNow + ")");
        check(fineBefore == SculkSensorPhase.INACTIVE && fineNow != null && fineNow != SculkSensorPhase.INACTIVE,
                "a 1/8 sculk sensor hears a world block opening half a block away (" + fineBefore + " -> " + fineNow + ")");
    }

    // ------------------------------------------------------------------ verify

    @Override
    public void verify(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        if (tick == 0) SelfTest.forceArea(world, OX - 16, OZ - 16, OX + 56, OZ + 56, true);
        if (tick != 20) return;
        BlockEntity be = be(w, SIGN);
        //#if MC >= 26.3
        String text = be instanceof SignBlockEntity s ? s.getText(SignTextSlot.FRONT).getMessages(false).get(0).getString() : "?";
        //#else
        //$$ String text = be instanceof SignBlockEntity s ? s.getFrontText().getMessage(0, false).getString() : "?";
        //#endif
        check("tiny".equals(text), "the 1/8 sign's edited text is still there after the restart ('" + text + "')");
        SelfTest.forceArea(world, OX - 16, OZ - 16, OX + 56, OZ + 56, false);
    }
}
