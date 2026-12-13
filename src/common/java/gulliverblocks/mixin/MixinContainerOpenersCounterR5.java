//#if MC >= 1.20.5
package gulliverblocks.mixin;

import gulliverblocks.lattice.LatticeLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ContainerUser;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.ContainerOpenersCounter;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Who has a lattice container open (D280): vanilla rechecks every 5 ticks by looking for players
 * around the container in its own level, and a lattice level never holds players, so a scaled chest's lid
 * closed while its menu was open and the count went wrong when the menu closed (owner, play-test 3). The
 * search runs in the world around the container's world position instead (chests, barrels, copper golems).
 */
@Mixin(ContainerOpenersCounter.class)
public abstract class MixinContainerOpenersCounterR5 {
    @Shadow
    private double maxInteractionRange;

    //#if MC < 1.21.2
    //$$ @Shadow
    //$$ protected abstract boolean isOwnContainer(net.minecraft.world.entity.player.Player player);
    //$$
    //#endif

    //#if MC >= 1.21.2
    @Inject(method = "getEntitiesWithContainerOpen", at = @At("HEAD"), cancellable = true)
    //#else
    //$$ @Inject(method = "getPlayersWithContainerOpen", at = @At("HEAD"), cancellable = true)
    //#endif
    private void gb$r5LatticeOpeners(Level level, BlockPos pos, CallbackInfoReturnable<List<ContainerUser>> cir) {
        if (!(level instanceof LatticeLevel l)) return;
        double s = Math.scalb(1.0D, l.lattice());
        double x = l.toAbsX(pos.getX()) * s, y = l.geometry().toAbsY(pos.getY()) * s, z = l.toAbsZ(pos.getZ()) * s;
        double range = (this.maxInteractionRange + 4.0D) * Math.max(1.0D, s);
        AABB box = new AABB(x, y, z, x + s, y + s, z + s).inflate(range);
        //#if MC >= 1.21.2
        cir.setReturnValue(l.parent().getEntities((Entity) null, box, e -> e instanceof ContainerUser u && !u.getLivingEntity().isSpectator()
                        && u.hasContainerOpen((ContainerOpenersCounter) (Object) this, pos))
                .stream().map(e -> (ContainerUser) e).collect(Collectors.toList()));
        //#else
        //$$ // before 1.21.9 the openers are players whose menu is this container's
        //$$ cir.setReturnValue(l.parent().getEntities((Entity) null, box, e -> e instanceof net.minecraft.world.entity.player.Player u && !u.isSpectator()
        //$$                 && isOwnContainer(u))
        //$$         .stream().map(e -> (net.minecraft.world.entity.player.Player) e).collect(Collectors.toList()));
        //#endif
    }
}
//#endif
