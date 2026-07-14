package gulliverblocks.init;

import gulliverblocks.GulliverBlocks;
import gulliverblocks.item.ResizingWandItem;
import gulliverblocks.item.ScaledBlockItem;
import java.util.function.Function;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;

public final class GBItems {
    private GBItems() {}

    public static final ResizingWandItem RESIZING_WAND = register("resizing_wand",
            props -> new ResizingWandItem(props.stacksTo(1)));

    public static final ScaledBlockItem SCALED_BLOCK = register("scaled_block",
            props -> new ScaledBlockItem(props.stacksTo(64)));

    private static <T extends Item> T register(String name, Function<Item.Properties, T> factory) {
        ResourceKey<Item> key = ResourceKey.create(BuiltInRegistries.ITEM.key(),
                GulliverBlocks.id(name));
        return Registry.register(BuiltInRegistries.ITEM, key,
                factory.apply(new Item.Properties().setId(key)));
    }

    public static void init() {
    }
}
