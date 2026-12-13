package gulliverblocks.mixin.client;

import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.BrushItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Vanilla's brush dust, drawn on a lattice's level (D533). */
@Mixin(BrushItem.class)
public interface BrushItemAccessorR13 {
    @Invoker("spawnDustParticles")
    void gb$r13Dust(Level level, BlockHitResult hit, BlockState state, Vec3 view, HumanoidArm arm);
}
