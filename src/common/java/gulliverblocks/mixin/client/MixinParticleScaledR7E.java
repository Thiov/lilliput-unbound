package gulliverblocks.mixin.client;

import gulliverblocks.client.ScaledParticles;
//#if MC >= 1.21.1
import net.minecraft.client.particle.FlyStraightTowardsParticle;
import net.minecraft.client.particle.FlyTowardsPositionParticle;
//#else
//$$
//#endif
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.PortalParticle;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/**
 * A particle of a scaled effect keeps its size (round 7, D379). Its speed and gravity stay vanilla's: MixinParticleMoveR13
 * scales what it moves by. Only the particles that don't move by {@code move} but along a path from where they started
 * (portal, enchanting, vault) carry a scaled speed (D530).
 */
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
    protected float bbWidth;
    @Shadow
    protected float bbHeight;

    @Shadow
    public abstract void setPos(double x, double y, double z);

    @Shadow
    protected abstract void setSize(float w, float h);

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
    public void gb$r7eAdopt(float s, double fx, double fy, double fz, double tx, double ty, double tz) {
        gb$r7eTreeScale = s;
        float w = bbWidth, h = bbHeight;
        scale(s);
        setSize(w * s, h * s);
        setPos(tx + (x - fx) * s, ty + (y - fy) * s, tz + (z - fz) * s);
        xo = x;
        yo = y;
        zo = z;
        Object self = this;
        //#if MC >= 1.21.1
        boolean path = self instanceof PortalParticle || self instanceof FlyTowardsPositionParticle || self instanceof FlyStraightTowardsParticle;
        //#else
        //$$ boolean path = self instanceof PortalParticle || self instanceof net.minecraft.client.particle.EnchantmentTableParticle;
        //#endif
        if (path) {
            xd *= s;
            yd *= s;
            zd *= s;
        }
    }
}
