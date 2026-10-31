package gulliverblocks.init;

import gulliverblocks.GulliverBlocks;
import gulliverblocks.block.LatticeMarkerBlock;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;

import java.util.function.BiConsumer;

public final class GBBlocks {
    public static Block SPLIT;
    public static Block COVER;

    private GBBlocks() {}

    /** Creates and registers the blocks through the loader's registration callback. */
    public static void register(BiConsumer<Identifier, Block> registrar) {
        SPLIT = marker("split", true, registrar);
        COVER = marker("cover", false, registrar);
    }

    private static Block marker(String name, boolean split, BiConsumer<Identifier, Block> registrar) {
        Identifier id = GulliverBlocks.id(name);
        Block block = new LatticeMarkerBlock(BlockBehaviour.Properties.of()
                .setId(ResourceKey.create(Registries.BLOCK, id))
                .strength(-1.0F, 3600000.8F)
                .noLootTable()
                .noOcclusion()
                .noTerrainParticles()
                .isValidSpawn((state, level, pos, type) -> false)
                .isRedstoneConductor((state, level, pos) -> false)
                .isSuffocating((state, level, pos) -> false)
                .dynamicShape()
                .lightLevel(state -> state.getValue(LatticeMarkerBlock.LIGHT))
                // Split cells can be pushed and pulled as rigid groups when their content allows it (PistonMatter, P5).
                .pushReaction(split ? PushReaction.PUSH_PULL : PushReaction.IMMOVEABLE), split);
        registrar.accept(id, block);
        return block;
    }

    public static BlockState split() {
        return SPLIT.defaultBlockState();
    }

    public static BlockState cover() {
        return COVER.defaultBlockState();
    }
}
