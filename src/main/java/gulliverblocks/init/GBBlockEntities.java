package gulliverblocks.init;

import gulliverblocks.GulliverBlocks;
import gulliverblocks.block.BigBlockEntity;
import gulliverblocks.block.MicroHostBlockEntity;
import java.util.Set;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;

public final class GBBlockEntities {
    private GBBlockEntities() {}

    public static final BlockEntityType<MicroHostBlockEntity> MICRO_HOST = register("micro_host",
            new BlockEntityType<>(MicroHostBlockEntity::new, Set.of(GBBlocks.MICRO_HOST)));

    public static final BlockEntityType<BigBlockEntity> BIG_BLOCK = register("big_block",
            new BlockEntityType<>(BigBlockEntity::new, Set.of(GBBlocks.BIG_BLOCK)));

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static <T extends BlockEntity> BlockEntityType<T> register(String name,
                                                                       BlockEntityType<T> type) {
        ResourceKey<BlockEntityType<?>> key = ResourceKey.create(
                BuiltInRegistries.BLOCK_ENTITY_TYPE.key(), GulliverBlocks.id(name));
        return Registry.register((Registry) BuiltInRegistries.BLOCK_ENTITY_TYPE, key, type);
    }

    public static void init() {
    }
}
