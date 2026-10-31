package gulliverblocks.init;

import gulliverblocks.GBConfig;
import gulliverblocks.GulliverBlocks;
import gulliverblocks.api.ItemScale;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.function.BiConsumer;

/** Items (the Gulliver Press) and the creative tab of scaled variants (DESIGN.md 11.4). */
public final class GBItems {
    public static Item PRESS;
    public static CreativeModeTab TAB;

    private GBItems() {}

    public static void register(BiConsumer<Identifier, Item> registrar) {
        Identifier id = GulliverBlocks.id("press");
        PRESS = new BlockItem(GBBlocks.PRESS, new Item.Properties().setId(ResourceKey.create(Registries.ITEM, id)).useBlockDescriptionPrefix());
        registrar.accept(id, PRESS);
    }

    /**
     * The Gulliver Blocks tab: the Press, then every item of every registry
     * at every enabled scale but 0, generated from the registries (modded
     * items included).
     */
    public static void registerTab(BiConsumer<Identifier, CreativeModeTab> registrar) {
        TAB = CreativeModeTab.builder(CreativeModeTab.Row.TOP, 0)
                .title(Component.translatable("itemGroup.gulliver_blocks"))
                .icon(() -> ItemScale.with(new ItemStack(PRESS), -3))
                .displayItems((params, out) -> {
                    out.accept(PRESS);
                    for (int k = GBConfig.INSTANCE.minLattice; k <= GBConfig.INSTANCE.maxLattice; k++) {
                        if (k == 0) continue;
                        for (Item item : BuiltInRegistries.ITEM) {
                            if (item == Items.AIR || !item.isEnabled(params.enabledFeatures())) continue;
                            out.accept(ItemScale.with(new ItemStack(item), k));
                        }
                    }
                })
                .build();
        registrar.accept(GulliverBlocks.id("scaled"), TAB);
    }
}
