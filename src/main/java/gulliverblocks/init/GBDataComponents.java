package gulliverblocks.init;

import gulliverblocks.GulliverBlocks;
import gulliverblocks.item.ScaledBlockData;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;

public final class GBDataComponents {
    private GBDataComponents() {}

    public static final DataComponentType<ScaledBlockData> SCALED_BLOCK = register("scaled_block",
            DataComponentType.<ScaledBlockData>builder()
                    .persistent(ScaledBlockData.CODEC)
                    .networkSynchronized(ScaledBlockData.STREAM_CODEC)
                    .build());

    private static <T> DataComponentType<T> register(String name, DataComponentType<T> type) {
        ResourceKey<DataComponentType<?>> key = ResourceKey.create(
                BuiltInRegistries.DATA_COMPONENT_TYPE.key(), GulliverBlocks.id(name));
        return Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, key, type);
    }

    public static void init() {
    }
}
