//#if MC < 1.21.2
//$$ package gulliverblocks.version;
//$$
//$$ import gulliverblocks.api.Bodies;
//$$ import gulliverblocks.matter.Exporter;
//$$ import net.minecraft.world.entity.Entity;
//$$ import org.jspecify.annotations.Nullable;
//$$
//$$ /**
//$$  * Before 1.21.2 a converted mob or a slime's child keeps none of its parent's tags (1.21.2+'s conversions keep them all):
//$$  * Lilliput's home tag, the body's lattice, goes along here (round 12 D436's conversions and splits, D459).
//$$  */
//$$ public final class Lineage {
//$$     private Lineage() {}
//$$
//$$     public static void keepHome(Entity from, @Nullable Entity to) {
//$$         if (to == null || to == from) return;
//$$         for (String t : from.getTags()) if (t.startsWith(Exporter.HOME)) to.addTag(t);
//$$     }
//$$
//$$     /** A slime's child: the home tag and the self-test size, as a conversion of 1.21.2+ and MixinMobConvertR12L give. */
//$$     public static void keepBody(Entity from, Entity to) {
//$$         keepHome(from, to);
//$$         Double size = Bodies.testSize(from);
//$$         if (size != null && Bodies.testSize(to) == null) Bodies.setTestSize(to, size);
//#if MC < 1.20.5
//$$         if (size == null) Exporter.gulliverSizeOf(from, to);
//#endif
//$$         to.refreshDimensions();
//$$     }
//$$ }
//#endif
