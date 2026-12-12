//#if MC >= 1.21.2
package gulliverblocks.mixin;

import net.minecraft.world.entity.item.PrimedTnt;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** An exported TNT's power in world units (DESIGN.md 8.5). */
@Mixin(PrimedTnt.class)
public interface PrimedTntAccessor {
    @Accessor("explosionPower")
    float gb$power();

    @Accessor("explosionPower")
    void gb$setPower(float power);
}
//#endif
