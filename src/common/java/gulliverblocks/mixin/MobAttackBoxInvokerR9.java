//#if MC < 1.21.11 && MC >= 1.20.5
//$$ package gulliverblocks.mixin;
//$$
//$$ import net.minecraft.world.entity.Mob;
//$$ import net.minecraft.world.phys.AABB;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.gen.Invoker;
//$$
//$$ /** 1.21.10: a mob's melee box (no reach argument before 1.21.11, D404). */
//$$ @Mixin(Mob.class)
//$$ public interface MobAttackBoxInvokerR9 {
//$$     @Invoker("getAttackBoundingBox")
//$$     AABB gb$r9AttackBox();
//$$ }
//#endif
