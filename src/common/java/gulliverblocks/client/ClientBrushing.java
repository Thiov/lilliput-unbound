package gulliverblocks.client;

import gulliverblocks.hands.LatticeBlockHitResult;
import gulliverblocks.matter.Brushing;
import gulliverblocks.mixin.client.BrushItemAccessorR13;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BrushItem;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The local player's brush on a scaled block (D533): vanilla's own tick would ask the world for the block and find a
 * marker (no dust, the sound of nothing in particular) or nothing at all, and stop. The dust is the block's, at its
 * size; the sound is the server's.
 */
public final class ClientBrushing implements Brushing.Client {
    /** Dust bursts drawn so far (the item check). */
    public static int bursts;

    @Override
    public boolean tick(BrushItem item, LivingEntity user, int remaining) {
        Minecraft mc = Minecraft.getInstance();
        if (remaining < 0 || user != mc.player || !(mc.hitResult instanceof LatticeBlockHitResult hit)) return false;
        LatticeTargeting.Where w = LatticeTargeting.where(hit.cell());
        if (w == null || w.transform() == null) return false;
        if ((200 - remaining + 1) % 10 != 5) return true;
        BlockState state = w.state();
        if (state.isAir() || state.getRenderShape() == RenderShape.INVISIBLE) return true;
        HumanoidArm arm = user.getUsedItemHand() == InteractionHand.MAIN_HAND ? mc.player.getMainArm() : mc.player.getMainArm().getOpposite();
        Vec3 at = hit.getLocation();
        Vec3 in = new Vec3(w.transform().toLevelX(at.x), w.transform().toLevelY(at.y), w.transform().toLevelZ(at.z));
        ((BrushItemAccessorR13) item).gb$r13Dust(w.level(), new BlockHitResult(in, hit.getDirection(), w.pos(), hit.isInside()), state,
                user.getViewVector(0.0F), arm);
        bursts++;
        return true;
    }
}
