//#if MC >= 26.1
package gulliverblocks.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.textures.GpuTexture;
import gulliverblocks.GulliverBlocks;
import gulliverblocks.api.ItemScale;
import gulliverblocks.init.GBComponents;
import gulliverblocks.init.GBItems;
import gulliverblocks.item.WandItem;
import gulliverblocks.item.WandState;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * The showcase video tour (docs/status/R9-showcase.md, {@code scripts/showcase.sh}): scenes of what Lilliput
 * Unbound does with Gulliver Unbound, built in a superflat grass world, filmed by a free camera along smooth paths
 * and recorded frame by frame. Enabled only with {@code -Dlilliput_unbound.showcase=true} (gradle {@code -Pshowcase})
 * in a singleplayer world named "showcase".
 *
 * Time in a scene is game time: client ticks plus the frame's partial tick. While a scene records, the server runs
 * slowed ({@code tick rate}, default 5 per second) and a frame is kept each time game time passes the next video
 * frame (30 per game second), so the video runs at game speed however slowly frames render and are saved. Frames go
 * as raw pixels straight into one ffmpeg process per scene; {@code scenes.tsv} lists the scene files with their
 * title cards for the script, which adds the cards and joins everything. Every scene is the mod and vanilla running
 * for real: the camera and the actor's keys are the only things scripted (the wheat scene speeds up the crops'
 * own random ticks, a time-lapse).
 */
public final class ShowcaseTour {
    public static final boolean ENABLED = Boolean.getBoolean("lilliput_unbound.showcase");
    static final String TAG = "LILLIPUT UNBOUND SHOWCASE";
    static final int FPS = 30;
    static final double STEP = 20.0D / FPS;
    static final int RATE = Integer.getInteger("lilliput_unbound.showcase.rate", 5);
    static final String FFMPEG = System.getProperty("lilliput_unbound.showcase.ffmpeg", "/opt/homebrew/bin/ffmpeg");
    static final List<String> ONLY = Arrays.stream(System.getProperty("lilliput_unbound.showcase.only", "").split(","))
            .map(String::trim).filter(s -> !s.isEmpty()).toList();
    /** Ground: the grass top is y 99 (the world LatticeGoldenImages makes for "showcase"), bodies stand at y 100. */
    static final int G = 100, CY = G * 8;

    /** The field of view of every shot (MixinCameraShowcase), 0: vanilla's. */
    public static float fov;

    public record Shot(double x, double y, double z, float yaw, float pitch, boolean rotationOnly) {}

    private static final List<Scene> SCENES = new ArrayList<>();
    private static final List<String> RESULTS = new ArrayList<>();
    private static int ticks, scene = -1, warm, recTicks, drainTicks, nextFrame, dups, pending;
    private static boolean recording, draining, finished, shotThisFrame;
    private static double frameV;
    private static @Nullable Recorder recorder;
    private static final List<Recorder> RECORDERS = new ArrayList<>();

    private ShowcaseTour() {}

    // ------------------------------------------------------------------ scenes

    private abstract static class Scene {
        final String id, title, sub;
        final int x0;
        int length = 200, warm = 100;
        double size = 1.0D;
        String mode = "spectator";
        Vec3 actor = Vec3.ZERO;
        float actorYaw;

        Scene(String id, int x0, String title, String sub) {
            this.id = id;
            this.x0 = x0;
            this.title = title;
            this.sub = sub;
        }

        Scene actor(String mode, double size, double x, double y, double z, float yaw) {
            this.mode = mode;
            this.size = size;
            this.actor = new Vec3(x, y, z);
            this.actorYaw = yaw;
            return this;
        }

        Scene length(int ticks) {
            length = ticks;
            return this;
        }

        boolean seen() {
            return !"spectator".equals(mode);
        }

        /** Server thread, warm-up tick 12: blocks. */
        void build(MinecraftServer server, ServerLevel world, B b) {}

        /** Server thread, warm-up tick 30: entities. */
        void spawn(MinecraftServer server, ServerLevel world, @Nullable ServerPlayer sp) {}

        /** Client thread, every recorded tick t. */
        void act(Minecraft mc, LocalPlayer p, MinecraftServer server, int t) {}

        /** The shot at game time t (ticks since the recording started, with the partial tick pt). */
        abstract Shot camera(Minecraft mc, LocalPlayer p, double t, float pt);

        /** What must be in view and unhidden at game time t (ShowcaseTour.check). */
        List<Subject> subjects(Minecraft mc, LocalPlayer p, double t, float pt) {
            return seen() ? List.of(body(p, pt)) : List.of();
        }
    }

    /** A thing a shot must show: a point, how far around it a hit still is the thing itself, the entity it is (never its own occluder). */
    record Subject(String name, Vec3 at, double radius, @Nullable Entity entity) {}

    static Subject sub(String name, double x, double y, double z, double radius) {
        return new Subject(name, new Vec3(x, y, z), radius, null);
    }

    static Subject body(Entity e, float pt) {
        return new Subject(e instanceof LocalPlayer ? "the player" : e.getType().toShortString(), at(e, pt).add(0.0D, e.getBbHeight() * 0.55D, 0.0D),
                Math.max(e.getBbWidth(), e.getBbHeight()) * 0.6D, e);
    }

    private static void scenes() {
        SCENES.add(new Scene("giant", 0, "A 1/8 player in a giant world", "With Gulliver Unbound you are 1/8 tall: grass is a jungle, a zombie is a boss") {
            @Override
            void build(MinecraftServer server, ServerLevel world, B b) {
                Random r = new Random(7);
                for (int x = -10; x <= 20; x++)
                    for (int z = -9; z <= 9; z++) {
                        if (z == 0 && x >= -3 && x <= 13) continue; // the lane the actor walks and the camera follows
                        if (x >= 10 && x <= 12 && Math.abs(z) <= 1) continue;
                        double v = r.nextDouble();
                        if (v < 0.42D) b.block(x, G, z, Blocks.SHORT_GRASS.defaultBlockState());
                        else if (v < 0.52D) {
                            b.block(x, G, z, Blocks.TALL_GRASS.defaultBlockState().setValue(DoublePlantBlock.HALF, DoubleBlockHalf.LOWER));
                            b.block(x, G + 1, z, Blocks.TALL_GRASS.defaultBlockState().setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER));
                        } else if (v < 0.58D) b.block(x, G, z, FLOWERS[r.nextInt(FLOWERS.length)].defaultBlockState());
                    }
                command(server, "place feature minecraft:oak 21 100 -6");
                command(server, "place feature minecraft:oak 24 100 5");
                command(server, "place feature minecraft:birch 17 100 9");
            }

            @Override
            void spawn(MinecraftServer server, ServerLevel world, @Nullable ServerPlayer sp) {
                Mob z = (Mob) mob(world, EntityTypes.ZOMBIE, 11.5D, G, 0.5D, 90.0F, false);
                if (z != null) z.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET)); // no burning in the sun
            }

            @Override
            void act(Minecraft mc, LocalPlayer p, MinecraftServer server, int t) {
                p.setYRot(-90.0F);
                p.yRotO = -90.0F;
                p.setXRot(0.0F);
                p.xRotO = 0.0F;
                mc.options.keyUp.setDown(t < length - 15);
            }

            @Override
            List<Subject> subjects(Minecraft mc, LocalPlayer p, double t, float pt) {
                return t < 150 ? List.of(body(p, pt)) : List.of(body(p, pt), sub("the zombie", 11.5D, G + 0.95D, 0.5D, 0.6D));
            }

            @Override
            Shot camera(Minecraft mc, LocalPlayer p, double t, float pt) {
                Vec3 at = at(p, pt);
                double u = ease(u(t, 120, 205));
                Vec3 pos = lerp(at.add(-0.62D, 0.13D, 0.12D), at.add(-2.3D, 1.0D, 0.42D), u);
                Vec3 to = lerp(at.add(1.5D, 0.11D, 0.0D), lerp(at.add(0.0D, 0.15D, 0.0D), new Vec3(11.5D, G + 1.5D, 0.5D), 0.5D), u);
                return look(pos, to);
            }
        }.actor("survival", 0.125D, 1.5D, G, 0.5D, -90.0F).length(220));

        SCENES.add(new Scene("harvest", 64, "Break a normal block whole", "A 1/8 player breaks it whole, and it drops as a normal dirt item") {
            int broke = -1;

            @Override
            void build(MinecraftServer server, ServerLevel world, B b) {
                Random r = new Random(11);
                for (int x = x0 - 4; x <= x0 + 10; x++)
                    for (int z = -5; z <= 5; z++) {
                        if (z == 0 || (x == x0 + 4 && Math.abs(z) <= 1) || (z == 1 && x >= x0 + 2 && x <= x0 + 5)) continue;
                        if (r.nextDouble() < 0.4D) b.block(x, G, z, Blocks.SHORT_GRASS.defaultBlockState());
                    }
                b.block(x0 + 4, G, 0, Blocks.DIRT.defaultBlockState());
            }

            @Override
            void act(Minecraft mc, LocalPlayer p, MinecraftServer server, int t) {
                boolean gone = mc.level != null && mc.level.getBlockState(new BlockPos(x0 + 4, G, 0)).isAir();
                if (gone && broke < 0) {
                    broke = t;
                    server.execute(() -> {
                        for (Entity e : server.overworld().getEntities((Entity) null, new AABB(x0 + 2, G - 1, -2, x0 + 7, G + 2, 3), e -> true))
                            if (e instanceof net.minecraft.world.entity.item.ItemEntity ie)
                                GulliverBlocks.LOGGER.info("showcase harvest: drop {} item scale {} (actor size {})", ie.getItem(), ItemScale.of(ie.getItem()),
                                        gulliverblocks.api.Bodies.size(p));
                    });
                }
                if (broke < 0) {
                    face(p, new Vec3(x0 + 4.0D, G + 0.12D, 0.5D));
                    if (t == 4) KeyMapping.click(mc.options.keyAttack.getDefaultKey());
                    boolean hold = t >= 4 && t < 180;
                    mc.options.keyAttack.setDown(hold);
                    LatticePlayerScenario.holdingAttack = hold;
                } else {
                    if (t == broke + 20 && mc.level != null)
                        for (Entity e : mc.level.getEntities((Entity) null, new AABB(x0 + 2, G - 1, -2, x0 + 7, G + 2, 3), e -> e != p))
                            GulliverBlocks.LOGGER.info("showcase harvest (client): {} at {} box {} x {}{}", e.getType().toShortString(), e.position(),
                                    e.getBbWidth(), e.getBbHeight(), e instanceof net.minecraft.world.entity.item.ItemEntity ie
                                            ? " item " + ie.getItem() + " scale " + ItemScale.of(ie.getItem()) : "");
                    mc.options.keyAttack.setDown(false);
                    LatticePlayerScenario.holdingAttack = false;
                    Entity item = mc.level == null ? null : mc.level.getEntities((Entity) null, new AABB(x0 + 2, G - 1, -2, x0 + 7, G + 2, 3),
                            e -> e instanceof net.minecraft.world.entity.item.ItemEntity).stream().findFirst().orElse(null);
                    if (item != null) {
                        Vec3 d = item.position().subtract(p.position());
                        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
                        p.setYRot(yaw);
                        p.yRotO = yaw;
                    }
                    p.setXRot(15.0F);
                    p.xRotO = 15.0F;
                    mc.options.keyUp.setDown(item != null && t >= broke + 8);
                }
            }

            @Override
            List<Subject> subjects(Minecraft mc, LocalPlayer p, double t, float pt) {
                return broke < 0 ? List.of(body(p, pt), sub("the dirt block", x0 + 4.5D, G + 0.5D, 0.5D, 0.75D)) : List.of(body(p, pt));
            }

            @Override
            Shot camera(Minecraft mc, LocalPlayer p, double t, float pt) {
                Vec3 pos = lerp(new Vec3(x0 + 3.3D, G + 0.33D, 1.28D), new Vec3(x0 + 3.85D, G + 0.3D, 1.1D), ease(u(t, 0, 220)));
                Vec3 face = new Vec3(x0 + 3.95D, G + 0.2D, 0.5D), me = at(p, pt).add(0.15D, 0.1D, 0.0D);
                Vec3 to = broke < 0 ? lerp(me, face, 0.5D) : lerp(lerp(me, face, 0.5D), me, ease(u(t, broke, broke + 30)));
                return look(pos, to);
            }
        }.actor("survival", 0.125D, 64 + 3.70D, G, 0.5D, -90.0F).length(220));

        SCENES.add(new Scene("furnace", 128, "A 1/8 furnace smelts", "Every block works at every scale, as real vanilla") {
            int bx() {
                return 8 * (x0 + 2);
            }

            @Override
            void build(MinecraftServer server, ServerLevel world, B b) {
                int bx = bx();
                b.cells(bx - 2, CY, 0, bx + 7, CY, 7, Blocks.COBBLESTONE.defaultBlockState());
                b.cell(bx + 1, CY + 1, 2, Blocks.CRAFTING_TABLE.defaultBlockState());
                b.cell(bx + 1, CY + 2, 2, Blocks.LANTERN.defaultBlockState());
                BlockState furnace = Blocks.FURNACE.defaultBlockState().setValue(AbstractFurnaceBlock.FACING, Direction.SOUTH);
                b.cell(bx + 2, CY + 1, 2, furnace);
                b.cell(bx + 3, CY + 1, 2, furnace);
                b.cell(bx + 4, CY + 1, 2, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.SOUTH));
                b.cell(bx - 1, CY + 1, 1, Blocks.OAK_LOG.defaultBlockState());
                b.cell(bx - 1, CY + 2, 1, Blocks.OAK_LOG.defaultBlockState());
                fuel(b, bx + 2, Items.RAW_IRON);
                fuel(b, bx + 3, Items.SAND);
            }

            void fuel(B b, int x, net.minecraft.world.item.Item input) {
                LatticeWorld.At a = b.at(x, CY + 1, 2);
                if (a != null && a.level().getBlockEntity(a.pos()) instanceof AbstractFurnaceBlockEntity f) {
                    f.setItem(0, ItemScale.with(new ItemStack(input, 32), -3));
                    f.setItem(1, ItemScale.with(new ItemStack(Items.COAL, 8), -3));
                } else GulliverBlocks.LOGGER.warn("showcase: no 1/8 furnace at cell {} (at {})", x, a);
            }

            @Override
            void act(Minecraft mc, LocalPlayer p, MinecraftServer server, int t) {
                face(p, new Vec3((bx() + 2.5D) / 8.0D, G + 0.19D, 2.5D / 8.0D));
            }

            @Override
            List<Subject> subjects(Minecraft mc, LocalPlayer p, double t, float pt) {
                return List.of(body(p, pt), sub("the furnaces", (bx() + 3.0D) / 8.0D, G + 0.19D, 2.9D / 8.0D, 0.16D));
            }

            @Override
            Shot camera(Minecraft mc, LocalPlayer p, double t, float pt) {
                Vec3 c = new Vec3((bx() + 2.5D) / 8.0D, G + 0.2D, 2.6D / 8.0D);
                double a = Math.toRadians(lerpD(38.0D, -38.0D, ease(u(t, 0, length))));
                double r = lerpD(0.82D, 0.62D, ease(u(t, 0, length)));
                Vec3 pos = c.add(Math.sin(a) * r, lerpD(0.24D, 0.14D, ease(u(t, 0, length))), Math.cos(a) * r);
                return look(pos, c.add(0.0D, -0.03D, 0.0D));
            }
        }.actor("survival", 0.125D, 128 + 2 + 6.4D / 8.0D, G + 0.125D, 3.6D / 8.0D, 120.0F).length(170));

        SCENES.add(new Scene("wheat", 192, "1/8 wheat grows", "On 1/8 farmland by 1/8 water (time-lapse)") {
            final List<LatticeWorld.At> crops = new ArrayList<>();
            boolean meal;

            @Override
            void build(MinecraftServer server, ServerLevel world, B b) {
                int fx = 8 * (x0 + 1);
                BlockState farmland = Blocks.FARMLAND.defaultBlockState().setValue(FarmlandBlock.MOISTURE, 7);
                Random r = new Random(3);
                for (int x = fx; x < fx + 24; x++)
                    for (int z = -12; z < 12; z++) {
                        boolean water = z == -9 || z == -1 || z == 7;
                        b.cell(x, CY, z, water ? Blocks.WATER.defaultBlockState() : farmland);
                        if (!water) b.cell(x, CY + 1, z, Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, r.nextInt(2)));
                    }
                crops.clear();
                for (int x = fx; x < fx + 24; x++)
                    for (int z = -12; z < 12; z++) {
                        LatticeWorld.At a = b.at(x, CY + 1, z);
                        if (a != null && a.state().is(Blocks.WHEAT)) crops.add(a);
                    }
                // normal wheat beside the field, for scale
                for (int z = -1; z <= 1; z++) {
                    b.block(x0 + 5, G - 1, z, farmland);
                    b.block(x0 + 5, G, z, Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7));
                }
                b.block(x0 + 6, G - 1, 0, Blocks.WATER.defaultBlockState());
                GulliverBlocks.LOGGER.info("showcase wheat: {} 1/8 crops", crops.size());
            }

            @Override
            void act(Minecraft mc, LocalPlayer p, MinecraftServer server, int t) {
                face(p, new Vec3(x0 + 2.4D, G + 0.1D, 0.0D));
                server.execute(() -> {
                    int grown = 0;
                    for (LatticeWorld.At a : crops) {
                        BlockState s = a.level().getBlockState(a.pos());
                        if (!s.is(Blocks.WHEAT)) continue;
                        grown += s.getValue(CropBlock.AGE);
                        if (t < 10) continue;
                        // the crops' own random ticks, about 40 times as often as vanilla's default speed
                        if (!meal && a.level().getRandom().nextFloat() < 0.35F) s.randomTick(a.level(), a.pos(), a.level().getRandom());
                        else if (meal && a.level().getRandom().nextFloat() < 0.06F) ((CropBlock) Blocks.WHEAT).growCrops(a.level(), a.pos(), s);
                    }
                    if (t == 70 && !crops.isEmpty() && grown < crops.size() * 2) {
                        meal = true;
                        GulliverBlocks.LOGGER.warn("showcase wheat: random ticks grew little (mean age {}), bone meal instead", grown / (double) crops.size());
                    }
                });
            }

            @Override
            List<Subject> subjects(Minecraft mc, LocalPlayer p, double t, float pt) {
                return List.of(sub("the field", x0 + 2.4D, G + 0.3D, -0.2D, 1.3D), body(p, pt));
            }

            @Override
            Shot camera(Minecraft mc, LocalPlayer p, double t, float pt) {
                Vec3 pos = lerp(new Vec3(x0 + 2.7D, G + 0.85D, -2.85D), new Vec3(x0 + 2.55D, G + 0.55D, -2.25D), ease(u(t, 0, length)));
                return look(pos, new Vec3(x0 + 2.4D, G + 0.08D, -0.1D));
            }
        }.actor("survival", 0.125D, 192 + 2.25D, G, -1.6D, 0.0F).length(170));

        SCENES.add(new Scene("village", 256, "A 1/8 village", "Tiny houses, tiny villagers and their tiny iron golem") {
            @Override
            void build(MinecraftServer server, ServerLevel world, B b) {
                int bx = 8 * x0;
                house(b, bx, 0, Blocks.OAK_PLANKS, Blocks.DARK_OAK_PLANKS);
                house(b, bx + 10, -3, Blocks.BIRCH_PLANKS, Blocks.BRICKS);
                house(b, bx + 20, 0, Blocks.OAK_PLANKS, Blocks.SPRUCE_PLANKS);
                house(b, bx + 30, -4, Blocks.SPRUCE_PLANKS, Blocks.DARK_OAK_PLANKS);
                BlockState path = Blocks.DIRT_PATH.defaultBlockState();
                b.cells(bx - 3, CY, 9, bx + 38, CY, 10, path);
                for (int[] d : new int[][]{{bx + 3, 7}, {bx + 13, 4}, {bx + 23, 7}, {bx + 33, 3}})
                    b.cells(d[0], CY, d[1] + 1, d[0], CY, 8, path);
                // the well
                BlockState cobble = Blocks.COBBLESTONE.defaultBlockState();
                b.cells(bx + 14, CY, 12, bx + 17, CY + 1, 15, cobble);
                b.cells(bx + 15, CY, 13, bx + 16, CY, 14, Blocks.WATER.defaultBlockState());
                b.cells(bx + 15, CY + 1, 13, bx + 16, CY + 1, 14, Blocks.AIR.defaultBlockState());
                tree(b, bx - 7, 13);
                tree(b, bx + 27, 15);
                tree(b, bx + 40, -2);
                Random r = new Random(5);
                for (int i = 0; i < 40; i++) {
                    int x = bx - 4 + r.nextInt(46), z = 11 + r.nextInt(10);
                    if (x >= bx + 13 && x <= bx + 18 && z <= 16) continue;
                    b.cell(x, CY, z, (r.nextBoolean() ? Blocks.SHORT_GRASS : FLOWERS[r.nextInt(FLOWERS.length)]).defaultBlockState());
                }
            }

            @Override
            void spawn(MinecraftServer server, ServerLevel world, @Nullable ServerPlayer sp) {
                double bx = x0;
                for (int i = 0; i < 4; i++) mob(world, EntityTypes.VILLAGER, bx + 1.2D + i * 0.7D, G, 1.2D, i * 70.0F, true, "gbs8");
                mob(world, EntityTypes.IRON_GOLEM, bx + 2.9D, G, 1.25D, 0.0F, true, "gbs8");
            }

            @Override
            void act(Minecraft mc, LocalPlayer p, MinecraftServer server, int t) {
                face(p, new Vec3(x0 + 2.0D, G + 0.2D, 0.9D));
            }

            @Override
            List<Subject> subjects(Minecraft mc, LocalPlayer p, double t, float pt) {
                return t < 200 ? List.of(sub("the village", x0 + 2.2D, G + 0.45D, 0.6D, 1.2D))
                        : List.of(sub("the village", x0 + 2.2D, G + 0.45D, 0.6D, 1.2D), body(p, pt));
            }

            @Override
            Shot camera(Minecraft mc, LocalPlayer p, double t, float pt) {
                Vec3 pos = path(t, new double[]{0, x0 - 0.7D, G + 0.24D, 2.25D}, new double[]{130, x0 + 2.0D, G + 0.36D, 2.15D},
                        new double[]{length, x0 + 3.6D, G + 2.0D, 4.7D});
                Vec3 to = lerp(new Vec3(x0 + 1.6D, G + 0.25D, 0.85D), new Vec3(x0 + 3.9D, G + 0.85D, 0.3D), ease(u(t, 110, length - 10)));
                return look(pos, to);
            }
        }.actor("survival", 1.0D, 256 + 5.7D, G, 0.7D, 90.0F).length(260));

        // A source's reach counts in its own scale (D427): the 1/8 lever stands on the stone's edge, right beside the door
        SCENES.add(new Scene("lever", 320, "Redstone across scales", "A 1/8 lever right beside a normal door opens it") {
            Vec3 lever() {
                return new Vec3(x0 + 2 + 7.5D / 8.0D, G + 1 + 0.06D, 3.5D / 8.0D);
            }

            @Override
            void build(MinecraftServer server, ServerLevel world, B b) {
                b.block(x0 + 2, G, 0, Blocks.STONE.defaultBlockState());
                BlockState bricks = Blocks.STONE_BRICKS.defaultBlockState();
                for (int z = -2; z <= 2; z++)
                    for (int y = G; y <= G + 2; y++) if (z != 0 || y == G + 2) b.block(x0 + 3, y, z, bricks);
                BlockState door = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.EAST);
                b.block(x0 + 3, G, 0, door.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
                b.block(x0 + 3, G + 1, 0, door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
                b.cell(8 * (x0 + 2) + 7, 8 * (G + 1), 3, Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR));
            }

            @Override
            void act(Minecraft mc, LocalPlayer p, MinecraftServer server, int t) {
                face(p, lever());
                if (t == 40) KeyMapping.click(mc.options.keyUse.getDefaultKey());
                if (t == 75) server.execute(() -> {
                    ServerLevel world = server.overworld();
                    if (world.getBlockState(new BlockPos(x0 + 3, G, 0)).getValue(DoorBlock.OPEN)) return;
                    LatticeWorld.At a = LatticeWorld.of(world).at(new Cell(-3, 8 * (x0 + 2) + 7, 8 * (G + 1), 3));
                    GulliverBlocks.LOGGER.warn("showcase lever: the actor's use didn't pull it (lever {}), pulling it on the server", a);
                    if (a != null && a.state().is(Blocks.LEVER)) ((LeverBlock) Blocks.LEVER).pull(a.state(), a.level(), a.pos(), null);
                });
            }

            @Override
            List<Subject> subjects(Minecraft mc, LocalPlayer p, double t, float pt) {
                return t < 110 ? List.of(sub("the lever", lever().x, lever().y, lever().z, 0.09D), body(p, pt))
                        : List.of(sub("the lever", lever().x, lever().y, lever().z, 0.09D), sub("the door", x0 + 3.2D, G + 1.2D, 0.5D, 0.6D));
            }

            @Override
            Shot camera(Minecraft mc, LocalPlayer p, double t, float pt) {
                double u = ease(u(t, 55, 160));
                Vec3 pos = lerp(new Vec3(x0 + 2.42D, G + 1.27D, 1.08D), new Vec3(x0 + 0.35D, G + 1.6D, 1.55D), u);
                Vec3 to = lerp(new Vec3(x0 + 2.8D, G + 1.08D, 0.42D), new Vec3(x0 + 2.9D, G + 0.95D, 0.35D), u);
                return look(pos, to);
            }
        }.actor("survival", 0.125D, 320 + 2.5D, G + 1, 3.5D / 8.0D, -90.0F).length(170));

        SCENES.add(new Scene("dust", 384, "Dust steps across scales", "Normal dust climbs onto 1/8 dust and lights a 1/8 lamp") {
            @Override
            void build(MinecraftServer server, ServerLevel world, B b) {
                b.block(x0, G, 0, Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR).setValue(LeverBlock.FACING, Direction.EAST));
                b.block(x0 + 1, G, 0, Blocks.REDSTONE_WIRE.defaultBlockState());
                b.block(x0 + 2, G, 0, Blocks.REDSTONE_WIRE.defaultBlockState());
                b.block(x0 + 3, G, 0, Blocks.STONE.defaultBlockState());
                int cx = 8 * (x0 + 3), cy = 8 * (G + 1);
                for (int x = 0; x <= 5; x++) b.cell(cx + x, cy, 3, Blocks.REDSTONE_WIRE.defaultBlockState());
                b.cell(cx + 6, cy, 3, Blocks.REDSTONE_LAMP.defaultBlockState());
            }

            @Override
            void act(Minecraft mc, LocalPlayer p, MinecraftServer server, int t) {
                if (t == 45) server.execute(() -> {
                    ServerLevel world = server.overworld();
                    BlockPos at = new BlockPos(x0, G, 0);
                    BlockState s = world.getBlockState(at);
                    if (s.is(Blocks.LEVER)) ((LeverBlock) Blocks.LEVER).pull(s, world, at, null);
                });
            }

            @Override
            List<Subject> subjects(Minecraft mc, LocalPlayer p, double t, float pt) {
                List<Subject> l = new ArrayList<>();
                if (t < 80) l.add(sub("the lever", x0 + 0.5D, G + 0.15D, 0.5D, 0.3D));
                if (t < 80) l.add(sub("the dust", x0 + 1.5D, G + 0.05D, 0.5D, 0.35D));
                l.add(sub("the 1/8 dust", x0 + 3 + 3.0D / 8.0D, G + 1.02D, 3.5D / 8.0D, 0.2D));
                l.add(sub("the 1/8 lamp", x0 + 3 + 6.5D / 8.0D, G + 1.06D, 3.5D / 8.0D, 0.1D));
                return l;
            }

            @Override
            Shot camera(Minecraft mc, LocalPlayer p, double t, float pt) {
                double u = ease(u(t, 70, length - 10));
                Vec3 pos = lerp(new Vec3(x0 + 1.3D, G + 1.75D, 3.3D), new Vec3(x0 + 3.4D, G + 1.5D, 1.25D), u);
                Vec3 to = lerp(new Vec3(x0 + 1.7D, G + 0.3D, 0.4D), new Vec3(x0 + 3.45D, G + 1.03D, 0.43D), u);
                return look(pos, to);
            }
        }.length(170));

        SCENES.add(new Scene("plate", 448, "Pressure plates by weight", "A normal player is heavy enough for a 1/8 plate") {
            int stopped = -1;

            @Override
            void build(MinecraftServer server, ServerLevel world, B b) {
                int bx = 8 * x0;
                b.cells(bx, CY, -8, bx + 39, CY, 15, Blocks.SMOOTH_STONE.defaultBlockState());
                b.cell(bx + 20, CY + 1, 4, Blocks.STONE_PRESSURE_PLATE.defaultBlockState());
                for (int z = 5; z <= 10; z++) b.cell(bx + 20, CY + 1, z, Blocks.REDSTONE_WIRE.defaultBlockState());
                b.cell(bx + 20, CY + 1, 11, Blocks.REDSTONE_LAMP.defaultBlockState());
                for (int z = 3; z >= -2; z--) b.cell(bx + 21, CY + 1, z, z == 3 ? Blocks.REDSTONE_WIRE.defaultBlockState() : Blocks.AIR.defaultBlockState());
            }

            @Override
            void act(Minecraft mc, LocalPlayer p, MinecraftServer server, int t) {
                p.setYRot(-90.0F);
                p.yRotO = -90.0F;
                p.setXRot(20.0F);
                p.xRotO = 20.0F;
                boolean on = p.getX() >= x0 + 20.5D / 8.0D;
                if (on && stopped < 0 && t >= 30) stopped = t;
                boolean walk = t >= 30 && stopped < 0;
                boolean off = t >= 150 && t < 158;
                mc.options.keyShift.setDown(walk);
                mc.options.keyUp.setDown(walk);
                mc.options.keyDown.setDown(off);
            }

            @Override
            List<Subject> subjects(Minecraft mc, LocalPlayer p, double t, float pt) {
                double px = x0 + 20.5D / 8.0D;
                return t < 50 || t >= 185
                        ? List.of(sub("the plate", px, G + 0.14D, 4.5D / 8.0D, 0.12D), sub("the lamp", px, G + 0.19D, 11.5D / 8.0D, 0.1D), body(p, pt))
                        : List.of(sub("the lamp", px, G + 0.19D, 11.5D / 8.0D, 0.1D), body(p, pt));
            }

            @Override
            Shot camera(Minecraft mc, LocalPlayer p, double t, float pt) {
                Vec3 pos = lerp(new Vec3(x0 + 3.7D, G + 1.25D, 4.4D), new Vec3(x0 + 3.3D, G + 1.05D, 3.7D), ease(u(t, 0, length)));
                return look(pos, new Vec3(x0 + 2.4D, G + 0.65D, 0.85D));
            }
        }.actor("survival", 1.0D, 448 + 0.6D, G + 0.125D, 4.5D / 8.0D, -90.0F).length(220));

        SCENES.add(new Scene("water", 512, "1/8 water flows", "Down a 1/8 cascade into a 1/8 pond, as water does") {
            @Override
            void build(MinecraftServer server, ServerLevel world, B b) {
                BlockState stone = Blocks.STONE.defaultBlockState();
                int c0 = 8 * (x0 + 1);
                // the back wall behind the sources
                for (int z = 1; z <= 6; z++)
                    for (int y = CY; y <= 8 * (G + 1) + 1; y++) b.cell(c0 - 1, y, z, stone);
                // the cascade: a 1/8 channel stepping down one cell every five, walls two cells high
                for (int c = 0; c < 40; c++) {
                    int h = 8 * (G + 1) - c / 5;
                    for (int z = 0; z < 8; z++)
                        for (int y = CY; y < Math.min(h, 8 * (G + 1)); y++) b.cell(c0 + c, y, z, stone);
                    for (int y = h; y <= h + 1; y++) {
                        b.cell(c0 + c, y, 1, stone);
                        b.cell(c0 + c, y, 6, stone);
                    }
                }
                // the tiny pond at the bottom
                for (int c = 40; c < 56; c++)
                    for (int z = -4; z <= 11; z++) {
                        boolean rim = c == 55 || z == -4 || z == 11 || (c == 40 && (z < 2 || z > 5));
                        if (rim) for (int y = CY; y <= CY + 1; y++) b.cell(c0 + c, y, z, stone);
                    }
            }

            double front = 2.0D, frontS = 2.0D, frontO = 2.0D;

            /** The floor-level cell of channel column c (the pond from c 40). */
            int floor(int c) {
                return c >= 40 ? CY : 8 * (G + 1) - c / 5;
            }

            @Override
            void act(Minecraft mc, LocalPlayer p, MinecraftServer server, int t) {
                // the water's front as the client has it: the farthest column with water at its floor
                for (int c = (int) front; c < 56; c++) {
                    LatticeTargeting.Where w = LatticeTargeting.where(new Cell(-3, 8 * (x0 + 1) + c, floor(c), 3));
                    if (w == null || w.state().getFluidState().isEmpty()) break;
                    front = c;
                }
                frontO = frontS;
                frontS += (Math.max(2.0D, front - 3.0D) - frontS) * 0.06D;
                if (t == 0) server.execute(() -> {
                    LatticeWorld w = LatticeWorld.of(server.overworld());
                    for (int z = 2; z <= 5; z++) w.place(-3, 8 * (x0 + 1), 8 * (G + 1), z, Blocks.WATER.defaultBlockState(), false);
                });
            }

            @Override
            List<Subject> subjects(Minecraft mc, LocalPlayer p, double t, float pt) {
                return List.of(new Subject("the water", water(Mth.lerp(pt, frontO, frontS)), 0.3D, null));
            }

            /** The water surface at channel column c (fractional), where the camera looks. */
            Vec3 water(double c) {
                int ci = Mth.clamp((int) Math.floor(c), 0, 55);
                return new Vec3(x0 + 1 + (c + 0.5D) / 8.0D, (floor(ci) + 0.9D) / 8.0D, 3.5D / 8.0D);
            }

            @Override
            Shot camera(Minecraft mc, LocalPlayer p, double t, float pt) {
                Vec3 to = water(Mth.lerp(pt, frontO, frontS));
                Vec3 pos = to.add(-0.5D, 1.15D, 1.35D);
                return look(pos, to);
            }
        }.length(340));

        SCENES.add(new Scene("wand", 576, "The Lattice Wand", "Holds blocks as volume, places them at 1/8, 1 and 2x, and resizes you with Gulliver") {
            @Override
            void spawn(MinecraftServer server, ServerLevel world, @Nullable ServerPlayer sp) {
                if (sp == null) return;
                ItemStack wand = new ItemStack(GBItems.LATTICE_WAND);
                wand.set(GBComponents.WAND, WandState.EMPTY.withVolume("minecraft:bricks", 64L * WandState.units(0)).withDial(-3));
                sp.setItemInHand(InteractionHand.MAIN_HAND, wand);
            }

            void dial(MinecraftServer server, int k) {
                server.execute(() -> {
                    ServerPlayer sp = player(server);
                    if (sp == null) return;
                    ItemStack st = sp.getMainHandItem();
                    if (st.is(GBItems.LATTICE_WAND)) st.set(GBComponents.WAND, WandItem.state(st).withDial(k));
                });
            }

            @Override
            void act(Minecraft mc, LocalPlayer p, MinecraftServer server, int t) {
                if (t < 72) {
                    double z = 0.12D + 0.76D * u(t, 20, 70);
                    face(p, new Vec3(x0 + 2.06D, G, z));
                    mc.options.keyUse.setDown(t >= 20 && t < 70);
                } else if (t < 100) {
                    mc.options.keyUse.setDown(false);
                    if (t == 74) dial(server, 0);
                    face(p, new Vec3(x0 + 2.5D, G, 1.6D));
                    if (t == 84) KeyMapping.click(mc.options.keyUse.getDefaultKey());
                } else if (t < 130) {
                    if (t == 100) dial(server, 1);
                    face(p, new Vec3(x0 + 3.5D, G, -1.3D));
                    if (t == 110) KeyMapping.click(mc.options.keyUse.getDefaultKey());
                } else {
                    if (t == 130) dial(server, -3);
                    face(p, new Vec3(x0 + 3.0D, G + 0.5D, 0.5D));
                    mc.options.keyShift.setDown(t >= 140 && t < 152);
                    if (t == 144) KeyMapping.click(mc.options.keyUse.getDefaultKey());
                }
            }

            @Override
            List<Subject> subjects(Minecraft mc, LocalPlayer p, double t, float pt) {
                if (t < 84) return List.of(body(p, pt), sub("the 1/8 bricks", x0 + 2.06D, G + 0.06D, 0.5D, 0.5D));
                if (t < 110) return List.of(body(p, pt), sub("the normal bricks", x0 + 2.5D, G + 0.5D, 1.5D, 0.9D));
                if (t < 145) return List.of(body(p, pt), sub("the 2x bricks", x0 + 3.0D, G + 1.0D, -1.0D, 1.75D));
                return List.of(body(p, pt));
            }

            @Override
            Shot camera(Minecraft mc, LocalPlayer p, double t, float pt) {
                Vec3 pos = path(t, new double[]{0, x0 - 1.4D, G + 1.9D, 3.3D}, new double[]{150, x0 - 1.0D, G + 1.8D, 2.9D},
                        new double[]{200, x0 - 0.4D, G + 1.0D, 2.2D}, new double[]{length, x0 + 0.1D, G + 0.4D, 1.7D});
                Vec3 to = lerp(new Vec3(x0 + 1.9D, G + 0.7D, 0.1D), at(p, pt).add(0.15D, 0.12D, 0.0D), ease(u(t, 150, length - 20)));
                return look(pos, to);
            }
        }.actor("survival", 1.0D, 576 + 0.5D, G, 0.5D, -90.0F).length(240));

        SCENES.add(new Scene("boat", 640, "Boats at scale", "A 1/8 player steers a 1/8 boat on 1/8 water") {
            int boatId = -1;

            @Override
            void build(MinecraftServer server, ServerLevel world, B b) {
                int x1 = 8 * (x0 + 1), x2 = 8 * (x0 + 15) - 1;
                BlockState stone = Blocks.STONE.defaultBlockState(), water = Blocks.WATER.defaultBlockState();
                Random r = new Random(9);
                for (int x = x1; x <= x2; x++)
                    for (int z = -24; z <= 23; z++) {
                        boolean rim = x == x1 || x == x2 || z == -24 || z == 23;
                        b.cell(x, CY, z, rim ? stone : water);
                        if (rim) b.cell(x, CY + 1, z, stone);
                        else if (Math.abs(z) > 5 && r.nextDouble() < 0.015D) b.cell(x, CY + 1, z, Blocks.LILY_PAD.defaultBlockState());
                    }
            }

            @Override
            void spawn(MinecraftServer server, ServerLevel world, @Nullable ServerPlayer sp) {
                Entity boat = mob(world, EntityTypes.OAK_BOAT, x0 + 2.5D, G + 0.125D, 0.0D, -90.0F, false, gulliverblocks.matter.Exporter.HOME + -3);
                if (boat == null || sp == null) return;
                boatId = boat.getId();
                sp.teleportTo(x0 + 2.5D, G + 0.125D, 0.0D);
            }

            @Override
            void act(Minecraft mc, LocalPlayer p, MinecraftServer server, int t) {
                if (t == 0 && p.getVehicle() == null) server.execute(() -> {
                    ServerPlayer sp = player(server);
                    Entity b = server.overworld().getEntity(boatId);
                    if (sp != null && b != null) sp.startRiding(b, true, true);
                });
                boolean go = t > 6 && t < length - 10;
                mc.options.keyUp.setDown(go);
                mc.options.keyLeft.setDown(go && t >= 75 && t < 125);
                mc.options.keyRight.setDown(go && t >= 160 && t < 190);
            }

            @Override
            List<Subject> subjects(Minecraft mc, LocalPlayer p, double t, float pt) {
                return List.of(body(p.getVehicle() != null ? p.getVehicle() : p, pt));
            }

            @Override
            Shot camera(Minecraft mc, LocalPlayer p, double t, float pt) {
                Entity v = p.getVehicle() != null ? p.getVehicle() : p;
                Vec3 at = at(v, pt);
                double yaw = Math.toRadians(v.getViewYRot(pt));
                Vec3 f = new Vec3(-Math.sin(yaw), 0.0D, Math.cos(yaw)), side = new Vec3(Math.cos(yaw), 0.0D, Math.sin(yaw));
                Vec3 pos = at.add(f.scale(-0.85D)).add(side.scale(0.5D)).add(0.0D, 0.33D, 0.0D);
                return look(pos, at.add(f.scale(0.7D)).add(0.0D, 0.06D, 0.0D));
            }
        }.actor("creative", 0.125D, 640 + 2.5D, G + 0.2D, 0.0D, -90.0F).length(240));

        SCENES.add(new Scene("skeleton", 704, "Mobs carry gear of their size", "A 1/8 skeleton shoots 1/8 arrows") {
            @Nullable Mob skeleton;
            @Nullable LivingEntity golem;
            boolean manual;

            @Override
            void spawn(MinecraftServer server, ServerLevel world, @Nullable ServerPlayer sp) {
                skeleton = (Mob) mob(world, EntityTypes.SKELETON, x0 + 1.5D, G, 0.5D, -90.0F, true, "gbs8");
                if (skeleton != null) {
                    skeleton.setItemSlot(EquipmentSlot.MAINHAND, ItemScale.with(new ItemStack(Items.BOW), -3));
                    skeleton.setItemSlot(EquipmentSlot.HEAD, ItemScale.with(new ItemStack(Items.LEATHER_HELMET), -3));
                    if (skeleton instanceof net.minecraft.world.entity.monster.skeleton.AbstractSkeleton s) s.reassessWeaponGoal();
                }
                golem = (LivingEntity) mob(world, EntityTypes.IRON_GOLEM, x0 + 3.1D, G, 0.5D, 90.0F, false, "gbs8");
                if (golem != null) golem.setPermanentlyInvulnerable(true);
            }

            @Override
            void act(Minecraft mc, LocalPlayer p, MinecraftServer server, int t) {
                server.execute(() -> {
                    Mob s = skeleton;
                    LivingEntity g = golem;
                    if (s == null || g == null || !s.isAlive()) return;
                    if (s.getTarget() != g) s.setTarget(g);
                    if (t == 90 && !manual) {
                        AABB box = new AABB(x0, G - 1, -3, x0 + 6, G + 3, 4);
                        int arrows = server.overworld().getEntities((Entity) null, box, e -> e.getType() == EntityTypes.ARROW).size();
                        if (arrows == 0) {
                            manual = true;
                            GulliverBlocks.LOGGER.warn("showcase skeleton: no arrow by its own aim in 90 ticks, shooting on the server");
                        }
                    }
                    if (manual && t % 25 == 0 && s instanceof net.minecraft.world.entity.monster.RangedAttackMob ranged) ranged.performRangedAttack(g, 1.0F);
                });
            }

            @Override
            List<Subject> subjects(Minecraft mc, LocalPlayer p, double t, float pt) {
                return List.of(sub("the skeleton", x0 + 1.5D, G + 0.15D, 0.5D, 0.35D), sub("the golem", x0 + 3.1D, G + 0.17D, 0.5D, 0.35D));
            }

            @Override
            Shot camera(Minecraft mc, LocalPlayer p, double t, float pt) {
                Vec3 pos = lerp(new Vec3(x0 + 2.3D, G + 0.38D, 1.8D), new Vec3(x0 + 2.3D, G + 0.27D, 1.52D), ease(u(t, 0, length)));
                return look(pos, new Vec3(x0 + 2.3D, G + 0.13D, 0.5D));
            }
        }.length(220));

        SCENES.add(new Scene("loot", 768, "Scaled loot", "1/8 animals drop 1/8 items, a normal cow normal ones") {
            @Override
            void spawn(MinecraftServer server, ServerLevel world, @Nullable ServerPlayer sp) {
                mob(world, EntityTypes.COW, x0 + 1.55D, G, 0.45D, 30.0F, false, "gbs8", "gbl1");
                mob(world, EntityTypes.SHEEP, x0 + 2.05D, G, 0.75D, -20.0F, false, "gbs8", "gbl2");
                mob(world, EntityTypes.CHICKEN, x0 + 2.45D, G, 0.35D, 60.0F, false, "gbs8", "gbl3");
                mob(world, EntityTypes.COW, x0 + 3.7D, G, -0.7D, 110.0F, false, "gbl4");
            }

            @Override
            void act(Minecraft mc, LocalPlayer p, MinecraftServer server, int t) {
                int which = t == 35 ? 1 : t == 65 ? 2 : t == 95 ? 3 : t == 130 ? 4 : 0;
                if (which > 0) server.execute(() -> command(server, "kill @e[tag=gbl" + which + "]"));
            }

            @Override
            List<Subject> subjects(Minecraft mc, LocalPlayer p, double t, float pt) {
                return List.of(sub("the 1/8 animals", x0 + 2.0D, G + 0.08D, 0.5D, 0.45D), sub("the normal cow", x0 + 3.7D, G + 0.7D, -0.7D, 0.8D));
            }

            @Override
            Shot camera(Minecraft mc, LocalPlayer p, double t, float pt) {
                Vec3 pos = lerp(new Vec3(x0 + 1.7D, G + 0.55D, 1.95D), new Vec3(x0 + 2.0D, G + 0.38D, 1.45D), ease(u(t, 0, length)));
                return look(pos, new Vec3(x0 + 2.5D, G + 0.2D, 0.1D));
            }
        }.length(200));
    }

    private static final Block[] FLOWERS = {Blocks.POPPY, Blocks.DANDELION, Blocks.CORNFLOWER, Blocks.AZURE_BLUET, Blocks.OXEYE_DAISY};

    /** A 7 x 7 cell 1/8 house at (x, z) cells, its door facing south, a stepped roof. */
    private static void house(B b, int x, int z, Block walls, Block roof) {
        BlockState log = Blocks.OAK_LOG.defaultBlockState(), wall = walls.defaultBlockState(), glass = Blocks.GLASS.defaultBlockState();
        b.cells(x, CY, z, x + 6, CY, z + 6, Blocks.COBBLESTONE.defaultBlockState());
        for (int y = CY + 1; y <= CY + 4; y++)
            for (int i = 0; i <= 6; i++)
                for (int j = 0; j <= 6; j++) {
                    boolean edge = i == 0 || i == 6 || j == 0 || j == 6;
                    if (!edge) continue;
                    boolean corner = (i == 0 || i == 6) && (j == 0 || j == 6);
                    boolean window = !corner && (y == CY + 2 || y == CY + 3) && (i == 3 || j == 3) && !(j == 6 && i == 3);
                    boolean door = j == 6 && i == 3 && y <= CY + 2;
                    if (door) continue;
                    b.cell(x + i, y, z + j, corner ? log : window ? glass : wall);
                }
        BlockState d = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH);
        b.cell(x + 3, CY + 1, z + 6, d.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        b.cell(x + 3, CY + 2, z + 6, d.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        b.cell(x + 3, CY + 1, z + 3, Blocks.CRAFTING_TABLE.defaultBlockState());
        BlockState r = roof.defaultBlockState();
        for (int s = 0; s <= 4; s++) b.cells(x - 1 + s, CY + 5 + s, z - 1 + s, x + 7 - s, CY + 5 + s, z + 7 - s, r);
    }

    /** The plains' own grass and flowers off a scene's ground (the world has decoration), before the scene is built. */
    private static void clearPlants(ServerLevel world, int x0) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int x = x0 - 12; x <= x0 + 26; x++)
            for (int z = -14; z <= 14; z++)
                for (int y = G; y <= G + 1; y++) {
                    BlockState st = world.getBlockState(m.set(x, y, z));
                    if (!st.isAir() && st.canBeReplaced()) world.setBlock(m, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
    }

    /** A 1/8 oak: four logs, a leafy crown. */
    private static void tree(B b, int x, int z) {
        BlockState leaves = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        b.cells(x - 2, CY + 3, z - 2, x + 2, CY + 4, z + 2, leaves);
        b.cells(x - 1, CY + 5, z - 1, x + 1, CY + 5, z + 1, leaves);
        b.cell(x, CY + 6, z, leaves);
        for (int y = CY; y <= CY + 4; y++) b.cell(x, y, z, Blocks.OAK_LOG.defaultBlockState());
    }

    /** Placing on the server thread: world blocks (k 0) and 1/8 cells. */
    private static final class B {
        final LatticeWorld w;
        int errors;

        B(LatticeWorld w) {
            this.w = w;
        }

        void block(int x, int y, int z, BlockState s) {
            put(0, x, y, z, s);
        }

        void cell(int x, int y, int z, BlockState s) {
            put(-3, x, y, z, s);
        }

        void cells(int x0, int y0, int z0, int x1, int y1, int z1, BlockState s) {
            for (int x = x0; x <= x1; x++)
                for (int y = y0; y <= y1; y++)
                    for (int z = z0; z <= z1; z++) cell(x, y, z, s);
        }

        void put(int k, int x, int y, int z, BlockState s) {
            String err = s.isAir() ? w.remove(k, x, y, z) : w.place(k, x, y, z, s, true);
            if (err != null && errors++ < 12) GulliverBlocks.LOGGER.info("showcase place {} at {}: {},{},{}: {}", s, k, x, y, z, err);
        }

        LatticeWorld.@Nullable At at(int x, int y, int z) {
            return w.at(new Cell(-3, x, y, z));
        }
    }

    private static @Nullable Entity mob(ServerLevel world, EntityType<?> type, double x, double y, double z, float yaw, boolean ai, String... tags) {
        Entity e = type.create(world, EntitySpawnReason.COMMAND);
        if (e == null) return null;
        e.snapTo(x, y, z, yaw, 0.0F);
        if (e instanceof LivingEntity l) {
            l.setYHeadRot(yaw);
            l.setYBodyRot(yaw);
        }
        if (e instanceof Mob m) {
            m.setNoAi(!ai);
            m.setPersistenceRequired();
        }
        e.addTag("gbshow");
        for (String t : tags) e.addTag(t);
        world.addFreshEntity(e);
        return e;
    }

    // ------------------------------------------------------------------ sound (owner, 2026-12-11)

    private static final StringBuilder SOUNDS = new StringBuilder();
    private static @Nullable Shot lastShot;

    /**
     * Every sound the client starts while a scene records (a SoundEventListener: called with the resolved sound file,
     * before the engine skips it for the run's zero master volume): when, which file, volume, pitch, where, how far it
     * carries, and where the camera (the listener) is. scripts/showcase.sh mixes the soundtrack from these.
     */
    private static void onSound(net.minecraft.client.resources.sounds.SoundInstance inst, float range) {
        Shot cam = lastShot;
        if (!recording || cam == null) return;
        net.minecraft.client.resources.sounds.Sound snd = inst.getSound();
        if (snd == null || inst.getSource() == net.minecraft.sounds.SoundSource.MUSIC || inst.getSource() == net.minecraft.sounds.SoundSource.UI) return;
        net.minecraft.resources.Identifier file = snd.getPath();
        SOUNDS.append(String.format(Locale.ROOT, "%.4f\t%s/%s\t%.4f\t%.4f\t%.3f\t%.3f\t%.3f\t%.2f\t%b\t%s\t%.3f\t%.3f\t%.3f\t%.2f\n",
                recTicks / 20.0D, file.getNamespace(), file.getPath(), inst.getVolume(), inst.getPitch(), inst.getX(), inst.getY(), inst.getZ(), range,
                inst.isRelative(), inst.getAttenuation(), cam.x(), cam.y(), cam.z(), cam.yaw()));
    }

    // ------------------------------------------------------------------ the camera check (owner, 2026-12-11)

    /**
     * Per recorded frame: the camera is in no block (world or lattice, plants included), it went through none since the
     * last frame, and every subject of the scene is inside the frame and not hidden behind a block or another body.
     */
    static final class Check {
        int frames, inside, crossed;
        @Nullable String firstInside, firstCrossed;
        @Nullable Vec3 last;
        final java.util.Map<String, int[]> hidden = new java.util.LinkedHashMap<>(), outside = new java.util.LinkedHashMap<>();
        final java.util.Map<String, String> firstHidden = new java.util.LinkedHashMap<>();

        boolean ok() {
            return inside == 0 && crossed == 0 && hidden.isEmpty() && outside.isEmpty();
        }

        @Override
        public String toString() {
            StringBuilder b = new StringBuilder(frames + " frames, camera in a block " + inside + (firstInside == null ? "" : " (first " + firstInside + ")")
                    + ", through a block " + crossed + (firstCrossed == null ? "" : " (first " + firstCrossed + ")"));
            hidden.forEach((k, n) -> b.append(", ").append(k).append(" hidden ").append(n[0]).append(" (first ").append(firstHidden.get(k)).append(")"));
            outside.forEach((k, n) -> b.append(", ").append(k).append(" out of frame ").append(n[0]));
            return b.toString();
        }
    }

    private static Check CHECK = new Check();
    private static int checkFailures;

    private static void check(Minecraft mc, Scene sc, Shot s, double v, float pt) {
        Check c = CHECK;
        c.frames++;
        Vec3 cam = new Vec3(s.x(), s.y(), s.z());
        String in = solidAt(mc, cam);
        if (in != null) {
            c.inside++;
            if (c.firstInside == null) c.firstInside = String.format(Locale.ROOT, "t %.1f: %s", v, in);
        }
        if (c.last != null && c.last.distanceToSqr(cam) > 1.0E-8D) {
            String through = blocked(mc, c.last, cam, cam, 0.0D);
            if (through != null) {
                c.crossed++;
                if (c.firstCrossed == null) c.firstCrossed = String.format(Locale.ROOT, "t %.1f: %s", v, through);
            }
        }
        c.last = cam;
        double half = Math.toDegrees(Math.atan(Math.tan(Math.toRadians(fov / 2.0F)) * 16.0D / 9.0D));
        for (Subject sub : sc.subjects(mc, mc.player, v, pt)) {
            Shot to = look(cam, sub.at());
            double dyaw = Mth.wrapDegrees(to.yaw() - s.yaw()), dpitch = to.pitch() - s.pitch();
            if (Math.abs(dyaw) > half - 3.0D || Math.abs(dpitch) > fov / 2.0F - 2.0F) c.outside.computeIfAbsent(sub.name(), k -> new int[1])[0]++;
            String by = blocked(mc, cam, sub.at(), sub.at(), sub.radius());
            if (by == null) by = bodyBetween(mc, cam, sub);
            Entity e = sub.entity();
            if (e != null) {
                AABB bb = e.getBoundingBox().move(at(e, pt).subtract(e.position())).deflate(e.getBbWidth() * 0.1D, e.getBbHeight() * 0.05D, e.getBbWidth() * 0.1D);
                boolean out = false;
                for (int i = 0; i < 8; i++) {
                    Vec3 corner = new Vec3((i & 1) == 0 ? bb.minX : bb.maxX, (i & 2) == 0 ? bb.minY : bb.maxY, (i & 4) == 0 ? bb.minZ : bb.maxZ);
                    Shot tc = look(cam, corner);
                    if (Math.abs(Mth.wrapDegrees(tc.yaw() - s.yaw())) > half - 1.0D || Math.abs(tc.pitch() - s.pitch()) > fov / 2.0F - 1.0F) out = true;
                    if (by == null) {
                        String hit = blocked(mc, cam, corner, corner, 0.02D);
                        if (hit != null) by = "a corner behind " + hit;
                    }
                }
                if (out) c.outside.computeIfAbsent(sub.name() + " (whole body)", k -> new int[1])[0]++;
            }
            if (by != null) {
                c.hidden.computeIfAbsent(sub.name(), k -> new int[1])[0]++;
                c.firstHidden.putIfAbsent(sub.name(), String.format(Locale.ROOT, "t %.1f: %s", v, by));
            }
        }
    }

    /** The block (world or lattice) whose outline holds the point, or null. */
    private static @Nullable String solidAt(Minecraft mc, Vec3 p) {
        if (mc.level == null) return null;
        BlockPos bp = BlockPos.containing(p);
        BlockState st = mc.level.getBlockState(bp);
        if (!st.isAir() && !gulliverblocks.block.LatticeMarkerBlock.is(st) && holds(st.getShape(mc.level, bp), p.subtract(bp.getX(), bp.getY(), bp.getZ())))
            return st + " at " + bp.toShortString();
        for (ClientLatticeLevel l : ClientLattices.levels()) {
            LatticeTransform t = l.transform();
            Vec3 lp = new Vec3(t.toLevelX(p.x), t.toLevelY(p.y), t.toLevelZ(p.z));
            BlockPos lb = BlockPos.containing(lp);
            BlockState ls = l.getBlockState(lb);
            if (ls.isAir() || gulliverblocks.block.LatticeMarkerBlock.is(ls)) continue;
            if (holds(ls.getShape(l, lb), lp.subtract(lb.getX(), lb.getY(), lb.getZ()))) return ls + " (lattice " + t.lattice() + ")";
        }
        return null;
    }

    private static boolean holds(net.minecraft.world.phys.shapes.VoxelShape shape, Vec3 local) {
        for (AABB box : shape.toAabbs()) if (box.contains(local)) return true;
        return false;
    }

    /** The first block (world or lattice) on the way from a to b that is farther than r from the target, or null. */
    private static @Nullable String blocked(Minecraft mc, Vec3 a, Vec3 b, Vec3 target, double r) {
        if (mc.level == null) return null;
        String best = null;
        double bestD = a.distanceTo(b) + 1.0D;
        net.minecraft.world.phys.BlockHitResult h = mc.level.clip(new net.minecraft.world.level.ClipContext(a, b,
                net.minecraft.world.level.ClipContext.Block.OUTLINE, net.minecraft.world.level.ClipContext.Fluid.NONE,
                net.minecraft.world.phys.shapes.CollisionContext.empty()));
        if (h.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK && !gulliverblocks.block.LatticeMarkerBlock.is(mc.level.getBlockState(h.getBlockPos()))
                && h.getLocation().distanceTo(target) > r) {
            bestD = h.getLocation().distanceTo(a);
            best = mc.level.getBlockState(h.getBlockPos()) + " at " + h.getBlockPos().toShortString();
        }
        for (ClientLatticeLevel l : ClientLattices.levels()) {
            LatticeTransform t = l.transform();
            Vec3 la = new Vec3(t.toLevelX(a.x), t.toLevelY(a.y), t.toLevelZ(a.z)), lb = new Vec3(t.toLevelX(b.x), t.toLevelY(b.y), t.toLevelZ(b.z));
            net.minecraft.world.phys.BlockHitResult lh = l.clip(new net.minecraft.world.level.ClipContext(la, lb,
                    net.minecraft.world.level.ClipContext.Block.OUTLINE, net.minecraft.world.level.ClipContext.Fluid.NONE,
                    net.minecraft.world.phys.shapes.CollisionContext.empty()));
            if (lh.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK || gulliverblocks.block.LatticeMarkerBlock.is(l.getBlockState(lh.getBlockPos()))) continue;
            Vec3 hl = lh.getLocation();
            Vec3 w = new Vec3(t.toWorldX(hl.x), t.toWorldY(hl.y), t.toWorldZ(hl.z));
            if (w.distanceTo(target) <= r || w.distanceTo(a) >= bestD) continue;
            bestD = w.distanceTo(a);
            best = l.getBlockState(lh.getBlockPos()) + " (lattice " + t.lattice() + ")";
        }
        return best;
    }

    /** A body (not the subject, not an invisible camera holder) between the camera and the subject, or null. */
    private static @Nullable String bodyBetween(Minecraft mc, Vec3 cam, Subject sub) {
        if (mc.level == null) return null;
        AABB span = new AABB(cam, sub.at()).inflate(1.0D);
        boolean actorShown = mc.player != null && !mc.player.isSpectator() && !mc.options.getCameraType().isFirstPerson();
        for (Entity e : mc.level.getEntities((Entity) null, span, e -> e != sub.entity()
                && !(e instanceof net.minecraft.world.entity.projectile.Projectile) && !(e instanceof net.minecraft.world.entity.item.ItemEntity))) {
            if (e == mc.player && !actorShown) continue;
            if (e == mc.player.getVehicle() && sub.entity() == mc.player) continue;
            if (sub.entity() != null && sub.entity().getPassengers().contains(e)) continue;
            java.util.Optional<Vec3> hit = e.getBoundingBox().clip(cam, sub.at());
            if (hit.isPresent() && hit.get().distanceTo(sub.at()) > sub.radius()) return e.getType().toShortString();
        }
        return null;
    }

    // ------------------------------------------------------------------ camera helpers

    static Shot look(Vec3 from, Vec3 to) {
        Vec3 d = to.subtract(from);
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)));
        return new Shot(from.x, from.y, from.z, yaw, pitch, false);
    }

    static void face(LocalPlayer p, Vec3 target) {
        Shot s = look(p.getEyePosition(), target);
        p.setYRot(s.yaw());
        p.setXRot(s.pitch());
        p.yRotO = s.yaw();
        p.xRotO = s.pitch();
    }

    static Vec3 at(Entity e, float pt) {
        return new Vec3(Mth.lerp(pt, e.xo, e.getX()), Mth.lerp(pt, e.yo, e.getY()), Mth.lerp(pt, e.zo, e.getZ()));
    }

    static double u(double t, double a, double b) {
        return Mth.clamp((t - a) / (b - a), 0.0D, 1.0D);
    }

    /** Smootherstep: starts and ends at rest. */
    static double ease(double u) {
        return u * u * u * (u * (u * 6.0D - 15.0D) + 10.0D);
    }

    static double lerpD(double a, double b, double u) {
        return a + (b - a) * u;
    }

    static Vec3 lerp(Vec3 a, Vec3 b, double u) {
        return a.add(b.subtract(a).scale(u));
    }

    /** A Catmull-Rom spline through keys {t, x, y, z}, eased from the first key's time to the last's. */
    static Vec3 path(double t, double[]... keys) {
        double t0 = keys[0][0], t1 = keys[keys.length - 1][0];
        double te = t0 + (t1 - t0) * ease(u(t, t0, t1));
        int i = 0;
        while (i < keys.length - 2 && te > keys[i + 1][0]) i++;
        double[] p0 = keys[Math.max(i - 1, 0)], p1 = keys[i], p2 = keys[i + 1], p3 = keys[Math.min(i + 2, keys.length - 1)];
        double s = Mth.clamp((te - p1[0]) / (p2[0] - p1[0]), 0.0D, 1.0D);
        double[] r = new double[3];
        for (int c = 1; c <= 3; c++)
            r[c - 1] = 0.5D * (2.0D * p1[c] + (-p0[c] + p2[c]) * s + (2.0D * p0[c] - 5.0D * p1[c] + 4.0D * p2[c] - p3[c]) * s * s
                    + (-p0[c] + 3.0D * p1[c] - 3.0D * p2[c] + p3[c]) * s * s * s);
        return new Vec3(r[0], r[1], r[2]);
    }

    // ------------------------------------------------------------------ the run

    /** The shot of this frame (MixinCameraShowcase), or null for vanilla's camera. */
    public static @Nullable Shot shot(float pt) {
        shotThisFrame = false;
        if (!ENABLED || finished || scene < 0 || scene >= SCENES.size()) return null;
        if (!recording && !draining && warm < 12) return null;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return null;
        double v = recording ? Math.min(recTicks + pt, SCENES.get(scene).length) : draining ? SCENES.get(scene).length : 0.0D;
        Shot s = SCENES.get(scene).camera(mc, mc.player, v, recording ? pt : 0.0F);
        if (recording) lastShot = s;
        if (recording && v > frameV) check(mc, SCENES.get(scene), s, v, pt);
        frameV = v;
        shotThisFrame = recording;
        return s;
    }

    /** Called every client tick (ClientLattices.tick); does nothing unless enabled. */
    public static void tick() {
        if (!ENABLED || finished) return;
        Minecraft mc = Minecraft.getInstance();
        MinecraftServer server = mc.getSingleplayerServer();
        if (mc.level == null || mc.player == null || server == null) return;
        if (mc.player.isDeadOrDying()) {
            GulliverBlocks.LOGGER.warn("showcase: the actor died in scene {}, respawning", scene < 0 || scene >= SCENES.size() ? "-" : SCENES.get(scene).id);
            mc.player.respawn();
        }
        if (mc.gui.screen() != null) mc.gui.setScreen(null);
        ticks++;
        if (ticks == 40) {
            scenes();
            if (!ONLY.isEmpty()) SCENES.removeIf(s -> !ONLY.contains(s.id));
            if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle();
            mc.getSoundManager().addListener((inst, event, range) -> onSound(inst, range));
            fov = 60.0F;
            server.execute(() -> {
                for (String c : new String[]{"difficulty easy", "gamerule doMobSpawning false", "gamerule spawn_mobs false", "gamerule doDaylightCycle false",
                        "gamerule advance_time false", "gamerule doWeatherCycle false", "gamerule advance_weather false", "gamerule doPatrolSpawning false",
                        "gamerule doTraderSpawning false", "time set 3000", "weather clear", "time pause"}) command(server, c);
            });
            GulliverBlocks.LOGGER.info("showcase: {} scenes, tick rate {} while recording", SCENES.size(), RATE);
        }
        if (ticks < 80) return;
        if (scene < 0) {
            begin(mc, server, 0);
            return;
        }
        if (scene >= SCENES.size()) {
            finish(mc);
            return;
        }
        Scene s = SCENES.get(scene);
        LocalPlayer p = mc.player;
        if (draining) {
            // the last frames' copies come back a frame or two later
            if (pending == 0 || ++drainTicks > 200) {
                draining = false;
                if (recorder != null) recorder.finish();
                RESULTS.add(String.join("\t", s.id, s.id + ".mp4", s.title, s.sub, String.format(Locale.ROOT, "%.2f", s.length / 20.0D),
                        Integer.toString(nextFrame), Integer.toString(dups)));
                GulliverBlocks.LOGGER.info("showcase scene {} recorded: {} frames ({} repeated, {} left pending)", s.id, nextFrame, dups, pending);
                GulliverBlocks.LOGGER.info("showcase check {} {}: {}", CHECK.ok() ? "ok" : "FAIL", s.id, CHECK);
                if (!CHECK.ok()) checkFailures++;
                try {
                    java.nio.file.Files.writeString(new File(new File(mc.gameDirectory, "showcase"), s.id + ".sounds.tsv").toPath(), SOUNDS.toString(),
                            StandardCharsets.UTF_8);
                } catch (IOException e) {
                    GulliverBlocks.LOGGER.error("showcase: sounds of {} not written", s.id, e);
                }
                GulliverBlocks.LOGGER.info("showcase sounds {}: {}", s.id, SOUNDS.chars().filter(ch -> ch == '\n').count());
                SOUNDS.setLength(0);
                CHECK = new Check();
                recorder = null;
                begin(mc, server, scene + 1);
            }
            return;
        }
        if (!recording) {
            warm++;
            if (warm == 12) server.execute(() -> {
                long t0 = System.nanoTime();
                B b = new B(LatticeWorld.of(server.overworld()));
                clearPlants(server.overworld(), s.x0);
                try {
                    s.build(server, server.overworld(), b);
                } catch (RuntimeException e) {
                    GulliverBlocks.LOGGER.error("showcase scene {} build failed", s.id, e);
                }
                GulliverBlocks.LOGGER.info("showcase scene {} built in {} ms ({} refusals)", s.id, (System.nanoTime() - t0) / 1000000L, b.errors);
            });
            if (warm == 30) server.execute(() -> {
                try {
                    s.spawn(server, server.overworld(), player(server));
                } catch (RuntimeException e) {
                    GulliverBlocks.LOGGER.error("showcase scene {} spawn failed", s.id, e);
                }
                command(server, "gulliver size @e[tag=gbs8] 0.125");
            });
            // the actor again, now that the scene stands (it may have fallen where a block went since)
            if (warm == 28 && s.seen()) server.execute(() -> command(server, String.format(Locale.ROOT, "tp @p %.4f %.4f %.4f %.1f 0",
                    s.actor.x, s.actor.y, s.actor.z, s.actorYaw)));
            if (warm >= s.warm) {
                recording = true;
                recTicks = 0;
                nextFrame = 0;
                dups = 0;
                server.execute(() -> command(server, "tick rate " + RATE));
                GulliverBlocks.LOGGER.info("showcase scene {} recording ({} ticks)", s.id, s.length);
            }
            return;
        }
        try {
            s.act(mc, p, server, recTicks);
        } catch (RuntimeException e) {
            GulliverBlocks.LOGGER.error("showcase scene {} act failed at {}", s.id, recTicks, e);
        }
        recTicks++;
        if (recTicks >= s.length) {
            recording = false;
            draining = true;
            drainTicks = 0;
            release(mc);
            server.execute(() -> command(server, "tick rate 20"));
        }
    }

    private static void begin(Minecraft mc, MinecraftServer server, int index) {
        scene = index;
        warm = 0;
        recording = false;
        draining = false;
        release(mc);
        if (index >= SCENES.size()) return;
        Scene s = SCENES.get(index);
        mc.options.setCameraType(s.seen() ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON);
        Vec3 park = s.seen() ? s.actor : start(mc, s);
        GulliverBlocks.LOGGER.info("showcase scene {}: {} ({})", s.id, s.title, s.mode);
        server.execute(() -> {
            ServerPlayer sp = player(server);
            if (sp != null) sp.stopRiding();
            for (String c : new String[]{"kill @e[tag=gbshow]", "kill @e[type=item]", "kill @e[type=arrow]", "clear @p", "effect clear @p",
                    "gamemode " + s.mode + " @p", "gulliver size @p " + s.size,
                    String.format(Locale.ROOT, "tp @p %.4f %.4f %.4f %.1f 0", park.x, park.y, park.z, s.actorYaw)}) command(server, c);
            if ("survival".equals(s.mode)) {
                command(server, "effect give @p minecraft:resistance infinite 4 true");
                command(server, "effect give @p minecraft:saturation infinite 0 true");
            }
        });
    }

    /** Where a scene's camera starts (a spectator waits there, so the scene's chunks load around it). */
    private static Vec3 start(Minecraft mc, Scene s) {
        try {
            Shot sh = s.camera(mc, mc.player, 0.0D, 0.0F);
            return new Vec3(sh.x(), sh.y(), sh.z());
        } catch (RuntimeException e) {
            return new Vec3(s.x0 + 2.0D, G + 1.5D, 3.0D);
        }
    }

    private static void release(Minecraft mc) {
        for (KeyMapping k : new KeyMapping[]{mc.options.keyUp, mc.options.keyDown, mc.options.keyLeft, mc.options.keyRight, mc.options.keyJump,
                mc.options.keyShift, mc.options.keyUse, mc.options.keyAttack}) k.setDown(false);
        LatticePlayerScenario.holdingAttack = false;
    }

    /** After the game renderer finished a frame (MixinMinecraftShowcase): keep it for each video frame its game time reached. */
    public static void afterRender(Minecraft mc) {
        if (!shotThisFrame || !recording) return;
        shotThisFrame = false;
        int due = 0;
        while (nextFrame * STEP <= frameV + 1.0E-9D) {
            nextFrame++;
            due++;
        }
        if (due == 0) return;
        dups += due - 1;
        //#if MC >= 26.2
        RenderTarget target = mc.gameRenderer.mainRenderTarget();
        GpuTexture texture = target.getColorTexture();
        if (texture == null) return;
        int w = target.width, h = target.height, bytes = texture.getFormat().blockSize();
        if (recorder == null) {
            try {
                File dir = new File(mc.gameDirectory, "showcase");
                dir.mkdirs();
                recorder = new Recorder(new File(dir, SCENES.get(scene).id + ".mp4"), w, h);
                RECORDERS.add(recorder);
                GulliverBlocks.LOGGER.info("showcase: frames {} x {}, {} bytes a pixel", w, h, bytes);
            } catch (IOException e) {
                GulliverBlocks.LOGGER.error("showcase: ffmpeg did not start", e);
                return;
            }
        }
        if (bytes != 4 || w != recorder.w || h != recorder.h) return;
        Recorder rec = recorder;
        int repeat = due;
        GpuBuffer buffer = RenderSystem.getDevice().createBuffer(() -> "Showcase frame", 9, (long) w * h * bytes);
        pending++;
        RenderSystem.getDevice().createCommandEncoder().copyTextureToBuffer(texture, buffer, 0L, () -> {
            try (GpuBufferSlice.MappedView read = buffer.map(true, false)) {
                byte[] data = new byte[w * h * bytes];
                read.data().get(0, data);
                rec.put(data, repeat);
            } finally {
                buffer.close();
                pending--;
            }
        }, 0);
        //#else
        //$$ GulliverBlocks.LOGGER.warn("showcase: frames are recorded on 26.2 and newer");
        //#endif
    }

    private static void finish(Minecraft mc) {
        finished = true;
        fov = 0.0F;
        for (Recorder r : RECORDERS) r.await(120000L);
        File dir = new File(mc.gameDirectory, "showcase");
        dir.mkdirs();
        StringBuilder sb = new StringBuilder("id\tfile\ttitle\tsubtitle\tseconds\tframes\trepeated\n");
        for (String r : RESULTS) sb.append(r).append('\n');
        try {
            java.nio.file.Files.writeString(new File(dir, "scenes.tsv").toPath(), sb.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            GulliverBlocks.LOGGER.error("showcase: scenes.tsv not written", e);
        }
        int failed = 0;
        for (Recorder r : RECORDERS) if (r.error != null) {
            failed++;
            GulliverBlocks.LOGGER.error("showcase recorder {}: {}", r.file, r.error);
        }
        GulliverBlocks.LOGGER.info("{} {} ({} scenes, {} recorder errors, {} scenes failing the camera check)", TAG,
                failed == 0 && RESULTS.size() == SCENES.size() ? "DONE" : "FAIL", RESULTS.size(), failed, checkFailures);
        mc.stop();
    }

    private static @Nullable ServerPlayer player(MinecraftServer server) {
        return server.getPlayerList().getPlayers().isEmpty() ? null : server.getPlayerList().getPlayers().get(0);
    }

    private static void command(MinecraftServer server, String command) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command);
    }

    /** One scene's video: raw frames into an ffmpeg process, written by a thread of its own. */
    private static final class Recorder {
        final File file;
        final int w, h;
        final Process process;
        final OutputStream out;
        final Thread thread;
        final ArrayBlockingQueue<Object[]> queue = new ArrayBlockingQueue<>(8);
        volatile @Nullable String error;
        volatile int frames;

        Recorder(File file, int w, int h) throws IOException {
            this.file = file;
            this.w = w;
            this.h = h;
            List<String> cmd = List.of(FFMPEG, "-y", "-loglevel", "error", "-f", "rawvideo", "-pix_fmt", "rgba", "-s", w + "x" + h,
                    "-framerate", Integer.toString(FPS), "-i", "-",
                    "-vf", "vflip,scale=1920:1080:force_original_aspect_ratio=decrease:flags=lanczos,pad=1920:1080:(ow-iw)/2:(oh-ih)/2,format=yuv420p",
                    "-c:v", "libx264", "-preset", "medium", "-crf", "17", "-r", Integer.toString(FPS), file.getPath());
            process = new ProcessBuilder(cmd).redirectErrorStream(true).redirectOutput(new File(file.getPath() + ".log")).start();
            out = new BufferedOutputStream(process.getOutputStream(), 1 << 20);
            thread = new Thread(this::run, "Showcase recorder " + file.getName());
            thread.setDaemon(true);
            thread.start();
        }

        void put(byte @Nullable [] data, int repeat) {
            try {
                if (!queue.offer(new Object[]{data, repeat}, 30, TimeUnit.SECONDS)) error = "frame queue stuck";
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }

        void finish() {
            put(null, 0);
        }

        void await(long ms) {
            try {
                thread.join(ms);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }

        private void run() {
            try {
                while (true) {
                    Object[] f = queue.take();
                    if (f[0] == null) break;
                    byte[] d = (byte[]) f[0];
                    for (int i = 0; i < (Integer) f[1]; i++) {
                        out.write(d);
                        frames++;
                    }
                }
                out.close();
                int exit = process.waitFor();
                if (exit != 0) error = "ffmpeg exit " + exit;
                GulliverBlocks.LOGGER.info("showcase: {} written ({} frames)", file.getName(), frames);
            } catch (IOException | InterruptedException e) {
                error = e.toString();
            }
        }
    }
}
//#endif
