//#if MC >= 1.21.2
package gulliverblocks.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import gulliverblocks.GBConfig;
import gulliverblocks.GulliverBlocks;
import gulliverblocks.api.Bodies;
import gulliverblocks.item.WandItem;
import gulliverblocks.item.WandState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
//#if MC >= 26.1
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.BlockModelResolver;
import net.minecraft.client.renderer.block.dispatch.BlockModelRotation;
import net.minecraft.client.renderer.block.model.BlockDisplayContext;
//#else
//$$ import net.minecraft.client.renderer.Sheets;
//$$ import net.minecraft.client.resources.model.BlockModelRotation;
//#endif
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemModels;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.item.ModelRenderProperties;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ResolvableModel;
import net.minecraft.client.resources.model.ResolvedModel;
//#if MC >= 26.3
import net.minecraft.client.resources.model.geometry.ItemQuads;
//#endif
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Consumer;

/**
 * The Lattice Wand's item model (R6 wand, D360-D364; item model type {@code lilliput_unbound:lattice_wand},
 * items/lattice_wand.json): a classic magician's wand, black with a white tip, and the block it carries
 * floating above the tip, small, turning and bobbing, drawn with the block's own model and textures and as
 * big as the size dial says relative to its holder, so the wand shows what it will place. The tip glows while
 * the wand is charged and is grey while it recharges (D306); an empty wand shows a faint sparkle instead.
 * <p>
 * A model type rather than a {@code minecraft:special} renderer because the floating block depends on the
 * holder (the dial is relative to its size) and on the display context (static in the GUI, upright in the
 * world), which a special renderer doesn't see. The shaft is two plain JSON models (charged, recharging),
 * chosen here from the wand's own data; everything is drawn on the client from {@link WandState}.
 */
public final class WandItemModel implements ItemModel {
    /** The item model type's id (registered on Fabric through ItemModelsAccessorR6W, on NeoForge by event). */
    public static final Identifier TYPE = GulliverBlocks.id("lattice_wand");

    /** The tip of the full wand (hand, ground, frames) and the GUI block's centre, above the GUI wand's tip at (10, 10) (model pixels). */
    private static final Vector3fc TIP = new Vector3f(14.4F, 14.4F, 8.0F), GUI_BLOCK = new Vector3f(13.0F, 13.0F, 8.0F);
    /** The vanilla block icon's turn, for the GUI block. */
    private static final Quaternionf GUI_TURN = new Quaternionf().rotationXYZ((float) Math.toRadians(30.0D), (float) Math.toRadians(225.0D), 0.0F);

    //#if MC < 26.3
    //$$ /** Before 26.3 an item's quads are drawn from one list. */
    //$$ private record ItemQuads(java.util.List<net.minecraft.client.resources.model.geometry.BakedQuad> all) {
    //$$     static ItemQuads split(java.util.List<net.minecraft.client.resources.model.geometry.BakedQuad> quads) {
    //$$         return new ItemQuads(quads);
    //$$     }
    //$$
    //$$     boolean isEmpty() {
    //$$         return all.isEmpty();
    //$$     }
    //$$ }
    //$$
    //#endif
    /** What the floating layer draws (identity-compared in the GUI's item atlas: time and pulse are 0 there). */
    record Look(@Nullable BlockState block, float edge, ItemDisplayContext context, boolean charged, float time, float pulse) {}

    private final ItemModel charged, recharging;
    private final ModelRenderProperties properties;
    private final Matrix4fc transformation;
    private final Floating floating;

    private WandItemModel(ItemModel charged, ItemModel recharging, ModelRenderProperties properties, Matrix4fc transformation,
                          ItemQuads sparkle, ItemQuads glow) {
        this.charged = charged;
        this.recharging = recharging;
        this.properties = properties;
        this.transformation = transformation;
        this.floating = new Floating(sparkle, glow);
    }

    @Override
    public void update(ItemStackRenderState output, ItemStack item, ItemModelResolver resolver, ItemDisplayContext context,
                       @Nullable ClientLevel level, @Nullable ItemOwner owner, int seed) {
        output.appendModelIdentityElement(this);
        WandState s = WandItem.state(item);
        boolean gui = context == ItemDisplayContext.GUI;
        LivingEntity holder = owner == null ? null : owner.asLivingEntity();
        int dial = Math.max(GBConfig.INSTANCE.minLattice, Math.min(GBConfig.INSTANCE.maxLattice, s.dial()));
        double steps = WandLook.steps(s.dialSet(), dial, holder == null ? 1.0D : Bodies.size(holder));
        float edge = (float) (gui ? WandLook.guiEdge(steps) : WandLook.edge(steps));
        float time = 0.0F, pulse = 0.0F;
        if (!gui) {
            double now = ticks(level);
            if (holder != null) pulse = (float) WandLook.pulse(now - placed(holder, context, s, now));
            time = (float) WandLook.phase(now + 37.0D * seed);
        }
        Look look = new Look(block(s), edge, context, !s.recharging(), time, pulse);
        // The floating layer first: the GUI lights an item by its first layer, and the block reads best lit like a block icon.
        ItemStackRenderState.LayerRenderState layer = output.newLayer();
        properties.applyToLayer(layer, context);
        //#if MC >= 26.1
        layer.setLocalTransform(transformation);
        //#endif
        layer.setupSpecialModel(floating, look);
        output.appendModelIdentityElement(look);
        (look.charged() ? charged : recharging).update(output, item, resolver, context, level, owner, seed);
    }

    // ---- what the wand carries ---------------------------------------------------------------------

    private static String lastId = "";
    private static @Nullable BlockState lastBlock;

    /** The loaded block's default state, or null when the wand is empty (or the id names no block here). */
    private static @Nullable BlockState block(WandState s) {
        if (s.block().isEmpty() || s.volume() <= 0L) return null;
        if (!s.block().equals(lastId)) {
            Identifier id = Identifier.tryParse(s.block());
            BlockState state = id == null ? null : BuiltInRegistries.BLOCK.getValue(id).defaultBlockState();
            lastBlock = state == null || state.isAir() ? null : state;
            lastId = s.block();
        }
        return lastBlock;
    }

    /** Client ticks, with the frame's part of a tick (wall time before a level exists). */
    private static double ticks(@Nullable ClientLevel level) {
        if (level == null) return Util.getMillis() / 50.0D;
        return level.getGameTime() + Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
    }

    /** Per holder and hand: the volume last seen and when it last went down (a block placed: the pulse, D364). */
    private static final Map<LivingEntity, double[]> SEEN = new WeakHashMap<>();

    private static double placed(LivingEntity holder, ItemDisplayContext context, WandState s, double now) {
        boolean hand = context.firstPerson() || context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                || context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
        if (!hand) return Double.NEGATIVE_INFINITY;
        double[] seen = SEEN.computeIfAbsent(holder, h -> new double[] {-1.0D, Double.NEGATIVE_INFINITY, -1.0D, Double.NEGATIVE_INFINITY});
        int i = context.leftHand() ? 2 : 0;
        if (seen[i] >= 0.0D && s.volume() < seen[i]) seen[i + 1] = now;
        seen[i] = s.volume();
        return seen[i + 1];
    }

    // ---- the floating block, the glow and the sparkle -------------------------------------------------

    /** Draws a {@link Look} in the wand's model space (0..1 = the model's 16 pixels, after its display transform). */
    private static final class Floating implements SpecialModelRenderer<Look> {
        //#if MC >= 26.1
        private static final BlockDisplayContext BLOCK_CONTEXT = BlockDisplayContext.create();
        private final BlockModelRenderState block = new BlockModelRenderState();
        private @Nullable BlockModelResolver resolver;
        //#endif
        private final ItemQuads sparkle, glow;

        Floating(ItemQuads sparkle, ItemQuads glow) {
            this.sparkle = sparkle;
            this.glow = glow;
        }

        @Override
        //#if MC >= 26.1
        public void submit(@Nullable Look look, PoseStack poseStack, SubmitNodeCollector collector, int light, int overlay, boolean foil, int outline) {
        //#else
        //$$ public void submit(@Nullable Look look, ItemDisplayContext displayContext, PoseStack poseStack, SubmitNodeCollector collector, int light,
        //$$                    int overlay, boolean foil, int outline) {
        //#endif
            if (look == null) return;
            if (ItemCheck.ENABLED) ItemCheck.wandDrawn(look.context(), look.block(), look.edge(), look.charged());
            if (look.context() == ItemDisplayContext.GUI) {
                submitGui(look, poseStack, collector, light, outline);
                return;
            }
            // The pose maps the wand's model space to the world (camera-relative) or, in first person, to the view.
            // Undoing its rotation (and any mirroring), keeping its scale, makes the floating things upright there.
            Matrix3f m = new Matrix3f(poseStack.last().pose());
            float det = m.determinant();
            if (!(Math.abs(det) > 1.0e-12F)) return;
            Matrix3f undo = new Matrix3f(m).invert();
            Vector3f up = undo.transform(new Vector3f(0.0F, 1.0F, 0.0F)).normalize();
            undo.scale((float) Math.cbrt(Math.abs(det)));
            Matrix4f upright = new Matrix4f().set(undo);
            boolean view = look.context().firstPerson();
            if (look.charged()) {
                poseStack.pushPose();
                poseStack.translate(TIP.x() / 16.0F, TIP.y() / 16.0F, TIP.z() / 16.0F);
                poseStack.mulPose(upright);
                facing(poseStack, view);
                float g = 1.0F + 0.6F * look.pulse();
                poseStack.scale(g, g, g);
                submitQuads(poseStack, collector, look.context(), glow, alpha(1.0F));
                poseStack.popPose();
            }
            float edge = look.edge() * (1.0F + 0.3F * look.pulse());
            float lift = (float) WandLook.lift(edge, look.time()) / 16.0F;
            poseStack.pushPose();
            poseStack.translate(TIP.x() / 16.0F + up.x * lift, TIP.y() / 16.0F + up.y * lift, TIP.z() / 16.0F + up.z * lift);
            poseStack.mulPose(upright);
            if (look.block() == null) {
                facing(poseStack, view);
                float t = (float) WandLook.twinkle(look.time()), k = t * (float) WandLook.SPARKLE;
                poseStack.scale(k, k, k);
                submitQuads(poseStack, collector, look.context(), sparkle, alpha(0.55F + 0.45F * t));
            } else {
                poseStack.rotate(Axis.YP.rotationDegrees((float) WandLook.spin(look.time())));
                submitBlock(look.block(), edge, poseStack, collector, light, outline);
            }
            poseStack.popPose();
        }

        /** The GUI icon: the block (or the sparkle) in the corner above the short wand's tip, turned like a block icon. */
        private void submitGui(Look look, PoseStack poseStack, SubmitNodeCollector collector, int light, int outline) {
            // no glow in the icon: on a slot's dark background it reads as a smudge; the white or grey tip tells the state
            poseStack.pushPose();
            poseStack.translate(GUI_BLOCK.x() / 16.0F, GUI_BLOCK.y() / 16.0F, GUI_BLOCK.z() / 16.0F);
            if (look.block() == null) {
                poseStack.translate(0.0F, 0.0F, 0.1F);
                submitQuads(poseStack, collector, look.context(), sparkle, alpha(1.0F));
            } else {
                poseStack.rotate(GUI_TURN);
                submitBlock(look.block(), look.edge(), poseStack, collector, light, outline);
            }
            poseStack.popPose();
        }

        /** In the world a flat glow or sparkle turns to the camera; in first person it already faces the view. */
        private static void facing(PoseStack poseStack, boolean view) {
            if (!view) poseStack.rotate(Minecraft.getInstance().gameRenderer.mainCamera().rotation());
        }

        private void submitBlock(BlockState state, float edge, PoseStack poseStack, SubmitNodeCollector collector, int light, int outline) {
            //#if MC >= 26.1
            if (resolver == null) resolver = new BlockModelResolver(Minecraft.getInstance().getModelManager());
            resolver.update(block, state, BLOCK_CONTEXT);
            if (block.isEmpty()) return;
            //#endif
            float e = edge / 16.0F;
            poseStack.scale(e, e, e);
            poseStack.translate(-0.5F, -0.5F, -0.5F);
            //#if MC >= 26.1
            block.submit(poseStack, collector, light, OverlayTexture.NO_OVERLAY, outline);
            //#else
            //$$ collector.submitBlock(poseStack, state, light, OverlayTexture.NO_OVERLAY, outline);
            //#endif
        }

        private static void submitQuads(PoseStack poseStack, SubmitNodeCollector collector, ItemDisplayContext context, ItemQuads quads, int[] tint) {
            if (quads.isEmpty()) return;
            // full bright: the glow and the sparkle are light (the quads are emissive too)
            collector.submitItem(poseStack, context, net.minecraft.util.LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0, tint,
                    //#if MC >= 26.3
                    quads, ItemStackRenderState.FoilType.NONE);
                    //#elif MC >= 26.1
                    //$$ quads.all(), ItemStackRenderState.FoilType.NONE);
                    //#else
                    //$$ quads.all(), Sheets.translucentItemSheet(), ItemStackRenderState.FoilType.NONE);
                    //#endif
        }

        private static int[] alpha(float a) {
            int x = Math.max(0, Math.min(255, Math.round(a * 255.0F)));
            return new int[] {x << 24 | 0xFFFFFF};
        }

        @Override
        //#if MC >= 1.21.11
        public void getExtents(Consumer<Vector3fc> output) {
        //#else
        //$$ public void getExtents(java.util.Set<Vector3f> output) {
        //#endif
        }

        @Override
        public @Nullable Look extractArgument(ItemStack stack) {
            return null;
        }
    }

    // ---- the JSON side -----------------------------------------------------------------------------

    /**
     * {@code {"type": "lilliput_unbound:lattice_wand", "base": <model with the display transforms>, "charged": <item model>,
     * "recharging": <item model>, "sparkle": <model>, "glow": <model>}}: the shaft while charged and while recharging (any
     * item models, e.g. a select on the display context), and the flat sparkle and glow quads, centred on the origin.
     */
    public record Unbaked(Identifier base, ItemModel.Unbaked charged, ItemModel.Unbaked recharging, Identifier sparkle, Identifier glow)
            implements ItemModel.Unbaked {
        public static final MapCodec<Unbaked> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Identifier.CODEC.fieldOf("base").forGetter(Unbaked::base),
                ItemModels.CODEC.fieldOf("charged").forGetter(Unbaked::charged),
                ItemModels.CODEC.fieldOf("recharging").forGetter(Unbaked::recharging),
                Identifier.CODEC.fieldOf("sparkle").forGetter(Unbaked::sparkle),
                Identifier.CODEC.fieldOf("glow").forGetter(Unbaked::glow)).apply(i, Unbaked::new));

        @Override
        public MapCodec<Unbaked> type() {
            return MAP_CODEC;
        }

        @Override
        public void resolveDependencies(ResolvableModel.Resolver resolver) {
            resolver.markDependency(base);
            charged.resolveDependencies(resolver);
            recharging.resolveDependencies(resolver);
            resolver.markDependency(sparkle);
            resolver.markDependency(glow);
        }

        //#if MC >= 26.1
        @Override
        public ItemModel bake(ItemModel.BakingContext context, Matrix4fc transformation) {
            ModelBaker baker = context.blockModelBaker();
            ResolvedModel model = baker.getModel(base);
            ModelRenderProperties properties = ModelRenderProperties.fromResolvedModel(baker, model, model.getTopTextureSlots());
            return new WandItemModel(charged.bake(context, transformation), recharging.bake(context, transformation), properties,
                    transformation, quads(baker, sparkle), quads(baker, glow));
        }
        //#else
        //$$ /** Before 26.1 an item model has no transformation of its own: the display transforms are the models'. */
        //$$ @Override
        //$$ public ItemModel bake(ItemModel.BakingContext context) {
        //$$     ModelBaker baker = context.blockModelBaker();
        //$$     ResolvedModel model = baker.getModel(base);
        //$$     ModelRenderProperties properties = ModelRenderProperties.fromResolvedModel(baker, model, model.getTopTextureSlots());
        //$$     return new WandItemModel(charged.bake(context), recharging.bake(context), properties,
        //$$             new Matrix4f(), quads(baker, sparkle), quads(baker, glow));
        //$$ }
        //#endif

        private static ItemQuads quads(ModelBaker baker, Identifier id) {
            ResolvedModel model = baker.getModel(id);
            return ItemQuads.split(model.bakeTopGeometry(model.getTopTextureSlots(), baker, BlockModelRotation.IDENTITY).getAll());
        }
    }
}
//#endif
