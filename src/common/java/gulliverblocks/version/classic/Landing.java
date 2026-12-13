//#if MC < 1.20.5
//$$ package gulliverblocks.version.classic;
//$$
//$$ import gulliverblocks.frame.ScaleFrame;
//$$ import gulliverblocks.lattice.LatticeLevel;
//$$ import net.minecraft.core.BlockPos;
//$$ import net.minecraft.world.entity.projectile.DragonFireball;
//$$ import net.minecraft.world.entity.projectile.Projectile;
//$$ import net.minecraft.world.entity.projectile.ThrownEnderpearl;
//$$ import net.minecraft.world.entity.projectile.ThrownPotion;
//$$ import net.minecraft.world.phys.BlockHitResult;
//$$ import net.minecraft.world.phys.EntityHitResult;
//$$ import net.minecraft.world.phys.HitResult;
//$$ import net.minecraft.world.phys.Vec3;
//$$
//$$ import java.util.function.Consumer;
//$$
//$$ /** {@code MixinProjectileFrame.gb$p3cLandInWorld} before 1.20.5, where every projectile calls its own onHit in its tick. */
//$$ public final class Landing {
//$$     private Landing() {}
//$$
//$$     public static void land(Projectile self, HitResult hit, Consumer<HitResult> onHit) {
//$$         ScaleFrame.State s = ScaleFrame.activeFrame(self);
//$$         LatticeLevel l = s == null ? null : s.frameLevel();
//$$         if (l == null || !(self instanceof ThrownEnderpearl || self instanceof ThrownPotion || self instanceof DragonFireball)) {
//$$             onHit.accept(hit);
//$$             return;
//$$         }
//$$         Vec3 at = ScaleFrame.toWorld(l, hit.getLocation());
//$$         HitResult world;
//$$         if (hit instanceof EntityHitResult e) world = new EntityHitResult(e.getEntity(), at);
//$$         else if (hit instanceof BlockHitResult b)
//$$             world = new BlockHitResult(at, b.getDirection(), BlockPos.containing(ScaleFrame.toWorld(l, Vec3.atCenterOf(b.getBlockPos()))), b.isInside());
//$$         else world = hit;
//$$         ScaleFrame.outside(self, () -> onHit.accept(world));
//$$     }
//$$ }
//#endif
