package gulliverblocks.client;

import com.google.common.base.Suppliers;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import gulliverblocks.item.ScaledBlockData;
import gulliverblocks.item.ScaledBlockItem;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.item.ModelRenderProperties;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ResolvableModel;
import net.minecraft.client.resources.model.ResolvedModel;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4fc;
import org.joml.Vector3fc;

/**
 * Custom item-model type {@code gulliverblocks:scaled_block}: renders
 * the contained block's real model at a size hinting its scale.
 * Registered into ItemModels.ID_MAPPER by mixin.client.MixinItemModels.
 */
public class ScaledBlockItemModel implements ItemModel {

    private final ScaledBlockSpecialRenderer renderer = new ScaledBlockSpecialRenderer();
    private final ModelRenderProperties properties;
    private final Matrix4fc transformation;
    private final Supplier<Vector3fc[]> extents;

    public ScaledBlockItemModel(ModelRenderProperties properties, Matrix4fc transformation) {
        this.properties = properties;
        this.transformation = transformation;
        this.extents = Suppliers.memoize(() -> {
            Set<Vector3fc> results = new HashSet<>();
            renderer.getExtents(results::add);
            return results.toArray(new Vector3fc[0]);
        });
    }

    @Override
    public void update(ItemStackRenderState output, ItemStack item, ItemModelResolver resolver,
                       ItemDisplayContext displayContext, ClientLevel level, ItemOwner owner, int seed) {
        ScaledBlockData data = ScaledBlockItem.data(item);
        output.appendModelIdentityElement(this);
        output.appendModelIdentityElement(displayContext);
        if (data != null) output.appendModelIdentityElement(data);
        // fluids render from the animated water_still/lava_still sprites, and
        // foil sweeps — both must be redrawn per frame, not cached as a still.
        if (item.hasFoil()
                || (data != null && data.block() instanceof net.minecraft.world.level.block.LiquidBlock)) {
            output.setAnimated();
        }
        ItemStackRenderState.LayerRenderState layer = output.newLayer();
        if (item.hasFoil()) {
            layer.setFoilType(ItemStackRenderState.FoilType.STANDARD);
            output.appendModelIdentityElement(ItemStackRenderState.FoilType.STANDARD);
        }
        layer.setExtents(this.extents);
        layer.setLocalTransform(this.transformation);
        layer.setupSpecialModel(this.renderer, data);
        this.properties.applyToLayer(layer, displayContext);
    }

    public record Unbaked(Identifier base) implements ItemModel.Unbaked {

        public static final MapCodec<Unbaked> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Identifier.CODEC.fieldOf("base").forGetter(Unbaked::base)
        ).apply(i, Unbaked::new));

        @Override
        public MapCodec<Unbaked> type() {
            return MAP_CODEC;
        }

        @Override
        public void resolveDependencies(ResolvableModel.Resolver resolver) {
            resolver.markDependency(this.base);
        }

        @Override
        public ItemModel bake(BakingContext context, Matrix4fc transformation) {
            ModelBaker baker = context.blockModelBaker();
            ResolvedModel model = baker.getModel(this.base);
            ModelRenderProperties properties = ModelRenderProperties.fromResolvedModel(
                    baker, model, model.getTopTextureSlots());
            return new ScaledBlockItemModel(properties, transformation);
        }
    }
}
