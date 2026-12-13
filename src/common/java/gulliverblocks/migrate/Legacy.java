package gulliverblocks.migrate;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import gulliverblocks.init.GBComponents;
import gulliverblocks.init.GBItems;
import net.minecraft.core.Holder;
//#if MC >= 1.20.5
import net.minecraft.core.component.DataComponentMap;
//#endif
//#if MC >= 1.20.5
import net.minecraft.core.component.DataComponentPatch;
//#endif
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import org.jspecify.annotations.Nullable;

import java.util.function.BiConsumer;

/**
 * What Lilliput Unbound 1.x (mod id {@code gulliverblocks}) left in saves,
 * kept readable (DESIGN.md 18, D23): its two items and its item component
 * are registered under their old ids, so a saved stack still decodes, and
 * every decoded stack is turned into today's item on the spot
 * ({@code MixinItemStackLegacy}): a scaled block item becomes the block's
 * own item with the scale component, the resizing wand the Lattice Wand.
 * The old blocks are not registered: their cells load as air and their
 * block entities are converted by {@link Migration}.
 */
public final class Legacy {
    /** The 1.x mod id (2.x is {@code lilliput_unbound}). */
    public static final String NAMESPACE = "gulliverblocks";
    public static final String MICRO_HOST = NAMESPACE + ":micro_host";
    public static final String BIG_BLOCK = NAMESPACE + ":big_block";

    /** 1.x's one item for every scaled block; never obtainable in 2.x. */
    public static Item SCALED_BLOCK;
    /** 1.x's wand. */
    public static Item RESIZING_WAND;
    /** 1.x's item component: which block, at which power-of-two step (-3..3). */
    public static DataComponentType<ScaledBlock> SCALED_BLOCK_DATA;

    private Legacy() {}

    public record ScaledBlock(Identifier block, int step) {
        public static final Codec<ScaledBlock> CODEC = RecordCodecBuilder.create(i -> i.group(
                Identifier.CODEC.fieldOf("block").forGetter(ScaledBlock::block),
                Codec.INT.fieldOf("step").forGetter(ScaledBlock::step)
        ).apply(i, ScaledBlock::new));
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(NAMESPACE, path);
    }

    public static void registerItems(BiConsumer<Identifier, Item> registrar) {
        SCALED_BLOCK = item("scaled_block", registrar);
        RESIZING_WAND = item("resizing_wand", registrar);
    }

    private static Item item(String name, BiConsumer<Identifier, Item> registrar) {
        Identifier id = id(name);
        //#if MC >= 1.21.2
        Item item = new Item(new Item.Properties().setId(ResourceKey.create(Registries.ITEM, id)));
        //#else
        //$$ Item item = new Item(new Item.Properties());
        //#endif
        registrar.accept(id, item);
        return item;
    }

    public static void registerComponents(BiConsumer<Identifier, DataComponentType<?>> registrar) {
        // Saved only: a 1.x stack never reaches a client, it is converted when it is decoded.
        SCALED_BLOCK_DATA = DataComponentType.<ScaledBlock>builder().persistent(ScaledBlock.CODEC).build();
        registrar.accept(id("scaled_block"), SCALED_BLOCK_DATA);
    }

    // ------------------------------------------------------------------ stacks

    //#if MC >= 1.20.5
    private static @Nullable ScaledBlock data(DataComponentPatch patch) {
        //#if MC >= 26.1
        return SCALED_BLOCK_DATA == null ? null : patch.get(DataComponentMap.EMPTY, SCALED_BLOCK_DATA);
        //#else
        //$$ if (SCALED_BLOCK_DATA == null) return null;
        //$$ java.util.Optional<? extends ScaledBlock> data = patch.get(SCALED_BLOCK_DATA);
        //$$ return data == null ? null : data.orElse(null);
        //#endif
    }

    /** The item a decoded stack really is: 1.x items become their 2.x item, everything else stays. */
    public static Holder<Item> item(Holder<Item> item, DataComponentPatch patch) {
        if (SCALED_BLOCK == null || !item.isBound()) return item;
        Item value = item.value();
        if (value == RESIZING_WAND) return BuiltInRegistries.ITEM.wrapAsHolder(GBItems.LATTICE_WAND);
        if (value != SCALED_BLOCK) return item;
        ScaledBlock data = data(patch);
        return BuiltInRegistries.ITEM.wrapAsHolder(data == null ? Items.AIR : itemOf(BuiltInRegistries.BLOCK.getValue(data.block())));
    }
    //#else
    //$$ /** What a stack read from a save really is: 1.x items become their 2.x item (with the scale stamp), everything else stays. */
    //$$ public static net.minecraft.world.item.ItemStack convert(net.minecraft.world.item.ItemStack read) {
    //$$     if (SCALED_BLOCK == null || !read.is(SCALED_BLOCK) && !read.is(RESIZING_WAND)) return read;
    //$$     if (read.is(RESIZING_WAND)) return new net.minecraft.world.item.ItemStack(GBItems.LATTICE_WAND, read.getCount());
    //$$     ScaledBlock data = SCALED_BLOCK_DATA.get(read);
    //$$     Item item = data == null ? Items.AIR : itemOf(BuiltInRegistries.BLOCK.getValue(data.block()));
    //$$     if (item == Items.AIR) return net.minecraft.world.item.ItemStack.EMPTY;
    //$$     net.minecraft.world.item.ItemStack stack = new net.minecraft.world.item.ItemStack(item, read.getCount());
    //$$     int k = Math.max(-8, Math.min(8, data.step()));
    //$$     if (k != 0) stack.set(GBComponents.SCALE, k);
    //$$     return stack;
    //$$ }
    //#endif

    /**
     * The item that stands for a block: its own item; for a fluid block its
     * bucket (1.x had scaled water and lava "blocks" as items, D175); air when
     * the block has neither (or is gone with its mod).
     */
    public static Item itemOf(Block block) {
        Item item = block.asItem();
        if (item == Items.AIR && block instanceof LiquidBlock) item = block.defaultBlockState().getFluidState().getType().getBucket();
        return item;
    }

    //#if MC >= 1.20.5
    /** The scale (lattice) a decoded 1.x scaled block stack carries, or null when the patch isn't one. */
    public static @Nullable Integer scale(DataComponentPatch patch) {
        ScaledBlock data = data(patch);
        return data == null ? null : Math.max(-8, Math.min(8, data.step()));
    }
    //#endif

    /** A 1.x scaled block stack as 1.x saved it (fixtures and tests; built without the converting constructor). */
    public static net.minecraft.world.item.ItemStack legacyStack(Identifier block, int step, int count) {
        net.minecraft.world.item.ItemStack stack = new net.minecraft.world.item.ItemStack(SCALED_BLOCK, count);
        stack.set(SCALED_BLOCK_DATA, new ScaledBlock(block, step));
        return stack;
    }

    static boolean hasScale() {
        return GBComponents.SCALE != null;
    }
}
