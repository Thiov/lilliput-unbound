package gulliverblocks.init;

import gulliverblocks.GulliverBlocks;
import gulliverblocks.common.ScaledBlockParticleOption;
import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;

/** The scaled block-break particle type (registered in COMMON init so the
 *  server can serialize it to clients). */
public final class GBParticles {
    private GBParticles() {}

    public static final ParticleType<ScaledBlockParticleOption> SCALED_BREAK = register("scaled_break",
            FabricParticleTypes.complex(ScaledBlockParticleOption.CODEC, ScaledBlockParticleOption.STREAM_CODEC));

    private static <T extends net.minecraft.core.particles.ParticleOptions> ParticleType<T> register(
            String name, ParticleType<T> type) {
        ResourceKey<ParticleType<?>> key = ResourceKey.create(
                BuiltInRegistries.PARTICLE_TYPE.key(), GulliverBlocks.id(name));
        return Registry.register(BuiltInRegistries.PARTICLE_TYPE, key, type);
    }

    public static void init() {
    }
}
