//#if MC < 1.20.5
//$$ package gulliverblocks.version.classic;
//$$
//$$ import com.mojang.datafixers.util.Either;
//$$ import net.minecraft.core.Holder;
//$$ import net.minecraft.core.HolderOwner;
//$$ import net.minecraft.resources.ResourceKey;
//$$ import net.minecraft.resources.ResourceLocation;
//$$ import net.minecraft.tags.TagKey;
//$$ import net.minecraft.world.level.dimension.DimensionType;
//$$
//$$ import java.util.Optional;
//$$ import java.util.function.Predicate;
//$$ import java.util.stream.Stream;
//$$
//$$ /**
//$$  * A lattice level's dimension type (its own heights, in no registry): 1.20.1's {@code Level} wants the key of a registered
//$$  * one, which it only puts into respawn packets; it gets the parent world's (D475).
//$$  */
//$$ public record OwnDimensionType(DimensionType value, ResourceKey<DimensionType> key) implements Holder<DimensionType> {
//$$     @Override
//$$     public boolean isBound() {
//$$         return true;
//$$     }
//$$
//$$     @Override
//$$     public boolean is(ResourceLocation id) {
//$$         return false;
//$$     }
//$$
//$$     @Override
//$$     public boolean is(ResourceKey<DimensionType> key) {
//$$         return false;
//$$     }
//$$
//$$     @Override
//$$     public boolean is(Predicate<ResourceKey<DimensionType>> test) {
//$$         return false;
//$$     }
//$$
//$$     @Override
//$$     public boolean is(TagKey<DimensionType> tag) {
//$$         return false;
//$$     }
//$$
//$$     @Override
//$$     public Stream<TagKey<DimensionType>> tags() {
//$$         return Stream.of();
//$$     }
//$$
//$$     @Override
//$$     public Either<ResourceKey<DimensionType>, DimensionType> unwrap() {
//$$         return Either.right(value);
//$$     }
//$$
//$$     @Override
//$$     public Optional<ResourceKey<DimensionType>> unwrapKey() {
//$$         return Optional.of(key);
//$$     }
//$$
//$$     @Override
//$$     public Kind kind() {
//$$         return Kind.DIRECT;
//$$     }
//$$
//$$     @Override
//$$     public boolean canSerializeIn(HolderOwner<DimensionType> owner) {
//$$         return true;
//$$     }
//$$ }
//#endif
