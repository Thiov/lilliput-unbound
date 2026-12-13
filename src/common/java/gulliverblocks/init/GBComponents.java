package gulliverblocks.init;

import com.mojang.serialization.Codec;
import gulliverblocks.GulliverBlocks;
import net.minecraft.core.component.DataComponentType;
//#if MC >= 1.20.5
import net.minecraft.network.codec.ByteBufCodecs;
//#endif
import net.minecraft.resources.Identifier;

import java.util.function.BiConsumer;

public final class GBComponents {
    /** Lattice of an item stack (DESIGN.md 10.1); absent = 0. */
    public static DataComponentType<Integer> SCALE;
    /** What is left of a bitten food or potion (DESIGN.md 10.3), 0..1; absent = 1. */
    public static DataComponentType<Float> PORTION;
    /** What a Lattice Wand carries (DESIGN.md 25.1, D303). */
    public static DataComponentType<gulliverblocks.item.WandState> WAND;

    private GBComponents() {}

    public static void register(BiConsumer<Identifier, DataComponentType<?>> registrar) {
        SCALE = DataComponentType.<Integer>builder().persistent(Codec.intRange(-8, 8)).networkSynchronized(ByteBufCodecs.VAR_INT).build();
        registrar.accept(GulliverBlocks.id("scale"), SCALE);
        PORTION = DataComponentType.<Float>builder().persistent(Codec.floatRange(0.0F, 1.0F)).networkSynchronized(ByteBufCodecs.FLOAT).build();
        registrar.accept(GulliverBlocks.id("portion"), PORTION);
        WAND = DataComponentType.<gulliverblocks.item.WandState>builder().persistent(gulliverblocks.item.WandState.CODEC)
                .networkSynchronized(ByteBufCodecs.fromCodec(gulliverblocks.item.WandState.CODEC)).build();
        registrar.accept(GulliverBlocks.id("wand"), WAND);
    }
}
