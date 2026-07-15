package gulliverblocks.common;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import gulliverblocks.init.GBParticles;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A block break/crumble particle carrying its own SIZE, so a scaled block can
 * throw texture chunks that read at the right size for its scale — big blocks
 * hurl a few large shards, micro blocks puff a handful of tiny ones — instead
 * of the fixed-size cloud vanilla {@code BlockParticleOption} always makes.
 */
public record ScaledBlockParticleOption(BlockState state, float scale) implements ParticleOptions {

    public static final MapCodec<ScaledBlockParticleOption> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            BlockState.CODEC.fieldOf("block_state").forGetter(ScaledBlockParticleOption::state),
            com.mojang.serialization.Codec.FLOAT.fieldOf("scale").forGetter(ScaledBlockParticleOption::scale)
    ).apply(i, ScaledBlockParticleOption::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, ScaledBlockParticleOption> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.idMapper(Block.BLOCK_STATE_REGISTRY), ScaledBlockParticleOption::state,
                    ByteBufCodecs.FLOAT, ScaledBlockParticleOption::scale,
                    ScaledBlockParticleOption::new);

    @Override
    public ParticleType<?> getType() {
        return GBParticles.SCALED_BREAK;
    }
}
