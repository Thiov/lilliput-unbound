package gulliverblocks.client;

import com.mojang.blaze3d.platform.NativeImage;
import gulliverblocks.GBConfig;
import gulliverblocks.GulliverBlocks;
import gulliverblocks.api.ItemScale;
import gulliverblocks.hands.Hands;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.LatticeOctree;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
//#if MC >= 1.21.2
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
//#else
//$$
//#endif
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaterniond;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

import java.io.File;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Round 5 item check (R5 items, docs/status/R5-items.md): an unattended
 * client run ({@code -Dlilliput_unbound.itemcheck=true}, gradle -Pitemcheck,
 * scripts/itemcheck.sh) that photographs scaled items as a player sees them
 * and checks the numbers the drawing applies:
 * <ol>
 *   <li>drops of a 2x, a normal, a 1/2 and a 1/8 cobblestone side by side
 *       (and the same drawn the vanilla way): the sizes the drops are drawn
 *       at, their shadows, and their heights in the picture;</li>
 *   <li>first person at size 1: a 1/8 block (main hand) and a 1/2 block
 *       (offhand), then a normal block; third person front;</li>
 *   <li>with Gulliver on the run classpath: at size 1/8 a 1/8 sword, which
 *       must look like a normal sword in a normal player's hand;</li>
 *   <li>a hotbar of every scale with badges, and with badges switched off;</li>
 *   <li>a lone 1/2 cobblestone block, and one 1/2 piece of a cell of eight,
 *       mined in survival: the drop's item, scale, light and look, also drawn
 *       the vanilla way (play-test 1, report 3).</li>
 * </ol>
 * Logs "LILLIPUT UNBOUND ITEM CHECK PASS|FAIL" and quits. Kept in its own file
 * so it can be folded into the general player-scenario harness later.
 */
public final class ItemCheck {
    public static final boolean ENABLED = Boolean.getBoolean("lilliput_unbound.itemcheck");
    public static final String WORLD = "itemcheck";
    /** GB_ITEMCHECK_ONLY=fishing runs only the fishing line stations (round 12), for quick runs. */
    private static final boolean FISHING_ONLY = "fishing".equals(System.getenv("GB_ITEMCHECK_ONLY"));
    /** GB_ITEMCHECK_ONLY=particles: only the particle stations (R13). */
    private static final boolean PARTICLES_ONLY = "particles".equals(System.getenv("GB_ITEMCHECK_ONLY"));

    private ItemCheck() {}

    // ---- probes (render thread) -----------------------------------------------

    private static final Map<ItemDisplayContext, float[]> HELD = new EnumMap<>(ItemDisplayContext.class);
    private static final Map<Float, Float> DROPS = new TreeMap<>();
    private static final Set<Integer> BADGES = new TreeSet<>();

    /** An item render state was submitted with this scale and Gulliver undo, anchored here (MixinItemStackRenderStateR5). */
    public static void submitted(ItemDisplayContext context, float scale, float undo, org.joml.Matrix4fc pose) {
        HELD.put(context, new float[] {scale, undo});
        ANCHOR.put(context, inWorld(pose).getTranslation(new Vector3f()));
    }

    /** A drop was drawn at this size (MixinItemEntityRendererR5), with its extracted shadow. */
    //#if MC >= 1.21.2
    public static void dropSubmitted(ItemEntityRenderState state, float size) {
    //#else
    //$$ public static void dropSubmitted(Object state, float size) {
    //#endif
        //#if MC >= 1.21.2
        DROPS.put(size, state.shadowRadius);
        //#else
        //$$ // before 1.21.2 the shadow is the renderer's 0.15 times the drop's size (MixinEntityRendererShadowClassic)
        //$$ DROPS.put(size, 0.15F * size);
        //#endif
    }

    /** A slot badge was drawn (ScaledItems.badge). */
    public static void badgeDrawn(int k) {
        BADGES.add(k);
    }

    private static final Map<ItemDisplayContext, String> WANDS = new EnumMap<>(ItemDisplayContext.class);

    /** The Lattice Wand's floating layer was drawn (WandItemModel): the block (null: the sparkle), its edge, the tip's state. */
    public static void wandDrawn(ItemDisplayContext context, @Nullable BlockState block, float edge, boolean charged) {
        WANDS.put(context, wand(block, edge, charged));
    }

    private static String wand(@Nullable BlockState block, double edge, boolean charged) {
        String what = block == null ? "sparkle" : net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block.getBlock()).getPath();
        return String.format(java.util.Locale.ROOT, "%s %.2f %s", what, edge, charged ? "charged" : "recharging");
    }

    private static void clearProbes() {
        HELD.clear();
        DROPS.clear();
        BADGES.clear();
        WANDS.clear();
        ITEM_POSE.clear();
        ANCHOR.clear();
        line = null;
        lineEye = null;
    }

    // ---- world ---------------------------------------------------------------

    //#if FORGE && MC < 1.21.2
    //$$ /** The world waits for the title screen (createWorld), and was opened from it. */
    //$$ private static boolean fromTitle, opened;
    //$$
    //#endif
    /** Creates the check's world when --quickPlaySingleplayer names it and it doesn't exist (MixinQuickPlayItemCheckR5). */
    public static boolean createWorld(Minecraft mc, @Nullable String id) {
        if (!WORLD.equals(id) || mc.getLevelSource().levelExists(id)) return false;
        //#if FORGE && MC < 1.21.2
        //$$ // Forge 1.21.1 runs quick play before its event bus starts: a world opened there has no mod commands and no loot
        //$$ // modifiers. It is opened from the title screen, as a player does (as Gulliver's client self-test there).
        //$$ if (!fromTitle) {
        //$$     fromTitle = true;
        //$$     mc.setScreen(new net.minecraft.client.gui.screens.TitleScreen());
        //$$     return true;
        //$$ }
        //#endif
        //#if MC >= 26.1
        net.minecraft.world.level.LevelSettings settings = new net.minecraft.world.level.LevelSettings(id, GameType.CREATIVE,
                net.minecraft.world.level.LevelSettings.DifficultySettings.DEFAULT, true, net.minecraft.world.level.WorldDataConfiguration.DEFAULT);
        //#else
        //$$ net.minecraft.world.level.LevelSettings settings = new net.minecraft.world.level.LevelSettings(id, GameType.CREATIVE, false,
        //$$         net.minecraft.world.Difficulty.NORMAL, true,
        //$$         new net.minecraft.world.level.gamerules.GameRules(net.minecraft.world.level.WorldDataConfiguration.DEFAULT.enabledFeatures()),
        //$$         net.minecraft.world.level.WorldDataConfiguration.DEFAULT);
        //#endif
        mc.createWorldOpenFlows().createFreshLevel(id, settings, new net.minecraft.world.level.levelgen.WorldOptions(0L, false, false),
                ItemCheck::voidWorld, new net.minecraft.client.gui.screens.TitleScreen());
        return true;
    }

    private static net.minecraft.world.level.levelgen.WorldDimensions voidWorld(net.minecraft.core.HolderLookup.Provider registries) {
        net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings flat = registries
                .lookupOrThrow(net.minecraft.core.registries.Registries.FLAT_LEVEL_GENERATOR_PRESET)
                .getOrThrow(net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorPresets.THE_VOID).value().settings();
        return net.minecraft.world.level.levelgen.presets.WorldPresets.createNormalWorldDimensions(registries)
                .replaceOverworldGenerator(registries, new net.minecraft.world.level.levelgen.FlatLevelSource(flat));
    }

    // ---- the script ------------------------------------------------------------

    private record Step(int after, Runnable action) {}

    private static final List<Step> STEPS = new ArrayList<>();
    private static final List<String[]> CHECKS = new ArrayList<>();
    private static final Map<String, int[]> IMAGES = new HashMap<>();
    private static int ticks, next, due = 40, width, height;
    private static boolean gulliver;

    /** The platform's top (y) and the 1/2 cobblestone mined in step 5 (lattice -1 cell). */
    private static final int TOP = 100;
    private static final LatticeOctree.Cell MINED = new LatticeOctree.Cell(-1, 4, 2 * TOP, 4);
    /** Drops of step 1: scale k and x (world), all at z = DROP_Z. */
    private static final int[] DROP_K = {1, 0, -1, -3};
    private static final double[] DROP_X = {-0.9D, -0.15D, 0.35D, 0.75D};
    private static final double DROP_Z = 0.6D;
    /** The hotbar of step 4: every scale of the default range and two of the experimental one. */
    private static final int[] HOTBAR_K = {-3, -2, -1, 0, 1, 2, 3, -4, 4};

    /** Called every client tick (MixinMinecraftItemCheckR5); does nothing unless enabled. */
    public static void tick() {
        if (!ENABLED) return;
        Minecraft mc = Minecraft.getInstance();
        //#if FORGE && MC < 1.21.2
        //$$ if (fromTitle && !opened && mc.getOverlay() == null && mc.screen instanceof net.minecraft.client.gui.screens.TitleScreen) {
        //$$     opened = true;
        //$$     createWorld(mc, WORLD);
        //$$     return;
        //$$ }
        //#endif
        MinecraftServer server = mc.getSingleplayerServer();
        if (mc.level == null || mc.player == null || server == null) return;
        if (STEPS.isEmpty()) script(mc, server);
        // Nothing may cover the view or pause the game (Gulliver's "Choose Your Size" screen opens on a new world).
        net.minecraft.client.gui.screens.Screen open = mc.gui.screen();
        if (open instanceof net.minecraft.client.gui.screens.LevelLoadingScreen) return;
        if (open != null) {
            GulliverBlocks.LOGGER.info("item check: closing {}", open.getClass().getName());
            mc.gui.setScreen(null);
        }
        ticks++;
        for (Track t : TRACKS) t.tick();
        while (next < STEPS.size() && ticks >= due) {
            Step s = STEPS.get(next++);
            try {
                s.action().run();
            } catch (RuntimeException e) {
                check(false, "step " + next + " threw " + e);
                GulliverBlocks.LOGGER.error("item check step {}", next, e);
            }
            if (next < STEPS.size()) due = ticks + STEPS.get(next).after();
        }
    }

    private static void step(int after, Runnable action) {
        STEPS.add(new Step(after, action));
    }

    private static void server(MinecraftServer server, java.util.function.Consumer<ServerPlayer> action) {
        server.execute(() -> {
            ServerPlayer p = server.getPlayerList().getPlayers().isEmpty() ? null : server.getPlayerList().getPlayers().getFirst();
            if (p != null) action.accept(p);
        });
    }

    private static void command(MinecraftServer server, String command) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command);
    }

    private static void look(ServerPlayer p, double x, double eyeY, double z, float yaw, float pitch) {
        p.teleportTo((ServerLevel) p.level(), x, eyeY - p.getEyeHeight(), z, Set.of(), yaw, pitch, true);
    }

    private static ItemStack at(net.minecraft.world.item.Item item, int k) {
        return ItemScale.with(new ItemStack(item), k);
    }

    private static void hands(ServerPlayer p, ItemStack main, ItemStack off) {
        p.getInventory().clearContent();
        p.getInventory().setSelectedSlot(0);
        p.getInventory().setItem(0, main);
        p.setItemSlot(EquipmentSlot.OFFHAND, off);
    }

    private static void script(Minecraft mc, MinecraftServer server) {
        gulliver = gulliverblocks.platform.Services.platform().isModLoaded("gulliver");
        // 0. Setup: noon, a stone platform in the void, a creative player, no HUD.
        step(0, () -> {
            if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle();
            mc.options.entityShadows().set(false);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            server(server, p -> {
                command(server, "time set noon");
                command(server, "weather clear");
                command(server, "fill -8 " + (TOP - 1) + " -8 8 " + (TOP - 1) + " 8 minecraft:smooth_stone");
                p.setGameMode(GameType.SPECTATOR);
                hands(p, ItemStack.EMPTY, ItemStack.EMPTY);
                look(p, 0.0D, TOP + 0.45D, -1.6D, 0.0F, 10.0F);
            });
        });
        if (!FISHING_ONLY) particleStations(mc, server);
        if (!FISHING_ONLY) pitchStation(mc, server);
        if (!FISHING_ONLY) brushStation(mc, server);
        if (!FISHING_ONLY && !PARTICLES_ONLY) itemStations(mc, server);
        if (!PARTICLES_ONLY) fishingStations(mc, server);
        step(40, () -> finish(mc));
    }

    // ---- particles born from a lattice's particles (round 13, D530) --------------------------------------------

    /** A particle of the running particle station: what it was drawn at, its box, and its way. */
    private static final class Track {
        final net.minecraft.client.particle.Particle p;
        final double x0, y0, z0;
        final int born = ticks;
        double top, low, size;
        int died = -1;

        Track(net.minecraft.client.particle.Particle p) {
            this.p = p;
            Vec3 at = ((ScaledParticles.Tree) p).gb$r7ePos();
            x0 = at.x;
            y0 = at.y;
            z0 = at.z;
            top = low = at.y;
        }

        void tick() {
            if (died >= 0) return;
            double y = ((ScaledParticles.Tree) p).gb$r7ePos().y;
            top = Math.max(top, y);
            low = Math.min(low, y);
            if (p instanceof net.minecraft.client.particle.SingleQuadParticle q) size = Math.max(size, q.getQuadSize(0.0F));
            if (!p.isAlive()) died = ticks;
        }
    }

    private static final List<Track> TRACKS = new ArrayList<>();
    /** The normal size's numbers: the falling drop's ticks; the embers' mean size and rise, their smoke's mean size. */
    private static final double[] NORMAL = new double[4];
    private static final int EMBERS = 60;

    private static void emit(Minecraft mc, double s, net.minecraft.core.particles.ParticleOptions o, double x, double y, double z) {
        if (s == 1.0D) {
            mc.level.addParticle(o, x, y, z, 0.0D, 0.0D, 0.0D);
            return;
        }
        for (ClientLatticeLevel l : ClientLattices.levels()) {
            if (l.transform().scale() != s) continue;
            l.addParticle(o, l.transform().toLevelX(x), l.transform().toLevelY(y), l.transform().toLevelZ(z), 0.0D, 0.0D, 0.0D);
            return;
        }
    }

    private static boolean near(double got, double want, double factor) {
        return got > want / factor && got < want * factor;
    }

    /**
     * A hanging drop three blocks (of its size) above the platform lets go, falls and splashes; lava embers fly and
     * smoke: at 1/8 and 2x as at size 1, all lengths times the scale, in the same time.
     */
    private static void particleStations(Minecraft mc, MinecraftServer server) {
        step(40, () -> server(server, p -> {
            LatticeWorld w = LatticeWorld.of((ServerLevel) p.level());
            check(w.place(-3, 8 * 7, 8 * TOP, 8 * 7, Blocks.STONE.defaultBlockState(), true) == null, "particles: a 1/8 block placed");
            check(w.place(1, 3, TOP / 2, 3, Blocks.STONE.defaultBlockState(), true) == null, "particles: a 2x block placed");
        }));
        for (double s : new double[] {1.0D, 0.125D, 2.0D}) {
            String what = "particles of size " + s + ": ";
            step(40, () -> {
                TRACKS.clear();
                ScaledParticles.probe = p -> TRACKS.add(new Track(p));
                emit(mc, s, net.minecraft.core.particles.ParticleTypes.DRIPPING_WATER, 0.5D, TOP + 3.0D * s, 0.5D);
            });
            step(75, () -> {
                check(TRACKS.size() == 3, what + "a hanging drop, a falling one and a splash: " + TRACKS.size() + " particles");
                if (TRACKS.size() != 3) return;
                Track hang = TRACKS.get(0), fall = TRACKS.get(1), splash = TRACKS.get(2);
                int t = fall.died - fall.born;
                if (s == 1.0D) NORMAL[0] = t;
                check(hang.size / s > 0.09D && hang.size / s < 0.21D, what + "the hanging drop's size " + hang.size);
                check(fall.size / s > 0.09D && fall.size / s < 0.21D, what + "the falling drop's size " + fall.size);
                check(splash.size / s > 0.09D && splash.size / s < 0.21D, what + "the splash's size " + splash.size);
                check(fall.died >= 0 && Math.abs(fall.low - TOP) < 0.05D && Math.abs(t - NORMAL[0]) <= 1.0D,
                        what + "fell to " + fall.low + " in " + t + " ticks, at size 1 " + NORMAL[0]);
                // vanilla's fastest splash (0.3 a tick, gravity 0.04, drag 0.98) rises 0.902 of its blocks
                check(splash.top - splash.y0 < 0.91D * s, what + "the splash rose " + (splash.top - splash.y0));
            });
            step(20, () -> {
                TRACKS.clear();
                for (int i = 0; i < EMBERS; i++) emit(mc, s, net.minecraft.core.particles.ParticleTypes.LAVA, 0.5D, TOP + 0.1D * s, 0.5D);
            });
            step(140, () -> {
                double size = 0.0D, rise = 0.0D, smoke = 0.0D;
                int puffs = TRACKS.size() - EMBERS;
                for (int i = 0; i < TRACKS.size(); i++) {
                    Track t = TRACKS.get(i);
                    if (i < EMBERS) {
                        size += t.size / EMBERS / s;
                        rise += (t.top - t.y0) / EMBERS / s;
                    } else {
                        smoke += t.size / puffs / s;
                    }
                }
                if (s == 1.0D) {
                    NORMAL[1] = size;
                    NORMAL[2] = rise;
                    NORMAL[3] = smoke;
                }
                String n = String.format(java.util.Locale.ROOT, "%d embers of %.3f rose %.3f, %d puffs of %.3f (in blocks of their size; at size 1 %.3f, %.3f, %.3f)",
                        EMBERS, size, rise, puffs, smoke, NORMAL[1], NORMAL[2], NORMAL[3]);
                check(puffs > EMBERS && near(size, NORMAL[1], 1.6D), what + "embers' size: " + n);
                check(puffs > EMBERS && near(rise, NORMAL[2], 1.6D), what + "embers' rise: " + n);
                check(puffs > EMBERS && near(smoke, NORMAL[3], 1.5D), what + "embers' smoke: " + n);
                TRACKS.clear();
                ScaledParticles.probe = null;
            });
        }
        step(2, () -> server(server, p -> {
            command(server, "lilliput_unbound remove -3 7.05 " + TOP + ".05 7.05");
            command(server, "lilliput_unbound remove 1 6.5 " + TOP + ".5 6.5");
        }));
    }

    // ---- pitch beyond vanilla's limits (round 13, D532) -----------------------------------------------------------

    /** A note block's note (pitch 1) and its lowest and highest, of 1/8 and 8x blocks, as the sound engine plays them; a normal sound stays clamped. */
    private static void pitchStation(Minecraft mc, MinecraftServer server) {
        step(2, () -> server(server, p -> {
            LatticeWorld w = LatticeWorld.of((ServerLevel) p.level());
            check(w.place(-3, 8 * 5, 8 * TOP, 8 * 5, Blocks.STONE.defaultBlockState(), true) == null
                    && w.place(3, -1, (TOP + 4) / 8, 1, Blocks.STONE.defaultBlockState(), true) == null, "pitch: a 1/8 and an 8x block placed");
        }));
        step(40, () -> {
            var engine = ((gulliverblocks.mixin.client.SoundManagerAccessorR13) mc.getSoundManager()).gb$r13Engine();
            var note = net.minecraft.sounds.SoundEvents.NOTE_BLOCK_HARP;
            List<net.minecraft.client.resources.sounds.SoundInstance> made = WidePitch.made = new ArrayList<>();
            for (float pitch : new float[] {0.5F, 1.0F, 2.0F}) {
                for (int k : new int[] {-3, 3}) {
                    double heard = Math.scalb(1.0D, k) / gulliverblocks.api.Bodies.size(mc.player);
                    float want = Math.max(0.125F, Math.min(8.0F, (float) (pitch / Math.sqrt(heard))));
                    made.clear();
                    for (ClientLatticeLevel l : ClientLattices.levels()) {
                        if (l.transform().scale() != Math.scalb(1.0D, k)) continue;
                        // a client level plays only what its own player causes (the rest is the server's)
                        l.playSeededSound(mc.player, l.transform().toLevelX(0.5D), l.transform().toLevelY(TOP + 1.0D), l.transform().toLevelZ(0.5D), note,
                                net.minecraft.sounds.SoundSource.RECORDS, 1.0F, pitch, 1L);
                        break;
                    }
                    // the server's payload for the same note
                    ClientLattices.onSound(new gulliverblocks.network.EffectPayloads.Sound(new net.minecraft.network.protocol.game.ClientboundSoundPacket(note,
                            net.minecraft.sounds.SoundSource.RECORDS, 0.5D, TOP + 1.0D, 0.5D, 1.0F, (float) (pitch / Math.sqrt(heard)), 1L), null));
                    StringBuilder got = new StringBuilder();
                    boolean ok = made.size() == 2;
                    for (var s : made) {
                        float at = ((gulliverblocks.mixin.client.SoundEngineAccessorR13) engine).gb$r13CalculatePitch(s);
                        got.append(' ').append(at);
                        ok &= Math.abs(at - want) < 1.0e-3F;
                    }
                    check(ok, "pitch: a note of " + pitch + " of a block of size " + Math.scalb(1.0D, k) + " plays at" + got + ", want " + want);
                }
            }
            made.clear();
            mc.level.playLocalSound(0.5D, TOP + 1.0D, 0.5D, net.minecraft.sounds.SoundEvents.ITEM_PICKUP, net.minecraft.sounds.SoundSource.PLAYERS, 1.0F, 3.4F, false);
            check(made.size() == 1 && ((gulliverblocks.mixin.client.SoundEngineAccessorR13) engine).gb$r13CalculatePitch(made.get(0)) == 2.0F,
                    "pitch: vanilla's own sounds keep vanilla's limit");
            WidePitch.made = null;
            server(server, p -> {
                command(server, "lilliput_unbound remove -3 5.05 " + TOP + ".05 5.05");
                command(server, "lilliput_unbound remove 3 -4 " + (TOP + 8) + " 12");
            });
        });
        step(5, () -> {});
    }

    // ---- brushing at scale (round 13, D533) ----------------------------------------------------------------------

    /** Holding the use key with a brush on 1/8 suspicious sand: dust of its size on the client, and after ten strokes it is sand. */
    private static void brushStation(Minecraft mc, MinecraftServer server) {
        LatticeOctree.Cell sand = new LatticeOctree.Cell(-3, 4, 8 * TOP, 12);
        step(2, () -> server(server, p -> {
            LatticeWorld w = LatticeWorld.of((ServerLevel) p.level());
            check(w.place(sand.k(), sand.x(), sand.y(), sand.z(), Blocks.SUSPICIOUS_SAND.defaultBlockState(), true) == null, "brush: 1/8 suspicious sand placed");
            LatticeWorld.At at = w.at(sand);
            if (at.level().getBlockEntity(at.pos()) instanceof net.minecraft.world.level.block.entity.BrushableBlockEntity b)
                b.setLootTable(net.minecraft.world.level.storage.loot.BuiltInLootTables.DESERT_WELL_ARCHAEOLOGY, 7L);
            p.setGameMode(GameType.SURVIVAL);
            hands(p, new ItemStack(Items.BRUSH), ItemStack.EMPTY);
            look(p, 0.5625D, TOP + p.getEyeHeight(), 0.3D, 0.0F, (float) Math.toDegrees(Math.atan2(p.getEyeHeight() - 0.1D, 1.2625D)));
        }));
        step(40, () -> {
            ClientBrushing.bursts = 0;
            mc.options.keyUse.setDown(true);
        });
        step(125, () -> {
            mc.options.keyUse.setDown(false);
            LatticeTargeting.Where w = LatticeTargeting.where(sand);
            BlockState now = w == null ? null : w.state();
            check(now != null && now.is(Blocks.SAND) && ClientBrushing.bursts >= 10 && ClientBrushing.bursts <= 13,
                    "brush: 1/8 suspicious sand is " + now + " after " + ClientBrushing.bursts + " bursts of dust");
            server(server, p -> {
                check(p.getMainHandItem().getDamageValue() == 1, "brush: worn by " + p.getMainHandItem().getDamageValue());
                command(server, "lilliput_unbound remove -3 0.55 " + TOP + ".05 1.55");
                command(server, "kill @e[type=item]");
                p.setGameMode(GameType.SPECTATOR);
                hands(p, ItemStack.EMPTY, ItemStack.EMPTY);
                look(p, 0.0D, TOP + 0.45D, -1.6D, 0.0F, 10.0F);
            });
        });
        step(20, () -> {});
    }

    /** Sections 1 to 5: drops, held items, the wand and the press, the hotbar, a mined 1/2 block. */
    private static void itemStations(Minecraft mc, MinecraftServer server) {
        // 1. Drops.
        step(60, () -> shot(mc, "drops_empty"));
        step(2, () -> server(server, p -> {
            ServerLevel world = (ServerLevel) p.level();
            for (int i = 0; i < DROP_K.length; i++) {
                ItemEntity e = new ItemEntity(world, DROP_X[i], TOP + 0.01D, DROP_Z, at(Items.COBBLESTONE, DROP_K[i]), 0.0D, 0.0D, 0.0D);
                e.setNeverPickUp();
                e.setUnlimitedLifetime();
                world.addFreshEntity(e);
            }
        }));
        step(60, ItemCheck::clearProbes);
        step(10, () -> {
            for (int k : DROP_K) {
                float s = (float) ItemDrawLaw.size(k);
                check(DROPS.containsKey(s), "drop k=" + k + " drawn at " + s + ": " + DROPS.keySet());
            }
            shot(mc, "drops");
        });
        step(2, () -> ScaledItems.enabled = false);
        step(10, () -> shot(mc, "drops_vanilla"));
        step(2, () -> {
            ScaledItems.enabled = true;
            mc.options.entityShadows().set(true);
        });
        step(20, ItemCheck::clearProbes);
        step(10, () -> {
            for (int k : DROP_K) {
                float s = (float) ItemDrawLaw.size(k);
                Float r = DROPS.get(s);
                check(r != null && Math.abs(r - 0.15F * s) < 1.0e-4F, "shadow of the k=" + k + " drop " + r + ", want " + 0.15F * s);
            }
            shot(mc, "drops_shadows");
        });
        // 2. Held at size 1, first person (looking at the sky) and third person.
        step(2, () -> {
            mc.gui.hud.toggle();
            server(server, p -> {
                for (ItemEntity e : ((ServerLevel) p.level()).getEntitiesOfClass(ItemEntity.class, new AABB(-8, TOP - 2, -8, 8, TOP + 4, 8))) e.discard();
                p.setGameMode(GameType.CREATIVE);
                hands(p, at(Items.COBBLESTONE, -3), at(Items.COBBLESTONE, -1));
                look(p, 0.0D, TOP + 1.62D, 0.0D, 0.0F, -50.0F);
            });
        });
        step(40, ItemCheck::clearProbes);
        step(5, () -> {
            checkHeld(ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, (float) Math.sqrt(0.125D), "first person, size 1, 1/8 block in the main hand (D285: sqrt of 1/8)");
            checkHeld(ItemDisplayContext.FIRST_PERSON_LEFT_HAND, (float) Math.sqrt(0.5D), "first person, size 1, 1/2 block in the offhand (sqrt of 1/2)");
            shot(mc, "held_tiny");
        });
        step(2, () -> server(server, p -> hands(p, new ItemStack(Items.COBBLESTONE), ItemStack.EMPTY)));
        step(30, ItemCheck::clearProbes);
        step(5, () -> {
            checkHeld(ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, 1.0F, "first person, size 1, normal block");
            shot(mc, "held_normal");
        });
        wandStations(mc, server);
        // The Gulliver Press's own look (D302): shrink mode off, shrink powered (lamp lit), grow with the ram down;
        // its item in the hotbar. Screenshot only, for a look.
        step(2, () -> server(server, p -> {
            ServerLevel w = (ServerLevel) p.level();
            BlockState base = gulliverblocks.init.GBBlocks.PRESS.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, net.minecraft.core.Direction.SOUTH);
            w.setBlock(new BlockPos(-2, TOP, 3), base, 2);
            w.setBlock(new BlockPos(0, TOP, 3), base.setValue(gulliverblocks.block.GulliverPressBlock.POWERED, true), 2);
            w.setBlock(new BlockPos(2, TOP, 3), base.setValue(gulliverblocks.block.GulliverPressBlock.SHRINK, false)
                    .setValue(gulliverblocks.block.GulliverPressBlock.STAMPING, true), 2);
            hands(p, ItemStack.EMPTY, ItemStack.EMPTY);
            p.getInventory().setItem(2, new ItemStack(gulliverblocks.init.GBItems.PRESS));
            look(p, 0.5D, TOP + 1.9D, 7.4D, 180.0F, 20.0F);
        }));
        step(30, ItemCheck::clearProbes);
        step(5, () -> shot(mc, "press"));
        step(2, () -> server(server, p -> {
            ServerLevel w = (ServerLevel) p.level();
            for (int x = -2; x <= 2; x += 2) w.setBlock(new BlockPos(x, TOP, 3), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
            p.getInventory().setItem(2, ItemStack.EMPTY);
        }));
        step(2, () -> {
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            server(server, p -> {
                hands(p, at(Items.COBBLESTONE, -3), new ItemStack(Items.IRON_SWORD));
                look(p, 0.0D, TOP + 1.62D, 0.0D, 0.0F, 0.0F);
            });
        });
        step(30, ItemCheck::clearProbes);
        step(5, () -> {
            checkHeld(ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, (float) Math.sqrt(0.125D), "third person, size 1, 1/8 block (sqrt of 1/8)");
            checkHeld(ItemDisplayContext.THIRD_PERSON_LEFT_HAND, 1.0F, "third person, size 1, normal sword in the offhand");
            shot(mc, "third");
        });
        // 3. The vanilla reference: a normal sword in a normal player's hand; then a 1/8 player's 1/8 sword.
        step(2, () -> {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            server(server, p -> {
                hands(p, new ItemStack(Items.IRON_SWORD), ItemStack.EMPTY);
                look(p, 0.0D, TOP + 1.62D, 0.0D, 0.0F, -50.0F);
            });
        });
        step(30, ItemCheck::clearProbes);
        step(5, () -> {
            checkHeld(ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, 1.0F, "first person, size 1, normal sword");
            shot(mc, "sword_normal");
        });
        if (gulliver) {
            step(2, () -> server(server, p -> {
                command(server, "basesize 0.125 " + p.getScoreboardName());
                hands(p, at(Items.IRON_SWORD, -3), ItemStack.EMPTY);
            }));
            step(60, () -> server(server, p -> look(p, 0.0D, p.getEyeY(), 0.0D, 0.0F, -50.0F)));
            step(40, ItemCheck::clearProbes);
            step(5, () -> {
                float drawn = ScaledItems.drawnSize(mc.player);
                check(Math.abs(drawn - 0.125F) < 1.0e-4F, "Gulliver draws the player at " + drawn + ", want 0.125");
                float[] h = HELD.get(ItemDisplayContext.FIRST_PERSON_RIGHT_HAND);
                float g = ScaledItems.gulliverClassic() ? ScaledItems.gulliverFirstPerson(drawn) : 1.0F;
                check(h != null && Math.abs(h[0] * h[1] * g - 1.0F) < 1.0e-3F,
                        "first person, size 1/8, 1/8 sword: ours " + str(h) + " x Gulliver's " + g + " = 1 (vanilla)");
                shot(mc, "sword_tiny_at_tiny");
            });
            step(2, () -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
            step(30, ItemCheck::clearProbes);
            step(5, () -> {
                float[] h = HELD.get(ItemDisplayContext.THIRD_PERSON_RIGHT_HAND);
                float drawn = ScaledItems.drawnSize(mc.player);
                float g = ScaledItems.gulliverClassic() ? ItemDrawLaw.gulliverThirdPerson(drawn) : 1.0F;
                // World size of the sword = model scale (drawn) x Gulliver's factor x ours: the sword's own 1/8.
                check(h != null && Math.abs(drawn * g * h[0] * h[1] - 0.125F) < 1.0e-3F,
                        "third person, size 1/8, 1/8 sword: " + drawn + " x " + g + " x " + str(h) + " = 0.125");
                shot(mc, "third_tiny");
            });
            proportionalStations(mc, server);
            step(2, () -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                server(server, p -> command(server, "basesize 1 " + p.getScoreboardName()));
            });
        } else {
            step(2, () -> GulliverBlocks.LOGGER.info("item check: Gulliver is not on the run classpath, size-1/8 steps skipped"));
        }
        // 4. The hotbar with badges, then with badges switched off.
        step(60, () -> server(server, p -> {
            hands(p, ItemStack.EMPTY, ItemStack.EMPTY);
            for (int i = 0; i < HOTBAR_K.length; i++) p.getInventory().setItem(i, at(Items.COBBLESTONE, HOTBAR_K[i]));
            look(p, 0.0D, p.getEyeY(), 0.0D, 0.0F, -50.0F);
        }));
        step(30, ItemCheck::clearProbes);
        step(5, () -> {
            Set<Integer> want = new TreeSet<>();
            for (int k : HOTBAR_K) if (k != 0) want.add(k);
            check(BADGES.equals(want), "badges drawn " + BADGES + ", want " + want);
            // A 1/8 bundle's tooltip shows its (unstamped) contents at 1/8 (D263).
            ItemStack bundle = at(Items.BUNDLE, -3);
            //#if MC >= 26.1
            bundle.set(DataComponents.BUNDLE_CONTENTS, new net.minecraft.world.item.component.BundleContents(
                    List.of(new net.minecraft.world.item.ItemStackTemplate(Items.COBBLESTONE, 2))));
            boolean shown = Items.BUNDLE.getTooltipImage(bundle).map(t -> t instanceof net.minecraft.world.inventory.tooltip.BundleTooltip b
                    && b.contents().items().stream().allMatch(i -> ItemScale.of(i.create()) == -3)).orElse(false);
            //#else
            //$$ bundle.set(DataComponents.BUNDLE_CONTENTS, new net.minecraft.world.item.component.BundleContents(
            //$$         List.of(new ItemStack(Items.COBBLESTONE, 2))));
            //$$ boolean shown = Items.BUNDLE.getTooltipImage(bundle).map(t -> t instanceof net.minecraft.world.inventory.tooltip.BundleTooltip b
            //$$         && b.contents().itemCopyStream().allMatch(i -> ItemScale.of(i) == -3)).orElse(false);
            //#endif
            check(shown, "a 1/8 bundle's tooltip shows its contents at 1/8");
            shot(mc, "hotbar");
            GBConfig.INSTANCE.scaleBadges = false;
        });
        step(2, ItemCheck::clearProbes);
        step(10, () -> {
            check(BADGES.isEmpty(), "badges switched off: none drawn (" + BADGES + ")");
            shot(mc, "hotbar_off");
            GBConfig.INSTANCE.scaleBadges = true;
        });
        // 5. Play-test 1, report 3: a 1/2 cobblestone block mined in survival.
        step(2, () -> server(server, p -> {
            p.setGameMode(GameType.SURVIVAL);
            hands(p, at(Items.WOODEN_PICKAXE, -1), ItemStack.EMPTY);
            LatticeWorld w = LatticeWorld.of((ServerLevel) p.level());
            String err = w.place(MINED.k(), MINED.x(), MINED.y(), MINED.z(), Blocks.COBBLESTONE.defaultBlockState(), true);
            check(err == null, "1/2 cobblestone placed: " + err);
            look(p, 2.25D, TOP + 1.62D, -0.6D, 0.0F, 30.0F);
        }));
        step(40, () -> server(server, p -> {
            boolean broke = Hands.destroy(p, LatticeWorld.of((ServerLevel) p.level()), MINED, true);
            check(broke, "1/2 cobblestone mined in survival");
        }));
        step(60, () -> server(server, p -> {
            List<ItemEntity> drops = ((ServerLevel) p.level()).getEntitiesOfClass(ItemEntity.class, new AABB(0, TOP - 2, 0, 4, TOP + 3, 4));
            for (ItemEntity e : drops) {
                GulliverBlocks.LOGGER.info("item check: mined drop on the server: {} x{} scale {} at {} components {}",
                        net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(e.getItem().getItem()), e.getItem().getCount(),
                        ItemScale.of(e.getItem()), e.position(), e.getItem().getComponentsPatch());
            }
            check(drops.size() == 1 && drops.getFirst().getItem().is(Items.COBBLESTONE) && ItemScale.of(drops.getFirst().getItem()) == -1,
                    "the mined 1/2 cobblestone drops one 1/2 cobblestone into the world (" + drops.size() + " drops)");
            p.setGameMode(GameType.SPECTATOR);
        }));
        step(40, ItemCheck::clearProbes);
        step(5, () -> {
            List<ItemEntity> seen = mc.level.getEntitiesOfClass(ItemEntity.class, new AABB(0, TOP - 2, 0, 4, TOP + 3, 4));
            for (ItemEntity e : seen) {
                BlockPos at = e.blockPosition();
                GulliverBlocks.LOGGER.info("item check: mined drop on the client: {} scale {} at {} light block {} sky {} model {}",
                        net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(e.getItem().getItem()), ItemScale.of(e.getItem()), e.position(),
                        mc.level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, at), mc.level.getBrightness(net.minecraft.world.level.LightLayer.SKY, at),
                        //#if MC >= 1.21.2
                        e.getItem().get(DataComponents.ITEM_MODEL));
                        //#else
                        //$$ "(no item model component before 1.21.4)");
                        //#endif
            }
            check(seen.size() == 1 && ItemScale.of(seen.getFirst().getItem()) == -1, "the client sees the drop as 1/2 cobblestone");
            check(DROPS.containsKey(0.5F), "the mined drop is drawn at 1/2: " + DROPS.keySet());
            shot(mc, "mined");
        });
        step(2, () -> ScaledItems.enabled = false);
        step(10, () -> shot(mc, "mined_vanilla"));
        step(2, () -> ScaledItems.enabled = true);
        step(2, () -> server(server, p -> {
            p.setGameMode(GameType.SURVIVAL);
            hands(p, at(Items.WOODEN_PICKAXE, -1), ItemStack.EMPTY);
            LatticeWorld w = LatticeWorld.of((ServerLevel) p.level());
            for (int dx = 0; dx < 2; dx++) for (int dy = 0; dy < 2; dy++) for (int dz = 0; dz < 2; dz++) {
                net.minecraft.world.level.block.state.BlockState piece = dx + dy + dz == 3 ? Blocks.ANDESITE.defaultBlockState()
                        : Blocks.COBBLESTONE.defaultBlockState();
                String err = w.place(-1, 4 + dx, 2 * TOP + dy, 2 * CHIPPED_Z + dz, piece, true);
                if (err != null) check(false, "1/2 cobblestone " + dx + dy + dz + " placed: " + err);
            }
            look(p, 2.5D, TOP + 1.62D, CHIPPED_Z - 2.0D, 0.0F, 30.0F);
        }));
        step(40, () -> server(server, p -> {
            // One piece mined through the lattice (what a hit on the 1/2 block does), as in survival.
            boolean broke = Hands.destroy(p, LatticeWorld.of((ServerLevel) p.level()), new LatticeOctree.Cell(-1, 4, 2 * TOP + 1, 2 * CHIPPED_Z), true);
            check(broke, "a 1/2 piece mined off a cell of eight");
        }));
        step(40, () -> {
            logDrops(mc, server, "chipped", CHIPPED_Z);
            shot(mc, "chipped");
        });
        // The same drop drawn the vanilla way (what play-test 1 saw): a normal-size cube in a notch of 1/2 pieces.
        step(2, () -> ScaledItems.enabled = false);
        step(10, () -> shot(mc, "chipped_vanilla"));
        step(2, () -> ScaledItems.enabled = true);
    }

    /**
     * Gulliver's "proportional" held-item look (round 13, D467): what is drawn, all factors together, is the item at its
     * true size next to the body, in third person (checked first, the camera is there) and in first person: a 1/8
     * player's normal sword is 8 times a sword of its own size, its 1/8 sword looks like vanilla's; then at size 1 a
     * 1/8 block is an eighth. The player is 1/8 when this starts.
     */
    private static void proportionalStations(Minecraft mc, MinecraftServer server) {
        step(2, () -> gulliverHeldItems(true));
        for (int k : new int[] {0, -3}) {
            double size = ItemDrawLaw.size(k);
            step(2, () -> {
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                server(server, p -> hands(p, at(Items.IRON_SWORD, k), ItemStack.EMPTY));
            });
            step(30, ItemCheck::clearProbes);
            step(5, () -> {
                float drawn = ScaledItems.drawnSize(mc.player);
                float[] h = HELD.get(ItemDisplayContext.THIRD_PERSON_RIGHT_HAND);
                check(h != null && Math.abs(drawn * h[0] * h[1] - size) < 1.0e-3D * size,
                        "proportional, third person, size 1/8, sword of size " + size + ": body " + drawn + " x " + str(h) + " = the sword's own size");
                shot(mc, "prop_third_k" + k);
            });
            step(2, () -> mc.options.setCameraType(CameraType.FIRST_PERSON));
            step(30, ItemCheck::clearProbes);
            step(5, () -> {
                float[] h = HELD.get(ItemDisplayContext.FIRST_PERSON_RIGHT_HAND);
                check(h != null && Math.abs(h[0] * h[1] - size / 0.125D) < 1.0e-3D * size / 0.125D,
                        "proportional, first person, size 1/8, sword of size " + size + ": drawn at " + str(h) + ", want item / body = " + size / 0.125D);
                shot(mc, "prop_first_k" + k);
            });
        }
        step(2, () -> server(server, p -> {
            command(server, "basesize 1 " + p.getScoreboardName());
            hands(p, at(Items.COBBLESTONE, -3), at(Items.COBBLESTONE, 1));
        }));
        step(60, ItemCheck::clearProbes);
        step(5, () -> {
            checkHeld(ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, 0.125F, "proportional, first person, size 1, 1/8 block");
            checkHeld(ItemDisplayContext.FIRST_PERSON_LEFT_HAND, 2.0F, "proportional, first person, size 1, 2x block in the offhand");
            gulliverHeldItems(false);
        });
        step(10, ItemCheck::clearProbes);
        step(5, () -> checkHeld(ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, (float) Math.sqrt(0.125D), "back to classic, first person, size 1, 1/8 block"));
    }

    // ---- the fishing line (round 12, docs/status/R12-fishline.md) ------------------------------------------

    /** The last pose each display context's item model was submitted with (MixinSubmitNodeCollectionR12F). */
    private static final Map<ItemDisplayContext, Matrix4f> ITEM_POSE = new EnumMap<>(ItemDisplayContext.class);
    /** Where each display context's item was last anchored, before its model's transform (relative to the camera). */
    private static final Map<ItemDisplayContext, Vector3f> ANCHOR = new EnumMap<>(ItemDisplayContext.class);
    /** Where the fishing line starts and the angler's eye, relative to the camera, and the camera's rotation and field of view, as last drawn. */
    private static @Nullable Vector3d line, lineEye;
    private static final Quaternionf LINE_CAMERA = new Quaternionf();
    private static double lineFov = 70.0D;
    /** The side camera of the fishing pictures (x, y, z, yaw, pitch; MixinCameraItemCheckR12F), or null. */
    public static double @Nullable [] camera;

    /** An item model was submitted with this pose (MixinSubmitNodeCollectionR12F). */
    public static void itemPose(ItemDisplayContext context, org.joml.Matrix4fc pose) {
        ITEM_POSE.put(context, inWorld(pose));
    }

    /** A pose items are drawn with, along the world's axes: from 1.20.5 on it is; 1.20.1's has the camera's turn in it. */
    private static Matrix4f inWorld(org.joml.Matrix4fc pose) {
        //#if MC >= 1.20.5
        return new Matrix4f(pose);
        //#else
        //$$ return new Matrix4f().rotation(view()).mul(pose);
        //#endif
    }

    /** The camera's rotation, from its view (looking along -z) to the world. */
    private static Quaternionf view() {
        net.minecraft.client.Camera c = Minecraft.getInstance().gameRenderer.mainCamera();
        //#if MC >= 1.20.5
        return new Quaternionf(c.rotation());
        //#else
        //$$ // 1.20.1 turns its poses by the pitch and the yaw + 180 (GameRenderer.renderLevel); Camera.rotation looks along +z
        //$$ return new Quaternionf().rotationY((float) Math.toRadians(-(c.getYRot() + 180.0F))).rotateX((float) Math.toRadians(-c.getXRot()));
        //#endif
    }

    /** The fishing line drawn this frame starts here (world coordinates; MixinFishingHookRendererR12F). */
    public static void fishingLine(Vec3 start, Vec3 eye) {
        net.minecraft.client.Camera c = Minecraft.getInstance().gameRenderer.mainCamera();
        Vec3 at = c.position();
        line = new Vector3d(start.x - at.x, start.y - at.y, start.z - at.z);
        lineEye = new Vector3d(eye.x - at.x, eye.y - at.y, eye.z - at.z);
        LINE_CAMERA.set(view());
        //#if MC >= 26.1
        lineFov = c.getFov();
        //#else
        //$$ lineFov = Minecraft.getInstance().options.fov().get();
        //#endif
    }

    /** The tip of the cast fishing rod in its item model: the sprite's top right pixel (texels 14..15 x 1..2), mid depth. */
    private static final Vector3f ROD_TIP = new Vector3f(14.5F / 16.0F, 14.5F / 16.0F, 0.5F);
    /** The hands are drawn with this field of view (Camera.BASE_HUD_FOV). */
    private static final double HUD_FOV = 70.0D;
    /** Where the angler stands (feet), facing +z: its hooks land ahead on the platform. */
    private static final double FISH_X = -4.5D, FISH_Z = -6.5D;

    /** A fishing station: the angler's size, the rod's scale, Gulliver's held-item look. */
    private record Fishing(String name, String picture, double body, int rod, boolean proportional) {
        /** What the rod is drawn at relative to a normal rod in a normal hand: D285's law, or the true ratio (D467). */
        double look(boolean firstPerson) {
            double r = ItemDrawLaw.size(rod) / body, root = Math.sqrt(r);
            return proportional ? r : firstPerson ? Math.max(0.35D, Math.min(2.83D, root)) : root;
        }
    }

    private static void checkLook(Fishing f, boolean firstPerson, double k) {
        double want = f.look(firstPerson);
        check(Math.abs(k - want) <= 0.01D * want, String.format(java.util.Locale.ROOT, "fishing %s person, %s: the rod is drawn at %.3f of vanilla's, want %.3f",
                firstPerson ? "first" : "third", f.name(), k, want));
    }

    /** The vanilla station's numbers, which the others are measured against (null until it ran). */
    private static @Nullable Vector3d fishRefThird;
    private static double @Nullable [] fishRefFirst;
    private static float fishRefScaleThird, fishRefScaleFirst;

    /**
     * The fishing line starts at the tip of the rod as it is drawn (round 12, owner's play-test finding): for each
     * station the rod is cast (its hook is born at the rod's scale, D345), then the line's start is compared with the
     * drawn rod tip, in first person on the screen and in third person in the world (a side picture each). The rod tip
     * is the cast rod model's tip through the pose its quads are submitted with; the line's start is where the hook's
     * renderer starts it. The vanilla station (a normal rod in a normal hand) is the reference: vanilla's own line
     * starts a little off the tip, and a scaled rod's line may be off by as much, at the rod's size.
     */
    private static void fishingStations(Minecraft mc, MinecraftServer server) {
        List<Fishing> all = new ArrayList<>();
        all.add(new Fishing("size 1, normal rod (vanilla)", "fish_1_rod1", 1.0D, 0, false));
        all.add(new Fishing("size 1, 1/8 rod", "fish_1_rod8th", 1.0D, -3, false));
        all.add(new Fishing("size 1, 2x rod", "fish_1_rod2", 1.0D, 1, false));
        if (gulliver) {
            all.add(new Fishing("size 1/8, 1/8 rod, classic", "fish_8th_rod8th_classic", 0.125D, -3, false));
            all.add(new Fishing("size 1/8, normal rod, classic", "fish_8th_rod1_classic", 0.125D, 0, false));
            all.add(new Fishing("size 1/8, 1/8 rod, proportional", "fish_8th_rod8th_prop", 0.125D, -3, true));
            all.add(new Fishing("size 1/8, normal rod, proportional", "fish_8th_rod1_prop", 0.125D, 0, true));
        } else {
            step(2, () -> GulliverBlocks.LOGGER.info("item check: Gulliver is not on the run classpath, the size-1/8 fishing stations are skipped"));
        }
        step(2, () -> {
            hud(mc, true);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            server(server, p -> {
                p.setGameMode(GameType.CREATIVE);
                command(server, "fill -12 " + (TOP - 1) + " -12 4 " + (TOP - 1) + " 12 minecraft:smooth_stone");
            });
        });
        for (Fishing f : all) fishing(mc, server, f);
        step(2, () -> {
            camera = null;
            if (gulliver) gulliverHeldItems(false);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            server(server, p -> {
                if (p.fishing != null) p.fishing.discard();
                hands(p, ItemStack.EMPTY, ItemStack.EMPTY);
                if (gulliver) command(server, "basesize 1 " + p.getScoreboardName());
            });
        });
    }

    private static void fishing(Minecraft mc, MinecraftServer server, Fishing f) {
        step(2, () -> {
            camera = null;
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            hud(mc, true);
            if (gulliver) gulliverHeldItems(f.proportional());
            server(server, p -> {
                if (p.fishing != null) p.fishing.discard();
                // on the ground: a flying player's wider view (x 1.1) would move vanilla's first-person line start
                p.getAbilities().flying = false;
                p.onUpdateAbilities();
                if (gulliver) command(server, "basesize " + f.body() + " " + p.getScoreboardName());
                hands(p, at(Items.FISHING_ROD, f.rod()), ItemStack.EMPTY);
                look(p, FISH_X, TOP + p.getEyeHeight(), FISH_Z, 0.0F, 20.0F);
            });
        });
        // Gulliver's resize glides for half a second; then the cast
        step(40, () -> server(server, p -> {
            look(p, FISH_X, TOP + p.getEyeHeight(), FISH_Z, 0.0F, 20.0F);
            p.getMainHandItem().use(p.level(), p, net.minecraft.world.InteractionHand.MAIN_HAND);
        }));
        step(60, () -> server(server, p -> {
            check(p.fishing != null, "fishing, " + f.name() + ": the hook is out");
            look(p, FISH_X, TOP + p.getEyeHeight(), FISH_Z, 0.0F, 30.0F);
            GulliverBlocks.LOGGER.info("item check: fishing, {}: angler on the server at {} eye {} pose {}", f.name(), p.position(),
                    p.getEyeHeight(), p.getPose());
        }));
        step(10, () -> GulliverBlocks.LOGGER.info("item check: fishing, {}: angler on the client at {} eye {} pose {}", f.name(),
                mc.player.position(), mc.player.getEyeHeight(), mc.player.getPose()));
        step(10, ItemCheck::clearProbes);
        step(5, () -> {
            firstPersonLine(mc, f);
            hud(mc, true);
            shot(mc, f.picture() + "_first");
        });
        step(2, () -> {
            hud(mc, false);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            double s = f.body();
            camera = new double[] {FISH_X - 2.8D * s, TOP + 1.3D * s, FISH_Z + 1.8D * s, -90.0D, 8.0D};
        });
        step(20, ItemCheck::clearProbes);
        step(5, () -> {
            thirdPersonLine(f);
            shot(mc, f.picture() + "_side");
        });
    }

    /** Gulliver's held-item look, "classic" or "proportional" (its client config, by reflection). */
    private static void gulliverHeldItems(boolean proportional) {
        try {
            Class<?> type = Class.forName("gulliver.common.GulliverConfig");
            Object config = type.getField("INSTANCE").get(null);
            Object client = type.getField("client").get(config);
            client.getClass().getField("heldItemScaling").set(client, proportional ? "proportional" : "classic");
        } catch (ReflectiveOperationException | RuntimeException e) {
            check(false, "Gulliver's held-item look can't be switched: " + e);
        }
    }

    /** Third person: the line's start against the drawn rod tip, in the angler's frame (right, up, forward) and body units. */
    private static void thirdPersonLine(Fishing f) {
        Matrix4f pose = ITEM_POSE.get(ItemDisplayContext.THIRD_PERSON_RIGHT_HAND);
        Vector3d start = line;
        if (pose == null || start == null) {
            check(false, "fishing third person, " + f.name() + ": nothing drawn (rod " + (pose != null) + ", line " + (start != null) + ")");
            return;
        }
        Vector3f tip = pose.transformPosition(new Vector3f(ROD_TIP));
        // facing +z: right is -x
        Vector3d e = new Vector3d(-(start.x - tip.x), start.y - tip.y, start.z - tip.z).div(f.body());
        float scale = pose.getScale(new Vector3f()).x;
        boolean ref = fishRefThird == null;
        if (ref) {
            fishRefThird = new Vector3d(e);
            fishRefScaleThird = scale;
        }
        double k = scale / (fishRefScaleThird * f.body());
        checkLook(f, false, k);
        // Off the tip by vanilla's own miss at the rod's size, and by the drawn arm's idle sway: vanilla's arm swings
        // up to 0.05 radians about the shoulder while the line is placed from the arm at rest, which moves the tip by
        // up to 0.05 x its distance from the shoulder (about 0.6 of a body to the hand, 0.7 more per rod length k).
        double want = k * fishRefThird.length() + 0.05D * (1.0D + k);
        check(ref || e.length() <= want, String.format(java.util.Locale.ROOT,
                "fishing third person, %s: line start - rod tip = (right %.3f, up %.3f, forward %.3f), %.3f body units; rod drawn at %.3f of vanilla's%s",
                f.name(), e.x, e.y, e.z, e.length(), k, ref ? " (the reference)" : String.format(java.util.Locale.ROOT, ", want <= %.3f", want)));
        Vector3f anchor = ANCHOR.get(ItemDisplayContext.THIRD_PERSON_RIGHT_HAND);
        Vector3d eye = lineEye;
        if (anchor != null && eye != null) {
            GulliverBlocks.LOGGER.info("item check: fishing third person, {}: from the eye in body units (right, up, forward): hand {} rod tip {} line start {}",
                    f.name(), bodyFrame(new Vector3d(anchor).sub(eye), f.body()), bodyFrame(new Vector3d(tip).sub(eye), f.body()),
                    bodyFrame(new Vector3d(start).sub(eye), f.body()));
        }
    }

    /** A vector of the angler's (facing +z) in its frame: right, up, forward, divided by its size. */
    private static String bodyFrame(Vector3d v, double body) {
        return String.format(java.util.Locale.ROOT, "(%.3f, %.3f, %.3f)", -v.x / body, v.y / body, v.z / body);
    }

    /** First person: the line's start against the drawn rod tip on the screen, in pixels. */
    private static void firstPersonLine(Minecraft mc, Fishing f) {
        Matrix4f pose = ITEM_POSE.get(ItemDisplayContext.FIRST_PERSON_RIGHT_HAND);
        Vector3d start = line;
        if (pose == null || start == null) {
            check(false, "fishing first person, " + f.name() + ": nothing drawn (rod " + (pose != null) + ", line " + (start != null) + ")");
            return;
        }
        Vector3f tip = pose.transformPosition(new Vector3f(ROD_TIP));
        double w = mc.getWindow().getWidth(), h = mc.getWindow().getHeight();
        double[] t = screen(new Vector3d(tip), HUD_FOV, w / h), l = screen(start, lineFov, w / h);
        double[] d = {(l[0] - t[0]) * w / 2.0D, (l[1] - t[1]) * h / 2.0D};
        float scale = pose.getScale(new Vector3f()).x;
        boolean ref = fishRefFirst == null;
        if (ref) {
            fishRefFirst = d;
            fishRefScaleFirst = scale;
        }
        double k = scale / fishRefScaleFirst;
        checkLook(f, true, k);
        // Off the tip as vanilla's line is off its rod's tip, give or take 4 pixels of an 854 wide picture.
        double off = Math.hypot(d[0] - fishRefFirst[0], d[1] - fishRefFirst[1]), want = 4.0D * w / 854.0D;
        check(ref || off <= want, String.format(java.util.Locale.ROOT,
                "fishing first person, %s: line start - rod tip on the screen = (%.1f, %.1f) px of %dx%d (view %.1f degrees), %.1f px from vanilla's (%.1f, %.1f); rod drawn at %.3f of vanilla's%s",
                f.name(), d[0], d[1], (int) w, (int) h, lineFov, off, fishRefFirst[0], fishRefFirst[1], k,
                ref ? " (the reference)" : String.format(java.util.Locale.ROOT, ", want <= %.1f", want)));
    }

    /** Where a point relative to the camera is on the screen (-1..1 across and up) through a lens of this field of view. */
    private static double[] screen(Vector3d p, double fov, double aspect) {
        Vector3d v = new Vector3d(p).rotate(new Quaterniond(LINE_CAMERA).conjugate());
        double t = Math.tan(Math.toRadians(fov / 2.0D)), depth = Math.max(1.0e-6D, -v.z);
        return new double[] {v.x / (depth * t * aspect), v.y / (depth * t)};
    }

    // ---- the Lattice Wand's look (R6 wand, D360-D364) ----------------------------------------------------

    /** A wand loaded with 20 normal blocks of this block (null: empty), at this dial (null: unset), recharging or charged. */
    private static ItemStack wand(@Nullable String block, @Nullable Integer dial, boolean recharging, ServerPlayer p) {
        ItemStack stack = new ItemStack(gulliverblocks.init.GBItems.LATTICE_WAND);
        gulliverblocks.item.WandState s = gulliverblocks.item.WandState.EMPTY;
        if (block != null) s = s.withVolume(block, 20L * gulliverblocks.item.WandState.units(0));
        if (dial != null) s = s.withDial(dial);
        // bonded to the player with 5 of 16 charges: recharging (it regains 0.1 a second); unbonded and full: charged
        if (recharging) s = new gulliverblocks.item.WandState(s.block(), s.volume(), s.dial(), s.dialSet(),
                java.util.Optional.of(p.getUUID()), 0L, 5.0F);
        stack.set(gulliverblocks.init.GBComponents.WAND, s);
        return stack;
    }

    /**
     * Before 1.21.2 the wand's other models (its GUI shafts, the sparkle, the glow) are extra models the loader's client
     * start registers (D455): each must be loaded, and the GUI's and the recharging shaft must be the ones drawn.
     */
    private static void checkWandModels(ServerPlayer p) {
        //#if MC < 1.21.2
        //$$ net.minecraft.client.resources.model.BakedModel missing = Minecraft.getInstance().getModelManager().getMissingModel();
        //$$ for (net.minecraft.resources.ResourceLocation id : WandRendererClassic.MODELS) {
        //$$     net.minecraft.client.resources.model.BakedModel m = WandRendererClassic.models == null ? null : WandRendererClassic.models.apply(id);
        //$$     check(m != null && m != missing, "wand extra model " + id + ": " + (WandRendererClassic.models == null ? "no loader hook" : m == null ? "not loaded"
        //$$             : m == missing ? "the missing model" : "loaded"));
        //$$ }
        //$$ ItemStack full = wand(null, null, false, p), empty = wand(null, null, true, p);
        //$$ check(WandRendererClassic.shaft(full, ItemDisplayContext.GUI, missing) != missing, "wand in the GUI: its short shaft is drawn");
        //$$ check(WandRendererClassic.shaft(empty, ItemDisplayContext.GUI, missing) != missing, "recharging wand in the GUI: its short grey shaft is drawn");
        //$$ check(WandRendererClassic.shaft(empty, ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, missing) != missing, "recharging wand in the hand: its grey shaft is drawn");
        //#endif
    }

    private static void hud(Minecraft mc, boolean shown) {
        if (mc.gui.hud.isHidden() == shown) mc.gui.hud.toggle();
        mc.gui.toastManager().clear();
        mc.gui.hud.getChat().clearMessages(false);
    }

    private static void checkWand(ItemDisplayContext context, @Nullable String block, double steps, boolean charged) {
        net.minecraft.world.level.block.state.BlockState state = block == null ? null
                : net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(net.minecraft.resources.Identifier.parse(block)).defaultBlockState();
        String want = wand(state, WandLook.edge(steps), charged), got = WANDS.get(context);
        check(want.equals(got), "wand " + context.getSerializedName() + ": drawn " + got + ", want " + want);
    }

    /** Wall, item frame and drops of the wand station, out of the way of the other stations (z < 0). */
    private static final int WALL_Z = -6;

    /**
     * The Lattice Wand (D360-D364): first person with the loaded block at the holder's size and an empty wand (the
     * sparkle); a 1/8 and an 8x dial, the 8x one recharging; leaves and a flower (tinted and cross models) at 1/2 and
     * 2x; held by an armor stand (third person), dropped and in an item frame; the hotbar. The drawn block, edge and
     * tip state are probed.
     */
    private static void wandStations(Minecraft mc, MinecraftServer server) {
        // first person needs the HUD on (F1 hides the hand too); toasts and chat are cleared before each shot
        step(2, () -> {
            hud(mc, true);
            server(server, p -> {
                hands(p, wand("minecraft:grass_block", null, false, p), wand(null, null, false, p));
                look(p, 0.0D, TOP + 1.62D, 0.0D, 0.0F, 15.0F);
            });
        });
        step(40, ItemCheck::clearProbes);
        step(5, () -> {
            checkWand(ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, "minecraft:grass_block", 0.0D, true);
            checkWand(ItemDisplayContext.FIRST_PERSON_LEFT_HAND, null, 0.0D, true);
            hud(mc, true);
            shot(mc, "wand_held");
        });
        step(2, () -> server(server, p -> hands(p, wand("minecraft:stone_bricks", -3, false, p), wand("minecraft:oak_log", 3, true, p))));
        step(40, ItemCheck::clearProbes);
        step(5, () -> {
            checkWand(ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, "minecraft:stone_bricks", -3.0D, true);
            checkWand(ItemDisplayContext.FIRST_PERSON_LEFT_HAND, "minecraft:oak_log", 3.0D, false);
            hud(mc, true);
            shot(mc, "wand_held_dial");
        });
        step(2, () -> server(server, p -> hands(p, wand("minecraft:oak_leaves", -1, true, p), wand("minecraft:poppy", 1, false, p))));
        step(40, ItemCheck::clearProbes);
        step(5, () -> {
            checkWand(ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, "minecraft:oak_leaves", -1.0D, false);
            checkWand(ItemDisplayContext.FIRST_PERSON_LEFT_HAND, "minecraft:poppy", 1.0D, true);
            hud(mc, true);
            shot(mc, "wand_held_more");
        });
        // Third person (an armor stand seen from its side: held like a stick, pointing ahead), dropped and in an
        // item frame on a stone wall.
        step(2, () -> {
            hud(mc, false);
            server(server, p -> {
                ServerLevel w = (ServerLevel) p.level();
                for (int x = 2; x <= 6; x++) for (int y = TOP; y <= TOP + 2; y++) w.setBlock(new BlockPos(x, y, WALL_Z), Blocks.STONE_BRICKS.defaultBlockState(), 2);
                net.minecraft.world.entity.decoration.ItemFrame frame = new net.minecraft.world.entity.decoration.ItemFrame(w,
                        new BlockPos(4, TOP + 1, WALL_Z + 1), net.minecraft.core.Direction.SOUTH);
                frame.setItem(wand("minecraft:gold_block", null, false, p), false);
                w.addFreshEntity(frame);
                String[] dropped = {"minecraft:grass_block", null};
                for (int i = 0; i < dropped.length; i++) {
                    ItemEntity e = new ItemEntity(w, 2.9D + 1.2D * i, TOP + 0.01D, WALL_Z + 2.6D, wand(dropped[i], null, false, p), 0.0D, 0.0D, 0.0D);
                    e.setNeverPickUp();
                    e.setUnlimitedLifetime();
                    w.addFreshEntity(e);
                }
                net.minecraft.world.entity.decoration.ArmorStand stand = new net.minecraft.world.entity.decoration.ArmorStand(w,
                        5.7D, TOP, WALL_Z + 2.8D);
                stand.snapTo(5.7D, TOP, WALL_Z + 2.8D, -90.0F, 0.0F);
                stand.setYBodyRot(-90.0F);
                stand.setYHeadRot(-90.0F);
                stand.setShowArms(true);
                stand.setNoBasePlate(true);
                stand.setItemSlot(EquipmentSlot.MAINHAND, wand("minecraft:grass_block", null, false, p));
                stand.setItemSlot(EquipmentSlot.OFFHAND, wand(null, null, true, p));
                w.addFreshEntity(stand);
                hands(p, ItemStack.EMPTY, ItemStack.EMPTY);
                look(p, 4.5D, TOP + 1.62D, WALL_Z + 5.2D, 180.0F, 18.0F);
            });
        });
        step(60, ItemCheck::clearProbes);
        step(5, () -> {
            checkWand(ItemDisplayContext.FIXED, "minecraft:gold_block", 0.0D, true);
            checkWand(ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, "minecraft:grass_block", 0.0D, true);
            checkWand(ItemDisplayContext.THIRD_PERSON_LEFT_HAND, null, 0.0D, false);
            // two drops (grass, empty): whichever was drawn last is probed
            check(WANDS.containsKey(ItemDisplayContext.GROUND), "wand ground: drawn " + WANDS.get(ItemDisplayContext.GROUND));
            shot(mc, "wand_placed");
        });
        // The hotbar: empty, empty recharging, grass at the holder's size, 1/8 stone bricks, 8x oak log, poppy, glass.
        step(2, () -> {
            hud(mc, true);
            server(server, p -> {
                ServerLevel w = (ServerLevel) p.level();
                for (net.minecraft.world.entity.Entity e : w.getEntitiesOfClass(net.minecraft.world.entity.Entity.class,
                        new AABB(0, TOP - 2, WALL_Z - 1, 8, TOP + 4, WALL_Z + 4), e -> !(e instanceof ServerPlayer))) e.discard();
                for (int x = 2; x <= 6; x++) for (int y = TOP; y <= TOP + 2; y++) w.setBlock(new BlockPos(x, y, WALL_Z), Blocks.AIR.defaultBlockState(), 2);
                hands(p, wand("minecraft:grass_block", null, false, p), ItemStack.EMPTY);
                p.getInventory().setItem(1, wand(null, null, false, p));
                p.getInventory().setItem(2, wand(null, null, true, p));
                p.getInventory().setItem(3, wand("minecraft:stone_bricks", -3, false, p));
                p.getInventory().setItem(4, wand("minecraft:oak_log", 3, true, p));
                p.getInventory().setItem(5, wand("minecraft:poppy", null, false, p));
                p.getInventory().setItem(6, wand("minecraft:glass", null, false, p));
                look(p, 0.0D, TOP + 1.62D, 0.0D, 0.0F, 15.0F);
            });
        });
        step(40, () -> hud(mc, true));
        step(5, () -> {
            shot(mc, "wand_hud");
            server(server, ItemCheck::checkWandModels);
        });
        step(2, () -> server(server, p -> hands(p, ItemStack.EMPTY, ItemStack.EMPTY)));
    }

    /** The z of the world cell of eight 1/2 pieces one of which is mined (case B). */
    private static final int CHIPPED_Z = 5;

    /** Logs the item entities around a world cell, on the server and as the client sees them (with the light they are drawn in). */
    private static void logDrops(Minecraft mc, MinecraftServer server, String what, int z) {
        AABB box = new AABB(0, TOP - 2, z - 2, 5, TOP + 3, z + 3);
        server.execute(() -> {
            for (ItemEntity e : server.overworld().getEntitiesOfClass(ItemEntity.class, box)) {
                GulliverBlocks.LOGGER.info("item check: {} drop on the server: {} x{} scale {} at {}", what,
                        net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(e.getItem().getItem()), e.getItem().getCount(),
                        ItemScale.of(e.getItem()), e.position());
            }
        });
        for (ItemEntity e : mc.level.getEntitiesOfClass(ItemEntity.class, box)) {
            BlockPos at = e.blockPosition();
            GulliverBlocks.LOGGER.info("item check: {} drop on the client: {} scale {} at {} in {} light block {} sky {}", what,
                    net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(e.getItem().getItem()), ItemScale.of(e.getItem()), e.position(),
                    mc.level.getBlockState(at), mc.level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, at),
                    mc.level.getBrightness(net.minecraft.world.level.LightLayer.SKY, at));
        }
    }

    private static void checkHeld(ItemDisplayContext context, float want, String what) {
        float[] h = HELD.get(context);
        check(h != null && Math.abs(h[0] * h[1] - want) < 1.0e-4F, what + ": drawn at " + str(h) + ", want " + want);
    }

    private static String str(float @Nullable [] h) {
        return h == null ? "nothing" : h[0] + " x undo " + h[1];
    }

    private static void check(boolean ok, String what) {
        synchronized (CHECKS) {
            CHECKS.add(new String[] {ok ? "ok" : "FAIL", what});
        }
    }

    // ---- pictures ----------------------------------------------------------------

    private static void shot(Minecraft mc, String name) {
        Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> {
            try (image) {
                width = image.getWidth();
                height = image.getHeight();
                int[] px = new int[width * height];
                for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) px[y * width + x] = image.getPixel(x, y);
                IMAGES.put(name, px);
                File dir = new File(mc.gameDirectory, "screenshots");
                dir.mkdirs();
                image.writeToFile(new File(dir, "itemcheck_" + name + ".png"));
            } catch (Exception e) {
                check(false, "screenshot " + name + ": " + e);
            }
        });
    }

    private static boolean differs(int a, int b) {
        for (int shift = 0; shift < 24; shift += 8) if (Math.abs(((a >> shift) & 0xFF) - ((b >> shift) & 0xFF)) > 24) return true;
        return false;
    }

    /** Heights (pixels) of the separate things that differ between two pictures, left to right. */
    static List<Integer> blobHeights(int[] a, int[] b, int w, int h) {
        int[] top = new int[w], bottom = new int[w];
        for (int x = 0; x < w; x++) {
            top[x] = -1;
            for (int y = 0; y < h; y++) {
                if (!differs(a[y * w + x], b[y * w + x])) continue;
                if (top[x] < 0) top[x] = y;
                bottom[x] = y;
            }
        }
        List<Integer> out = new ArrayList<>();
        int x = 0;
        while (x < w) {
            if (top[x] < 0) {
                x++;
                continue;
            }
            int t = Integer.MAX_VALUE, b2 = -1, gap = 0, end = x;
            for (; x < w && gap <= 2; x++) {
                if (top[x] < 0) {
                    gap++;
                    continue;
                }
                gap = 0;
                end = x;
                t = Math.min(t, top[x]);
                b2 = Math.max(b2, bottom[x]);
            }
            x = end + 1;
            out.add(b2 - t + 1);
        }
        return out;
    }

    /** Part of a region (fractions of the picture) whose pixels differ between two pictures. */
    static double differentFraction(int[] a, int[] b, int w, int h, double x0, double y0, double x1, double y1) {
        int n = 0, d = 0;
        for (int y = (int) (y0 * h); y < (int) (y1 * h); y++) {
            for (int x = (int) (x0 * w); x < (int) (x1 * w); x++) {
                n++;
                if (differs(a[y * w + x], b[y * w + x])) d++;
            }
        }
        return n == 0 ? 0.0D : d / (double) n;
    }

    private static void finish(Minecraft mc) {
        if (!FISHING_ONLY && !PARTICLES_ONLY) pictures();
        boolean ok = true;
        for (String[] c : CHECKS) {
            GulliverBlocks.LOGGER.info("item check {}: {}", c[0], c[1]);
            ok &= c[0].equals("ok");
        }
        GulliverBlocks.LOGGER.info("LILLIPUT UNBOUND ITEM CHECK {}", ok ? "PASS" : "FAIL");
        mc.stop();
    }

    /** The checks on the drop and sword pictures of sections 1 and 3. */
    private static void pictures() {
        int[] empty = IMAGES.get("drops_empty"), drops = IMAGES.get("drops"), vanilla = IMAGES.get("drops_vanilla");
        if (empty == null || drops == null || vanilla == null) {
            check(false, "drop pictures missing");
        } else {
            List<Integer> scaled = blobHeights(empty, drops, width, height), plain = blobHeights(empty, vanilla, width, height);
            GulliverBlocks.LOGGER.info("item check: drop heights in pixels, scaled {} (k {}), vanilla {}", scaled, DROP_K, plain);
            boolean four = scaled.size() == DROP_K.length;
            check(four, "four drops in the picture: " + scaled);
            if (four) {
                // Picture order is right to left in world x: drop i is blob 3 - i.
                double ref = scaled.get(3 - 1);
                double[][] range = {{1.5D, 2.6D}, {1.0D, 1.0D}, {0.35D, 0.7D}, {0.04D, 0.25D}};
                for (int i = 0; i < 4; i++) {
                    if (i == 1) continue;
                    double r = scaled.get(3 - i) / ref;
                    check(r >= range[i][0] && r <= range[i][1], String.format(java.util.Locale.ROOT,
                            "drop k=%d is %.2f x the normal drop's height (want %.2f..%.2f)", DROP_K[i], r, range[i][0], range[i][1]));
                }
            }
            check(plain.size() == DROP_K.length && plain.stream().mapToInt(Integer::intValue).min().orElse(0)
                    >= 0.75D * plain.stream().mapToInt(Integer::intValue).max().orElse(1), "drawn the vanilla way all four drops look alike: " + plain);
        }
        int[] normal = IMAGES.get("sword_normal"), tiny = IMAGES.get("sword_tiny_at_tiny");
        if (gulliver) {
            if (normal == null || tiny == null) {
                check(false, "sword pictures missing");
            } else {
                // The hand and the sword (right half, above the hotbar): a 1/8 player's 1/8 sword looks like vanilla.
                double f = differentFraction(normal, tiny, width, height, 0.5D, 0.2D, 1.0D, 0.85D);
                check(f < 0.02D, String.format(java.util.Locale.ROOT, "1/8 sword at size 1/8 vs normal sword at size 1: %.2f%% of the hand region differs", 100 * f));
            }
        }
    }
}
