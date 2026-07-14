package gulliverblocks.item;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;

/** Item component: which block this scaled item contains, and at which power-of-two step. */
public record ScaledBlockData(Identifier blockId, int step) {

    public static final Codec<ScaledBlockData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Identifier.CODEC.fieldOf("block").forGetter(ScaledBlockData::blockId),
            Codec.INT.fieldOf("step").forGetter(ScaledBlockData::step)
    ).apply(i, ScaledBlockData::new));

    public static final StreamCodec<ByteBuf, ScaledBlockData> STREAM_CODEC = StreamCodec.composite(
            Identifier.STREAM_CODEC, ScaledBlockData::blockId,
            ByteBufCodecs.VAR_INT, ScaledBlockData::step,
            ScaledBlockData::new);

    public Block block() {
        return BuiltInRegistries.BLOCK.getValue(blockId);
    }
}
