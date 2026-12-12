package gulliverblocks.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.behavior.VillagerMakeLove;
import net.minecraft.world.entity.npc.villager.Villager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.Optional;

/** Round 12 life: vanilla's villager birth, called from the self-test and from the framed bed search (D437). */
@Mixin(VillagerMakeLove.class)
public interface VillagerMakeLoveInvokerR12L {
    @Invoker("breed")
    Optional<Villager> gb$r12lBreed(ServerLevel level, Villager source, Villager target);

    @Invoker("takeVacantBed")
    Optional<BlockPos> gb$r12lTakeVacantBed(ServerLevel level, Villager body);

    @Invoker("tryToGiveBirth")
    void gb$r12lTryToGiveBirth(ServerLevel level, Villager body, Villager target);
}
