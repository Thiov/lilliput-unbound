package gulliverblocks.compat.jade;

import gulliverblocks.client.LatticeTargeting;
import gulliverblocks.hands.LatticeBlockHitResult;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;

/**
 * Jade (DESIGN.md 17: tooltips via the lattice hit result). When the
 * crosshair is on a block of a lattice, Jade is handed that block: the
 * client lattice level, the block's position there, its state and block
 * entity. Without this Jade reads the player's world at the lattice
 * position, which is some unrelated block.
 *
 * The tooltip is built from what the client knows (name, mod, harvest
 * tool, block entity data the client has); Jade's server data is switched
 * off for these blocks, because the server would look the position up in
 * the player's world.
 *
 * Loaded by Jade only: through the "jade" entrypoint on Fabric and the
 * annotation on NeoForge. Compiled against Jade 26.3.5; not run in a
 * client so far (docs/status/R4-compat.md).
 */
@WailaPlugin
public class GBJadePlugin implements IWailaPlugin {
    @Override
    public void registerClient(IWailaClientRegistration registration) {
        registration.addRayTraceCallback((hit, accessor, original) -> {
            // Jade casts its own ray through the player's world; the crosshair's hit (refined through the
            // lattices by MixinMinecraftTargeting) says whether a lattice block is nearer.
            Minecraft mc = Minecraft.getInstance();
            if (!(mc.hitResult instanceof LatticeBlockHitResult lattice) || lattice.cell().k() == 0) return accessor;
            LatticeTargeting.Where where = LatticeTargeting.where(lattice.cell());
            if (where == null || mc.player == null) return null;
            BlockState state = where.state();
            if (state.isAir()) return null;
            BlockHitResult inLevel = new BlockHitResult(lattice.getLocation(), lattice.getDirection(), where.pos(), lattice.isInside());
            return registration.blockAccessor()
                    .level(where.level())
                    .player(mc.player)
                    .hit(inLevel)
                    .blockState(state)
                    .blockEntity(() -> where.level().getBlockEntity(where.pos()))
                    .serverConnected(false)
                    .showDetails(accessor != null && accessor.showDetails())
                    .build();
        });
    }
}
