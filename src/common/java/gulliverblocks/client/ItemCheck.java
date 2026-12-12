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
 * client run ({@code -Dgulliver_blocks.itemcheck=true}, gradle -Pitemcheck,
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
 * Logs "GULLIVER BLOCKS ITEM CHECK PASS|FAIL" and quits. Kept in its own file
 * so it can be folded into the general player-scenario harness later.
 */
public final class ItemCheck {
    public static final boolean ENABLED = Boolean.getBoolean("gulliver_blocks.itemcheck");
    public static final String WORLD = "itemcheck";

    private ItemCheck() {}

    // ---- probes (render thread) -----------------------------------------------

    private static final Map<ItemDisplayContext, float[]> HELD = new EnumMap<>(ItemDisplayContext.class);
    private static final Map<Float, Float> DROPS = new TreeMap<>();
    private static final Set<Integer> BADGES = new TreeSet<>();

    /** An item render state was submitted with this scale and Gulliver undo (MixinItemStackRenderStateR5). */
    public static void submitted(ItemDisplayContext context, float scale, float undo) {
        HELD.put(context, new float[] {scale, undo});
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
    }

    // ---- world ---------------------------------------------------------------

    /** Creates the check's world when --quickPlaySingleplayer names it and it doesn't exist (MixinQuickPlayItemCheckR5). */
    public static boolean createWorld(Minecraft mc, @Nullable String id) {
        if (!WORLD.equals(id) || mc.getLevelSource().levelExists(id)) return false;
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
        step(40, () -> finish(mc));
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
        step(5, () -> shot(mc, "wand_hud"));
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
        boolean ok = true;
        for (String[] c : CHECKS) {
            GulliverBlocks.LOGGER.info("item check {}: {}", c[0], c[1]);
            ok &= c[0].equals("ok");
        }
        GulliverBlocks.LOGGER.info("GULLIVER BLOCKS ITEM CHECK {}", ok ? "PASS" : "FAIL");
        mc.stop();
    }
}
