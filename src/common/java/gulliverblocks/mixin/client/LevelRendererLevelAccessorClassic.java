//#if MC < 1.21.2
//$$ package gulliverblocks.mixin.client;
//$$
//$$ import net.minecraft.client.multiplayer.ClientLevel;
//$$ import net.minecraft.client.renderer.LevelRenderer;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.gen.Accessor;
//$$
//$$ /**
//$$  * The level renderer's level before 1.21.2, where the renderer plays every level's events: a lattice level's events
//$$  * run with it swapped in (ClientLatticeLevel.levelEvent), as each level's own event handler runs them on the newer
//$$  * versions (D454).
//$$  */
//$$ @Mixin(LevelRenderer.class)
//$$ public interface LevelRendererLevelAccessorClassic {
//$$     @Accessor("level")
//$$     ClientLevel gb$level();
//$$
//$$     @Accessor("level")
//$$     void gb$setLevel(ClientLevel level);
//$$ }
//#endif
