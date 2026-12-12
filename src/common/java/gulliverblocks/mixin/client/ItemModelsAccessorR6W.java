//#if MC >= 1.21.2
package gulliverblocks.mixin.client;

import com.mojang.serialization.MapCodec;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.ItemModels;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ExtraCodecs;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * The item model types' id map (R6 wand, D360): Fabric has no API to register an item model type, so its client
 * entrypoint adds the Lattice Wand's here (NeoForge registers it through RegisterItemModelsEvent).
 */
@Mixin(ItemModels.class)
public interface ItemModelsAccessorR6W {
    @Accessor("ID_MAPPER")
    static ExtraCodecs.LateBoundIdMapper<Identifier, MapCodec<? extends ItemModel.Unbaked>> gb$r6wItemModelTypes() {
        throw new AssertionError();
    }
}
//#endif
