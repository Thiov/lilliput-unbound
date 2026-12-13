//#if MC < 1.20.5
//$$ package gulliverblocks.version.classic;
//$$
//$$ import java.util.function.BiConsumer;
//$$ import java.util.function.Function;
//$$
//$$ /** A packet's writer and reader before 1.20.5 (D471), as the newer versions' stream codec made of the two. */
//$$ public record StreamCodec<B, T>(BiConsumer<T, B> writer, Function<B, T> reader) {
//$$     public static <B, T> StreamCodec<B, T> ofMember(BiConsumer<T, B> writer, Function<B, T> reader) {
//$$         return new StreamCodec<>(writer, reader);
//$$     }
//$$
//$$     public void encode(B buf, T value) {
//$$         writer.accept(value, buf);
//$$     }
//$$
//$$     public T decode(B buf) {
//$$         return reader.apply(buf);
//$$     }
//$$ }
//#endif
