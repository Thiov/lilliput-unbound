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
    /** The Gulliver Press (DESIGN.md 11.4). */
    public static Block PRESS;

    private GBBlocks() {}

    /** Creates and registers the blocks through the loader's registration callback. */
    public static void register(BiConsumer<Identifier, Block> registrar) {
        SPLIT = marker("split", true, registrar);
        COVER = marker("cover", false, registrar);
        Identifier press = GulliverBlocks.id("press");
        PRESS = new gulliverblocks.block.GulliverPressBlock(BlockBehaviour.Properties.of()
                //#if MC >= 1.21.2
                .setId(ResourceKey.create(Registries.BLOCK, press))
                //#else
                //$$
                //#endif
                .mapColor(net.minecraft.world.level.material.MapColor.METAL)
                .strength(3.5F)
                .requiresCorrectToolForDrops()
                .sound(net.minecraft.world.level.block.SoundType.METAL));
        registrar.accept(press, PRESS);
    }

    private static Block marker(String name, boolean split, BiConsumer<Identifier, Block> registrar) {
        Identifier id = GulliverBlocks.id(name);
        Block block = new LatticeMarkerBlock(BlockBehaviour.Properties.of()
                //#if MC >= 1.21.2
                .setId(ResourceKey.create(Registries.BLOCK, id))
                //#else
                //$$
                //#endif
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
