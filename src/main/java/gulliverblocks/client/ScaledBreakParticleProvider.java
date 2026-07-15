package gulliverblocks.client;

import gulliverblocks.common.ScaledBlockParticleOption;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.TerrainParticle;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Builds a vanilla block-crumble particle from the block's own texture, then
 * scales it to the block's size — big blocks throw large shards, micro blocks
 * tiny specks. Mirrors vanilla {@code TerrainParticle.createTerrainParticle}'s
 * air/piston guard so odd states never crash the engine.
 */
public class ScaledBreakParticleProvider implements ParticleProvider<ScaledBlockParticleOption> {

    @Override
    public Particle createParticle(ScaledBlockParticleOption options, ClientLevel level,
                                   double x, double y, double z,
                                   double xd, double yd, double zd, RandomSource random) {
        BlockState st = options.state();
        if (st.isAir() || st.is(Blocks.MOVING_PISTON) || !st.shouldSpawnTerrainParticles()) {
            return null;
        }
        TerrainParticle particle = new TerrainParticle(level, x, y, z, xd, yd, zd, st);
        particle.scale(options.scale());
        return particle;
    }
}
