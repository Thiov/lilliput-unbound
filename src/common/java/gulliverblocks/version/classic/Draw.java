//#if MC < 1.20.5
//$$ package gulliverblocks.version.classic;
//$$
//$$ import com.mojang.blaze3d.vertex.PoseStack;
//$$ import com.mojang.blaze3d.vertex.VertexConsumer;
//$$ import net.minecraft.client.renderer.block.model.BakedQuad;
//$$
//$$ /** Vertex helpers for 1.20.1's vertex consumer, whose baked quads take no alpha (D473). Client only. */
//$$ public final class Draw {
//$$     private Draw() {}
//$$
//$$     /** One end of an outline edge: position, colour and the edge's direction. */
//$$     public static void lineVertex(VertexConsumer out, PoseStack.Pose pose, float x, float y, float z, float alpha, float dx, float dy, float dz) {
//$$         out.vertex(pose.pose(), x, y, z).color(0.0F, 0.0F, 0.0F, alpha).normal(pose.normal(), dx, dy, dz).endVertex();
//$$     }
//$$
//$$     /** A white quad at this alpha. */
//$$     public static void quad(VertexConsumer out, PoseStack.Pose pose, BakedQuad quad, float alpha, int light, int overlay) {
//$$         (alpha >= 1.0F ? out : new Faded(out, alpha)).putBulkData(pose, quad, 1.0F, 1.0F, 1.0F, light, overlay);
//$$     }
//$$
//$$     private record Faded(VertexConsumer out, float alpha) implements VertexConsumer {
//$$         @Override
//$$         public VertexConsumer vertex(double x, double y, double z) {
//$$             out.vertex(x, y, z);
//$$             return this;
//$$         }
//$$
//$$         @Override
//$$         public VertexConsumer color(int r, int g, int b, int a) {
//$$             out.color(r, g, b, (int) (a * alpha));
//$$             return this;
//$$         }
//$$
//$$         @Override
//$$         public VertexConsumer uv(float u, float v) {
//$$             out.uv(u, v);
//$$             return this;
//$$         }
//$$
//$$         @Override
//$$         public VertexConsumer overlayCoords(int u, int v) {
//$$             out.overlayCoords(u, v);
//$$             return this;
//$$         }
//$$
//$$         @Override
//$$         public VertexConsumer uv2(int u, int v) {
//$$             out.uv2(u, v);
//$$             return this;
//$$         }
//$$
//$$         @Override
//$$         public VertexConsumer normal(float x, float y, float z) {
//$$             out.normal(x, y, z);
//$$             return this;
//$$         }
//$$
//$$         @Override
//$$         public void endVertex() {
//$$             out.endVertex();
//$$         }
//$$
//$$         @Override
//$$         public void defaultColor(int r, int g, int b, int a) {
//$$             out.defaultColor(r, g, b, a);
//$$         }
//$$
//$$         @Override
//$$         public void unsetDefaultColor() {
//$$             out.unsetDefaultColor();
//$$         }
//$$     }
//$$ }
//#endif
