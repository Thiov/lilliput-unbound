//#if MC < 1.20.5
//$$ package gulliverblocks.version.classic;
//$$
//$$ import net.minecraft.server.level.ServerLevel;
//$$ import net.minecraft.world.entity.Entity;
//$$ import net.minecraft.world.level.portal.PortalInfo;
//$$ import net.minecraft.world.phys.Vec3;
//$$
//$$ /** Where a body goes through a portal or at its respawn, before 1.21 (vanilla's {@code PortalInfo} has no level). */
//$$ public record DimensionTransition(ServerLevel newLevel, Vec3 pos, Vec3 speed, float yRot, float xRot, boolean missingRespawnBlock,
//$$                                   PostDimensionTransition postDimensionTransition) {
//$$     public DimensionTransition(ServerLevel newLevel, Vec3 pos, Vec3 speed, float yRot, float xRot, PostDimensionTransition post) {
//$$         this(newLevel, pos, speed, yRot, xRot, false, post);
//$$     }
//$$
//$$     /** 1.20.1's dimension change plays the portal sound and holds the arrival chunk itself. */
//$$     @FunctionalInterface
//$$     public interface PostDimensionTransition {
//$$         void onTransition(Entity entity);
//$$
//$$         default PostDimensionTransition then(PostDimensionTransition next) {
//$$             return e -> {
//$$                 onTransition(e);
//$$                 next.onTransition(e);
//$$             };
//$$         }
//$$     }
//$$
//$$     public static final PostDimensionTransition DO_NOTHING = e -> {};
//$$     public static final PostDimensionTransition PLAY_PORTAL_SOUND = DO_NOTHING;
//$$     public static final PostDimensionTransition PLACE_PORTAL_TICKET = DO_NOTHING;
//$$
//$$     public PortalInfo info() {
//$$         return new PortalInfo(pos, speed, yRot, xRot);
//$$     }
//$$ }
//#endif
