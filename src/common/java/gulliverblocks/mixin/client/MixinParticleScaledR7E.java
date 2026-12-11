package gulliverblocks.mixin.client;

import gulliverblocks.client.ScaledParticles;
import net.minecraft.client.particle.Particle;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/** A particle of a scaled effect keeps its size; its offset, speed and gravity are the effect's (round 7, D379). */
@Mixin(Particle.class)
public abstract class MixinParticleScaledR7E implements ScaledParticles.Tree {
    @Shadow
    protected double xo;
    @Shadow
    protected double yo;
    @Shadow
    protected double zo;
    @Shadow
    protected double x;
    @Shadow
    protected double y;
    @Shadow
    protected double z;
    @Shadow
    protected double xd;
    @Shadow
    protected double yd;
    @Shadow
    protected double zd;
    @Shadow
    protected float gravity;

    @Shadow
    public abstract void setPos(double x, double y, double z);

    @Shadow
    public abstract Particle scale(float scale);

    @Unique
    private float gb$r7eTreeScale = 1.0F;

    @Override
    public float gb$r7eTree() {
        return gb$r7eTreeScale;
    }

    @Override
    public Vec3 gb$r7ePos() {
        return new Vec3(x, y, z);
    }

    @Override
    public void gb$r7eAdopt(float s, boolean remap, double fx, double fy, double fz, double tx, double ty, double tz, boolean resize) {
        gb$r7eTreeScale = s;
        if (remap) {
            setPos(tx + (x - fx) * s, ty + (y - fy) * s, tz + (z - fz) * s);
            xo = x;
            yo = y;
            zo = z;
        }
        xd *= s;
        yd *= s;
        zd *= s;
        gravity *= s;
        if (resize) scale(s);
    }
}
