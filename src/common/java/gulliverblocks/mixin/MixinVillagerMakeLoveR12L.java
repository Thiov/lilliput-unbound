package gulliverblocks.mixin;

import gulliverblocks.frame.ScaleFrame;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.life.Breeding;
import gulliverblocks.life.FrameBehaviors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.behavior.VillagerMakeLove;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

/**
 * Villagers of a lattice have children of their lattice in beds of their lattice (round 12, D434, D437).
 *
 * <p>The child is born at the parents' lattice ({@code breed}). The free bed vanilla looks for before a birth is a
 * point of interest, so for framed villagers the search runs in their frame, as their other bed and workplace
 * behaviours do (the POI bridge, D135-D138): it finds and claims a bed of their lattice within vanilla's 48 of their
 * blocks, and the child's home is that bed (a lattice-level position, as a framed villager's home memory always is).
 * The birth itself stays in the world, where the parents are.
 */
@Mixin(VillagerMakeLove.class)
public abstract class MixinVillagerMakeLoveR12L {
    @Inject(method = "breed", at = @At("HEAD"))
    private void gb$r12lChildBegin(ServerLevel level, Villager source, Villager target, CallbackInfoReturnable<Optional<Villager>> cir) {
        Breeding.beginParents(source, target);
    }

    @Inject(method = "breed", at = @At("RETURN"))
    private void gb$r12lChildEnd(ServerLevel level, Villager source, Villager target, CallbackInfoReturnable<Optional<Villager>> cir) {
        Breeding.end();
    }

    @Inject(method = "tryToGiveBirth", at = @At("HEAD"), cancellable = true)
    private void gb$r12lFramedBirth(ServerLevel level, Villager body, Villager target, CallbackInfo ci) {
        if (!FrameBehaviors.framedBody(level, body)) return;
        VillagerMakeLoveInvokerR12L self = (VillagerMakeLoveInvokerR12L) (Object) this;
        LatticeLevel l = FrameBehaviors.enter(body);
        if (l == null) return;
        Optional<BlockPos> bed;
        LatticeLevel before = FrameBehaviors.swap(l);
        try {
            bed = self.gb$r12lTakeVacantBed(l, body);
        } finally {
            FrameBehaviors.swap(before);
            ScaleFrame.exit(body);
        }
        ci.cancel();
        if (bed.isEmpty()) {
            level.broadcastEntityEvent(target, (byte) 13);
            level.broadcastEntityEvent(body, (byte) 13);
            return;
        }
        Optional<Villager> child = self.gb$r12lBreed(level, body, target);
        if (child.isPresent()) child.get().getBrain().setMemory(MemoryModuleType.HOME, GlobalPos.of(l.dimension(), bed.get()));
        else l.getPoiManager().release(bed.get());
    }
}
