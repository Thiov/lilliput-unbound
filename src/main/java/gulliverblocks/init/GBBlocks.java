package gulliverblocks.init;

import gulliverblocks.GulliverBlocks;
import gulliverblocks.block.BigBlock;
import gulliverblocks.block.MicroHostBlock;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;

public final class GBBlocks {
    private GBBlocks() {}

    /** Generic step/hit sounds; break & place are played manually with the real scaled pitch. */
    private static final SoundType MICRO_SOUND = new SoundType(0.7F, 1.6F,
            SoundEvents.STONE_BREAK, SoundEvents.STONE_STEP, SoundEvents.STONE_PLACE,
            SoundEvents.STONE_HIT, SoundEvents.STONE_FALL);
    private static final SoundType BIG_SOUND = new SoundType(1.1F, 0.55F,
            SoundEvents.STONE_BREAK, SoundEvents.STONE_STEP, SoundEvents.STONE_PLACE,
            SoundEvents.STONE_HIT, SoundEvents.STONE_FALL);

    public static final MicroHostBlock MICRO_HOST = register("micro_host",
            props -> new MicroHostBlock(props
                    .strength(1.0F, 6.0F)
                    .noOcclusion()
                    .dynamicShape()
                    .pushReaction(PushReaction.BLOCK)
                    .sound(MICRO_SOUND)
                    .randomTicks()
                    .lightLevel(state -> state.getValue(MicroHostBlock.LIGHT))));

    public static final BigBlock BIG_BLOCK = register("big_block",
            props -> new BigBlock(props
                    .strength(4.0F, 12.0F)
                    .noOcclusion()
                    .dynamicShape()
                    .pushReaction(PushReaction.BLOCK)
                    .sound(BIG_SOUND)
                    // The collision full-block flag is cached with an empty world (BE
                    // absent) so it defaults to TRUE, which would suffocate you and
                    // black out the screen while walking through an OPEN big gate/door.
                    // Delegate these LIVE predicates to the contained block instead.
                    .isSuffocating((s, l, p) -> {
                        gulliverblocks.block.BigBlockEntity be = BigBlock.cell(l, p);
                        return be != null && be.getContained().isSuffocating(l, be.masterPos());
                    })
                    .isViewBlocking((s, l, p) -> {
                        gulliverblocks.block.BigBlockEntity be = BigBlock.cell(l, p);
                        return be != null && be.getContained().isViewBlocking(l, be.masterPos());
                    })
                    .lightLevel(state -> state.getValue(BigBlock.LIGHT))));

    private static <T extends Block> T register(String name,
            java.util.function.Function<BlockBehaviour.Properties, T> factory) {
        ResourceKey<Block> key = ResourceKey.create(BuiltInRegistries.BLOCK.key(),
                GulliverBlocks.id(name));
        return Registry.register(BuiltInRegistries.BLOCK, key,
                factory.apply(BlockBehaviour.Properties.of().setId(key)));
    }

    public static void init() {
        // class-loading performs the registrations
    }
}
