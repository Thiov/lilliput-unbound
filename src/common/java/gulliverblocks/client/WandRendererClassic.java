//#if MC < 1.21.2
//$$ package gulliverblocks.client;
//$$
//$$ import com.mojang.blaze3d.vertex.PoseStack;
//$$ import com.mojang.blaze3d.vertex.VertexConsumer;
//$$ import com.mojang.math.Axis;
//$$ import gulliverblocks.GBConfig;
//$$ import gulliverblocks.GulliverBlocks;
//$$ import gulliverblocks.api.Bodies;
//$$ import gulliverblocks.item.WandItem;
//$$ import gulliverblocks.item.WandState;
//$$ import net.minecraft.Util;
//$$ import net.minecraft.client.Minecraft;
//$$ import net.minecraft.client.multiplayer.ClientLevel;
//$$ import net.minecraft.client.renderer.LightTexture;
//$$ import net.minecraft.client.renderer.MultiBufferSource;
//$$ import net.minecraft.client.renderer.Sheets;
//$$ import net.minecraft.client.renderer.block.model.BakedQuad;
//$$ import net.minecraft.client.renderer.texture.OverlayTexture;
//$$ import net.minecraft.client.resources.model.BakedModel;
//$$ import net.minecraft.core.registries.BuiltInRegistries;
//$$ import net.minecraft.resources.ResourceLocation;
//$$ import net.minecraft.util.RandomSource;
//$$ import net.minecraft.world.entity.Entity;
//$$ import net.minecraft.world.entity.LivingEntity;
//$$ import net.minecraft.world.item.ItemDisplayContext;
//$$ import net.minecraft.world.item.ItemStack;
//$$ import net.minecraft.world.level.block.state.BlockState;
//$$ import org.joml.Matrix3f;
//$$ import org.joml.Matrix4f;
//$$ import org.joml.Quaternionf;
//$$ import org.joml.Vector3f;
//$$ import org.joml.Vector3fc;
//$$ import org.jspecify.annotations.Nullable;
//$$
//$$ import java.util.List;
//$$ import java.util.Map;
//$$ import java.util.WeakHashMap;
//$$ import java.util.function.Function;
//$$
//$$ /**
//$$  * The Lattice Wand's look before 1.21.2 (R6 wand, D360-D364; WandItemModel on the newer versions), which has no item
//$$  * model types: ItemRenderer draws the wand's shaft model for its context and state (MixinItemRendererWandClassic), and
//$$  * this draws the floating layer in the wand's model space right after it: the loaded block turning above the tip at
//$$  * the dial's size, the empty wand's sparkle, the charged tip's glow (D455).
//$$  */
//$$ public final class WandRendererClassic {
//$$     public static final ResourceLocation GUI = GulliverBlocks.id("item/lattice_wand_gui"),
//$$             RECHARGING = GulliverBlocks.id("item/lattice_wand_recharging"), GUI_RECHARGING = GulliverBlocks.id("item/lattice_wand_gui_recharging"),
//$$             SPARKLE = GulliverBlocks.id("item/lattice_wand_sparkle"), GLOW = GulliverBlocks.id("item/lattice_wand_glow");
//$$     /** The wand's models besides its own item model, loaded by the loader (its client start). */
//$$     public static final List<ResourceLocation> MODELS = List.of(GUI, RECHARGING, GUI_RECHARGING, SPARKLE, GLOW);
//$$     /** The loaded extra models by id (set by the loader's client start; null until then). */
//$$     public static @Nullable Function<ResourceLocation, @Nullable BakedModel> models;
//$$
//$$     /** The tip of the full wand (hand, ground, frames) and the GUI block's centre (model pixels), as WandItemModel. */
//$$     private static final Vector3fc TIP = new Vector3f(14.4F, 14.4F, 8.0F), GUI_BLOCK = new Vector3f(13.0F, 13.0F, 8.0F);
//$$     private static final Quaternionf GUI_TURN = new Quaternionf().rotationXYZ((float) Math.toRadians(30.0D), (float) Math.toRadians(225.0D), 0.0F);
//$$     private static final RandomSource RANDOM = RandomSource.create();
//$$
//$$     private WandRendererClassic() {}
//$$
//$$     private record Look(@Nullable BlockState block, float edge, ItemDisplayContext context, boolean charged, float time, float pulse) {}
//$$
//$$     private static @Nullable BakedModel model(ResourceLocation id) {
//$$         Function<ResourceLocation, BakedModel> m = models;
//$$         return m == null ? null : m.apply(id);
//$$     }
//$$
//$$     /** The shaft ItemRenderer draws for the wand: the short one in the GUI, grey while recharging. */
//$$     public static BakedModel shaft(ItemStack stack, ItemDisplayContext context, BakedModel vanilla) {
//$$         boolean gui = context == ItemDisplayContext.GUI, recharging = WandItem.state(stack).recharging();
//$$         ResourceLocation id = gui ? (recharging ? GUI_RECHARGING : GUI) : recharging ? RECHARGING : null;
//$$         BakedModel m = id == null ? null : model(id);
//$$         return m == null ? vanilla : m;
//$$     }
//$$
//$$     /** The floating layer, in the wand's model space after its display transform (ItemRenderer.render, before its pose ends). */
//$$     public static void floating(ItemStack stack, ItemDisplayContext context, PoseStack pose, MultiBufferSource buffers, int light) {
//$$         Look look = look(stack, context, ScaledItems.owner(), Minecraft.getInstance().level);
//$$         if (ItemCheck.ENABLED) ItemCheck.wandDrawn(look.context(), look.block(), look.edge(), look.charged());
//$$         if (context == ItemDisplayContext.GUI) {
//$$             gui(look, pose, buffers, light);
//$$             return;
//$$         }
//$$         // The pose maps the wand's model space to the world or the view: undoing its rotation (and any mirroring),
//$$         // keeping its scale, makes the floating things upright there.
//$$         Matrix3f m = new Matrix3f(pose.last().pose());
//$$         float det = m.determinant();
//$$         if (!(Math.abs(det) > 1.0e-12F)) return;
//$$         Matrix3f undo = new Matrix3f(m).invert();
//$$         Vector3f up = undo.transform(new Vector3f(0.0F, 1.0F, 0.0F)).normalize();
//$$         undo.scale((float) Math.cbrt(Math.abs(det)));
//$$         Matrix4f upright = new Matrix4f().set(undo);
//$$         boolean view = context.firstPerson();
//$$         if (look.charged()) {
//$$             pose.pushPose();
//$$             pose.translate(TIP.x() / 16.0F, TIP.y() / 16.0F, TIP.z() / 16.0F);
//$$             pose.mulPose(upright);
//$$             facing(pose, view);
//$$             float g = 1.0F + 0.6F * look.pulse();
//$$             pose.scale(g, g, g);
//$$             quads(pose, buffers, GLOW, 1.0F);
//$$             pose.popPose();
//$$         }
//$$         float edge = look.edge() * (1.0F + 0.3F * look.pulse());
//$$         float lift = (float) WandLook.lift(edge, look.time()) / 16.0F;
//$$         pose.pushPose();
//$$         pose.translate(TIP.x() / 16.0F + up.x * lift, TIP.y() / 16.0F + up.y * lift, TIP.z() / 16.0F + up.z * lift);
//$$         pose.mulPose(upright);
//$$         if (look.block() == null) {
//$$             facing(pose, view);
//$$             float t = (float) WandLook.twinkle(look.time()), k = t * (float) WandLook.SPARKLE;
//$$             pose.scale(k, k, k);
//$$             quads(pose, buffers, SPARKLE, 0.55F + 0.45F * t);
//$$         } else {
//$$             pose.mulPose(Axis.YP.rotationDegrees((float) WandLook.spin(look.time())));
//$$             block(look.block(), edge, pose, buffers, light);
//$$         }
//$$         pose.popPose();
//$$     }
//$$
//$$     /** The GUI icon: the block (or the sparkle) in the corner above the short wand's tip, turned like a block icon; no glow. */
//$$     private static void gui(Look look, PoseStack pose, MultiBufferSource buffers, int light) {
//$$         pose.pushPose();
//$$         pose.translate(GUI_BLOCK.x() / 16.0F, GUI_BLOCK.y() / 16.0F, GUI_BLOCK.z() / 16.0F);
//$$         if (look.block() == null) {
//$$             pose.translate(0.0F, 0.0F, 0.1F);
//$$             quads(pose, buffers, SPARKLE, 1.0F);
//$$         } else {
//$$             pose.mulPose(GUI_TURN);
//$$             block(look.block(), look.edge(), pose, buffers, light);
//$$         }
//$$         pose.popPose();
//$$     }
//$$
//$$     private static void facing(PoseStack pose, boolean view) {
//$$         if (!view) pose.mulPose(Minecraft.getInstance().gameRenderer.getMainCamera().rotation());
//$$     }
//$$
//$$     private static void block(BlockState state, float edge, PoseStack pose, MultiBufferSource buffers, int light) {
//$$         float e = edge / 16.0F;
//$$         pose.scale(e, e, e);
//$$         pose.translate(-0.5F, -0.5F, -0.5F);
//$$         Minecraft.getInstance().getBlockRenderer().renderSingleBlock(state, pose, buffers, light, OverlayTexture.NO_OVERLAY);
//$$     }
//$$
//$$     /** A flat model's quads, full bright (the glow and the sparkle are light), white tinted to this alpha. */
//$$     private static void quads(PoseStack pose, MultiBufferSource buffers, ResourceLocation id, float alpha) {
//$$         BakedModel model = model(id);
//$$         if (model == null) return;
//$$         VertexConsumer out = buffers.getBuffer(Sheets.translucentItemSheet());
//$$         RANDOM.setSeed(42L);
//$$         for (BakedQuad q : model.getQuads(null, null, RANDOM))
//#if MC >= 1.20.5
//$$             out.putBulkData(pose.last(), q, 1.0F, 1.0F, 1.0F, alpha, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
//#else
//$$             gulliverblocks.version.classic.Draw.quad(out, pose.last(), q, alpha, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
//#endif
//$$     }
//$$
//$$     // ---- the look (WandItemModel.update's) ----------------------------------------------------------------------
//$$
//$$     private static Look look(ItemStack item, ItemDisplayContext context, @Nullable Entity owner, @Nullable ClientLevel level) {
//$$         WandState s = WandItem.state(item);
//$$         boolean gui = context == ItemDisplayContext.GUI;
//$$         LivingEntity holder = owner instanceof LivingEntity l ? l : null;
//$$         int dial = Math.max(GBConfig.INSTANCE.minLattice, Math.min(GBConfig.INSTANCE.maxLattice, s.dial()));
//$$         double steps = WandLook.steps(s.dialSet(), dial, holder == null ? 1.0D : Bodies.size(holder));
//$$         float edge = (float) (gui ? WandLook.guiEdge(steps) : WandLook.edge(steps));
//$$         float time = 0.0F, pulse = 0.0F;
//$$         if (!gui) {
//$$             double now = ticks(level);
//$$             if (holder != null) pulse = (float) WandLook.pulse(now - placed(holder, context, s, now));
//$$             time = (float) WandLook.phase(now);
//$$         }
//$$         return new Look(block(s), edge, context, !s.recharging(), time, pulse);
//$$     }
//$$
//$$     private static String lastId = "";
//$$     private static @Nullable BlockState lastBlock;
//$$
//$$     private static @Nullable BlockState block(WandState s) {
//$$         if (s.block().isEmpty() || s.volume() <= 0L) return null;
//$$         if (!s.block().equals(lastId)) {
//$$             ResourceLocation id = ResourceLocation.tryParse(s.block());
//$$             BlockState state = id == null ? null : BuiltInRegistries.BLOCK.get(id).defaultBlockState();
//$$             lastBlock = state == null || state.isAir() ? null : state;
//$$             lastId = s.block();
//$$         }
//$$         return lastBlock;
//$$     }
//$$
//$$     private static double ticks(@Nullable ClientLevel level) {
//$$         if (level == null) return Util.getMillis() / 50.0D;
//$$         return level.getGameTime() + Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
//$$     }
//$$
//$$     private static final Map<LivingEntity, double[]> SEEN = new WeakHashMap<>();
//$$
//$$     private static double placed(LivingEntity holder, ItemDisplayContext context, WandState s, double now) {
//$$         boolean hand = context.firstPerson() || context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
//$$                 || context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
//$$         if (!hand) return Double.NEGATIVE_INFINITY;
//$$         double[] seen = SEEN.computeIfAbsent(holder, h -> new double[] {-1.0D, Double.NEGATIVE_INFINITY, -1.0D, Double.NEGATIVE_INFINITY});
//$$         int i = context == ItemDisplayContext.FIRST_PERSON_LEFT_HAND || context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND ? 2 : 0;
//$$         if (seen[i] >= 0.0D && s.volume() < seen[i]) seen[i + 1] = now;
//$$         seen[i] = s.volume();
//$$         return seen[i + 1];
//$$     }
//$$ }
//#endif
