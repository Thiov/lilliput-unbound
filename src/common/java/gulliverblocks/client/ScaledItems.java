package gulliverblocks.client;

import gulliverblocks.GBConfig;
import gulliverblocks.api.Bodies;
import gulliverblocks.api.ItemScale;
import gulliverblocks.platform.Services;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
//#if MC >= 1.21.2
import org.joml.Matrix3x2fStack;
//#else
//$$
//#endif
import org.jspecify.annotations.Nullable;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * Scaled items on the client (DESIGN.md 10.1; round 5, D260-D264): the size
 * an item is drawn at, set on its render state when vanilla fills it
 * (MixinItemModelResolverR5) and applied when it is submitted
 * (MixinItemStackRenderStateR5); dropped items as a whole
 * (MixinItemEntityRendererR5); the inventory badge
 * (MixinGuiGraphicsExtractorR5). The arithmetic is {@link ItemDrawLaw}.
 */
public final class ScaledItems {
    private ScaledItems() {}

    /** Off only for the item check's "before" pictures (vanilla drawing, ItemCheck). */
    public static boolean enabled = true;

    /** Mixed into ItemStackRenderState. */
    public interface State {
        /** What the item is scaled by when it is submitted (1 = vanilla). */
        float gb$r5iScale();

        void gb$r5iSetScale(float scale);

        /** What undoes Gulliver's third-person held-item factor for this hand (set as the arm is drawn). */
        void gb$r5iSetUndo(float undo);
    }

    //#if MC < 1.21.2
    //$$ private static final ThreadLocal<Entity> OWNER = new ThreadLocal<>();
    //$$
    //$$ /** Before 1.21.2 (no item render states): who holds (or, a drop, is) the item drawn now; null when nobody. */
    //$$ public static void owner(@Nullable Entity owner) {
    //$$     if (owner == null) OWNER.remove();
    //$$     else OWNER.set(owner);
    //$$ }
    //$$
    //$$ public static @Nullable Entity owner() {
    //$$     return OWNER.get();
    //$$ }
    //$$
    //#endif
    /** Mixed into ItemEntityRenderState: the size the whole drop is drawn at. */
    public interface Drop {
        float gb$r5iDropSize();

        void gb$r5iSetDropSize(float size);
    }

    /**
     * The scale of an item render state filled for this context and owner (D260):
     * GUI 1 (the badge shows the scale); an item entity 1 (its renderer scales
     * the whole drop, bob and spin included); held by a body: the square root of
     * item size / body size (D285), or that ratio itself with Gulliver's
     * "proportional" held-item look (D467), with Gulliver's first-person factor
     * undone (D261); anything else
     * (item frames, display entities, thrown items, shelves): the item's size.
     */
    public static float factor(ItemDisplayContext context, ItemStack stack, @Nullable ItemOwner owner) {
        if (!enabled || context == ItemDisplayContext.GUI || owner instanceof ItemEntity || stack.isEmpty()) return 1.0F;
        int k = ItemScale.of(stack);
        if (owner instanceof LivingEntity body) {
            // the Lattice Wand is always its holder's size (D284)
            double item = stack.getItem() instanceof gulliverblocks.item.WandItem ? Bodies.size(body) : ItemDrawLaw.size(k);
            // an item the body can't hold (more than 8 times its size, D310) isn't drawn in its hand
            if (!gulliverblocks.item.ItemLaws.canHold(body, stack)) return 0.0F;
            float f = gulliverProportional() ? ItemDrawLaw.heldTrueSize(item, Bodies.size(body))
                    : ItemDrawLaw.held(item, Bodies.size(body), context.firstPerson());
            if (context.firstPerson() && body == Minecraft.getInstance().player) f *= firstPersonUndo(body);
            return f;
        }
        return k == 0 ? 1.0F : (float) ItemDrawLaw.size(k);
    }

    /** The size a dropped item is drawn at: its own (2^k). */
    public static float dropSize(ItemEntity entity) {
        if (!enabled) return 1.0F;
        int k = ItemScale.of(entity.getItem());
        return k == 0 ? 1.0F : (float) ItemDrawLaw.size(k);
    }

    // ---- Gulliver's own held-item factor (D261) ------------------------------

    private static boolean looked;
    private static @Nullable MethodHandle visualSize, glideSize, heldItemScale;
    private static @Nullable Class<?> glideState;
    private static java.lang.reflect.@Nullable Field configInstance, configClient;
    private static java.lang.reflect.@Nullable Method proportional;
    //#if MC < 1.21.2
    //$$ private static @Nullable MethodHandle inPreview, logicalSize, renderScale;
    //#endif

    private static boolean gulliver() {
        if (looked) return visualSize != null;
        looked = true;
        if (!Services.platform().isModLoaded("gulliver")) return false;
        try {
            MethodHandles.Lookup l = MethodHandles.publicLookup();
            Class<?> vs = Class.forName("gulliver.client.VisualSize");
            heldItemScale = l.findStatic(vs, "heldItemScale", MethodType.methodType(float.class, float.class));
            glideState = Class.forName("gulliver.access.IGlideRenderState");
            glideSize = l.findVirtual(glideState, "gulliver$getSizeMultiplier", MethodType.methodType(float.class));
            Class<?> cfg = Class.forName("gulliver.common.GulliverConfig");
            configInstance = cfg.getField("INSTANCE");
            configClient = cfg.getField("client");
            proportional = configClient.getType().getMethod("proportionalHeldItems");
            //#if MC < 1.21.2
            //$$ inPreview = l.findStatic(vs, "inPreview", MethodType.methodType(boolean.class));
            //$$ logicalSize = l.findStatic(vs, "logical", MethodType.methodType(float.class, Entity.class));
            //$$ renderScale = l.findStatic(vs, "renderScale", MethodType.methodType(float.class, Entity.class));
            //#endif
            visualSize = l.findStatic(vs, "of", MethodType.methodType(float.class, Entity.class));
        } catch (ReflectiveOperationException | RuntimeException e) {
            gulliverblocks.GulliverBlocks.LOGGER.warn("Gulliver's held-item drawing not found, items may be drawn at Gulliver's size twice: {}", e.toString());
            visualSize = null;
        }
        return visualSize != null;
    }

    /** Whether Gulliver draws held items its "classic" way (1/sqrt(size)), not "proportional". */
    public static boolean gulliverClassic() {
        return Boolean.FALSE.equals(look());
    }

    /** Whether Gulliver is set to its "proportional" held-item look (client.heldItemScaling); never without Gulliver. */
    public static boolean gulliverProportional() {
        return Boolean.TRUE.equals(look());
    }

    /** Gulliver's held-item look now: true "proportional", false "classic", null without Gulliver (or when it can't be read). */
    private static @Nullable Boolean look() {
        if (!gulliver()) return null;
        try {
            Object config = configInstance.get(null);
            Object client = config == null ? null : configClient.get(config);
            return client == null ? null : (Boolean) proportional.invoke(client);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** The size Gulliver draws a body at this frame (1 without Gulliver). */
    public static float drawnSize(Entity e) {
        if (!gulliver()) return 1.0F;
        try {
            return (float) visualSize.invokeExact(e);
        } catch (Throwable t) {
            return 1.0F;
        }
    }

    /** Gulliver's first-person factor for a body of this drawn size. */
    public static float gulliverFirstPerson(float size) {
        if (gulliver()) {
            try {
                return (float) heldItemScale.invokeExact(size);
            } catch (Throwable ignored) {
            }
        }
        return ItemDrawLaw.gulliverFirstPerson(size);
    }

    /** Undoes Gulliver's first-person held-item factor (Gulliver's MixinFirstPersonHandsAndItemsRenderer). */
    public static float firstPersonUndo(Entity player) {
        if (!gulliver()) return 1.0F;
        float m = drawnSize(player);
        return ItemDrawLaw.undo(gulliverClassic(), m, gulliverFirstPerson(m));
    }

    /** The size Gulliver put on a humanoid render state (1 when it put none). */
    public static float stateSize(Object renderState) {
        if (!gulliver() || glideState == null || !glideState.isInstance(renderState)) return 1.0F;
        try {
            return (float) glideSize.invoke(renderState);
        } catch (Throwable t) {
            return 1.0F;
        }
    }

    /** Undoes Gulliver's third-person held-item factor for an arm of this render state (Gulliver's MixinItemInHandLayer). */
    public static float thirdPersonUndo(Object renderState) {
        if (!enabled || !gulliver() || glideState == null || !glideState.isInstance(renderState)) return 1.0F;
        float m = stateSize(renderState);
        return ItemDrawLaw.undo(gulliverClassic(), m, ItemDrawLaw.gulliverThirdPerson(m));
    }

    //#if MC < 1.21.2
    //$$ /**
    //$$  * Before 1.21.2 (no render states): undoes Gulliver's third-person held-item factor for an item in this holder's hand
    //$$  * (its MixinItemInHandLayer scales by 1/sqrt of the size it draws the body at, in a GUI preview of its real size).
    //$$  */
    //$$ public static float thirdPersonUndo(ItemDisplayContext context, @Nullable Entity holder) {
    //$$     if (context != ItemDisplayContext.THIRD_PERSON_RIGHT_HAND && context != ItemDisplayContext.THIRD_PERSON_LEFT_HAND) return 1.0F;
    //$$     if (!enabled || !(holder instanceof LivingEntity) || !gulliverClassic()) return 1.0F;
    //$$     try {
    //$$         float m = (boolean) inPreview.invokeExact() ? (float) logicalSize.invokeExact(holder) : (float) renderScale.invokeExact(holder);
    //$$         return ItemDrawLaw.undo(true, m, ItemDrawLaw.gulliverThirdPerson(m));
    //$$     } catch (Throwable t) {
    //$$         return 1.0F;
    //$$     }
    //$$ }
    //$$
    //#endif
    // ---- what Lilliput adds to the look a held item has anyway (the fishing line, D442) -----------------------

    /**
     * What a held stack is drawn at on top of the look Gulliver (or vanilla, without Gulliver) gives an item in this
     * body's hand: this mod's factor with Gulliver's own factor undone, 1 for a normal item in a normal hand and 0
     * for one it can't hold. The fishing line's start moves with it (D442).
     */
    public static float onLook(net.minecraft.world.entity.LivingEntity body, ItemStack stack, boolean firstPerson, boolean rightHand) {
        ItemDisplayContext context = firstPerson
                ? (rightHand ? ItemDisplayContext.FIRST_PERSON_RIGHT_HAND : ItemDisplayContext.FIRST_PERSON_LEFT_HAND)
                : (rightHand ? ItemDisplayContext.THIRD_PERSON_RIGHT_HAND : ItemDisplayContext.THIRD_PERSON_LEFT_HAND);
        // first person: factor() already undoes Gulliver's factor for the local player
        float f = factor(context, stack, body);
        if (!firstPerson && enabled && gulliver()) {
            float m = drawnSize(body);
            f *= ItemDrawLaw.undo(gulliverClassic(), m, ItemDrawLaw.gulliverThirdPerson(m));
        }
        return f;
    }

    /** Gulliver's own first-person factor for this body's held items (1 without Gulliver or with its proportional look). */
    public static float gulliverFirstPersonLook(Entity body) {
        if (!gulliver() || !gulliverClassic()) return 1.0F;
        float m = drawnSize(body);
        return m == 1.0F ? 1.0F : gulliverFirstPerson(m);
    }

    /**
     * What moves the start of this player's fishing line to the tip of the rod as it is drawn (D442): third person, what
     * to add to vanilla's point (world x, y, z); first person, to vanilla's point of the screen (across, up). Vanilla and
     * Gulliver keep their own parts (D443).
     */
    public static double[] lineShift(net.minecraft.world.entity.player.Player owner, float partialTicks) {
        //#if MC >= 1.21.2
        net.minecraft.world.entity.HumanoidArm arm = net.minecraft.client.renderer.entity.FishingHookRenderer.getHoldingArm(owner);
        //#else
        //$$ net.minecraft.world.entity.HumanoidArm arm = owner.getMainHandItem().getItem() instanceof net.minecraft.world.item.FishingRodItem
        //$$         ? owner.getMainArm() : owner.getMainArm().getOpposite();
        //#endif
        ItemStack rod = arm == owner.getMainArm() ? owner.getMainHandItem() : owner.getOffhandItem();
        boolean right = arm == net.minecraft.world.entity.HumanoidArm.RIGHT;
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.getCameraType().isFirstPerson() && owner == mc.player) {
            double k = gulliverFirstPersonLook(owner), q = onLook(owner, rod, true, right);
            //#if MC < 1.20.5
            //$$ // Gulliver leaves vanilla's line alone there: its own look of the rod is this mod's to follow too
            //$$ q *= k;
            //$$ k = 1.0D;
            //#endif
            double aspect = mc.getWindow().getHeight() > 0 ? (double) mc.getWindow().getWidth() / mc.getWindow().getHeight() : 1.0D;
            double[] d = ScaledFishingLine.firstPerson(k, q, right ? 1.0D : -1.0D, aspect);
            return new double[] {0.0D, 0.0D, 0.0D, d[0], d[1]};
        }
        double yaw = net.minecraft.util.Mth.lerp(partialTicks, owner.yBodyRotO, owner.yBodyRot) * (Math.PI / 180.0D), q = onLook(owner, rod, false, right);
        //#if MC >= 1.20.5
        double[] d = ScaledFishingLine.thirdPerson(q, owner.getScale(), yaw);
        //#else
        //$$ // Gulliver leaves vanilla's line alone there, so the body's part is this mod's to do too (1 without Gulliver)
        //$$ float size = drawnSize(owner);
        //$$ double look = gulliverClassic() && size != 1.0F ? ItemDrawLaw.gulliverThirdPerson(size) : 1.0D;
        //$$ double[] d = ScaledFishingLine.thirdPersonWhole(size, look * q, right ? 1.0D : -1.0D, owner.isCrouching() ? -0.1875D : 0.0D, yaw);
        //#endif
        return new double[] {d[0], d[1], d[2], 0.0D, 0.0D};
    }

    // ---- inventory badge (D262) ---------------------------------------------

    /**
     * Draws the scale badge in the lower-left corner of an item slot at (x, y). An item too big for the player
     * to hold (more than 8 times its size, D310) gets a red shade over the slot, even with badges off, and a red
     * badge ("1" for a normal item; D315).
     */
    public static void badge(GuiGraphicsExtractor g, Font font, ItemStack stack, int x, int y) {
        if (stack.isEmpty()) return;
        net.minecraft.client.player.LocalPlayer player = Minecraft.getInstance().player;
        boolean tooBig = enabled && player != null && !gulliverblocks.item.ItemLaws.canHold(player, stack);
        if (tooBig) g.fill(x, y, x + 16, y + 16, ItemDrawLaw.TOO_BIG_TINT);
        if (!GBConfig.INSTANCE.scaleBadges) return;
        int k = ItemScale.of(stack);
        if (k == 0 && !tooBig) return;
        if (ItemCheck.ENABLED && k != 0) ItemCheck.badgeDrawn(k);
        String text = ItemDrawLaw.badge(k, tooBig);
        int color = ItemDrawLaw.badgeColor(k, tooBig);
        float s = ItemDrawLaw.badgeScale(k);
        //#if MC >= 1.21.2
        Matrix3x2fStack pose = g.pose();
        pose.pushMatrix();
        // Same row as the count text (lower right), mirrored to the left edge; a half-size badge keeps the bottom line.
        pose.translate(x, y + 17.0F - 8.0F * s);
        if (s != 1.0F) pose.scale(s, s);
        g.text(font, text, 0, 0, color, true);
        pose.popMatrix();
        //#else
        //$$ com.mojang.blaze3d.vertex.PoseStack pose = g.pose();
        //$$ pose.pushPose();
        //$$ // Same row as the count text (lower right), mirrored to the left edge; a half-size badge keeps the bottom line.
        //$$ // Above the item (z 200, as vanilla's count text).
        //$$ pose.translate(x, y + 17.0F - 8.0F * s, 200.0F);
        //$$ if (s != 1.0F) pose.scale(s, s, 1.0F);
        //$$ g.text(font, text, 0, 0, color, true);
        //$$ pose.popPose();
        //#endif
    }
}
