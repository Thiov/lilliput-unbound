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

/** Items (the Gulliver Press, the Chisels and the Lattice Wand) and the creative tab of scaled variants (DESIGN.md 9.4, 11.4). */
public final class GBItems {
    public static Item PRESS;
    /** The Chisels (DESIGN.md 9.4), by tier: flint 1/2, iron 1/4, diamond 1/8, netherite 1/32. */
    public static Item FLINT_CHISEL, IRON_CHISEL, DIAMOND_CHISEL, NETHERITE_CHISEL;
    /** The Lattice Wand (DESIGN.md 9.4). */
    public static Item LATTICE_WAND;
    public static CreativeModeTab TAB;

    private GBItems() {}

    public static void register(BiConsumer<Identifier, Item> registrar) {
        Identifier id = GulliverBlocks.id("press");
        PRESS = new BlockItem(GBBlocks.PRESS, new Item.Properties().setId(ResourceKey.create(Registries.ITEM, id)).useBlockDescriptionPrefix());
        registrar.accept(id, PRESS);
        FLINT_CHISEL = chisel("flint_chisel", net.minecraft.world.item.ToolMaterial.STONE, -1, false, registrar);
        IRON_CHISEL = chisel("iron_chisel", net.minecraft.world.item.ToolMaterial.IRON, -2, false, registrar);
        DIAMOND_CHISEL = chisel("diamond_chisel", net.minecraft.world.item.ToolMaterial.DIAMOND, -3, false, registrar);
        NETHERITE_CHISEL = chisel("netherite_chisel", net.minecraft.world.item.ToolMaterial.NETHERITE, -5, true, registrar);
        Identifier wand = GulliverBlocks.id("lattice_wand");
        LATTICE_WAND = new gulliverblocks.item.WandItem(new Item.Properties().setId(ResourceKey.create(Registries.ITEM, wand)).stacksTo(1)
                .rarity(net.minecraft.world.item.Rarity.EPIC).fireResistant());
        registrar.accept(wand, LATTICE_WAND);
    }

    private static Item chisel(String name, net.minecraft.world.item.ToolMaterial material, int finest, boolean fireproof,
                               BiConsumer<Identifier, Item> registrar) {
        Identifier id = GulliverBlocks.id(name);
        Item.Properties p = gulliverblocks.item.ChiselItem.properties(new Item.Properties().setId(ResourceKey.create(Registries.ITEM, id)), material);
        if (fireproof) p = p.fireResistant();
        Item item = new gulliverblocks.item.ChiselItem(p, finest);
        registrar.accept(id, item);
        return item;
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
                    out.accept(FLINT_CHISEL);
                    out.accept(IRON_CHISEL);
                    out.accept(DIAMOND_CHISEL);
                    out.accept(NETHERITE_CHISEL);
                    out.accept(LATTICE_WAND);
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
