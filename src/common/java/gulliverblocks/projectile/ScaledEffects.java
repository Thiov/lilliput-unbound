package gulliverblocks.projectile;

import gulliverblocks.frame.Matter;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.network.ProjectilePayloads;
import gulliverblocks.platform.Services;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.network.protocol.game.ClientboundLevelEventPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/**
 * Effects of a scaled source at its size (round 7, D379), the server's half: the particles of a scaled explosion (a
 * 1/8 TNT, crystal, fireball, wind charge; the world pass of an explosion that started in a lattice) and of a scaled
 * potion's splash are vanilla's packets sent inside a payload that names the lattice (and, for the splash's level
 * event, the exact position: the event names a world block). The client draws them at that size
 * ({@code client/ScaledParticles}). Clients without the channel get vanilla's packet. Server thread only.
 */
public final class ScaledEffects {
    private ScaledEffects() {}

    // ------------------------------------------------------------------ explosions

    private record Blast(int lattice, float radius, ParticleOptions small, ParticleOptions large, boolean interacts) {}

    private static final Blast[] BLASTS = new Blast[16];
    private static int blastDepth;
    /** The lattice an explosion started in, for its world pass (Explosions.after); 0 outside one. */
    private static int worldPassOf;

    /** Explosions.after runs the world pass of an explosion that started in lattice {@code origin}. */
    public static void worldPass(int origin) {
        worldPassOf = origin;
    }

    /** ServerLevel.explode, at its head: the size its particles are drawn at. */
    public static void beginExplosion(ServerLevel level, @Nullable Entity source, float r, ParticleOptions small, ParticleOptions large,
                                      Level.ExplosionInteraction interaction) {
        int k = 0;
        if (!(level instanceof LatticeLevel)) {
            if (worldPassOf != 0) k = worldPassOf;
            else if (source != null && !(source instanceof LivingEntity)) k = Matter.lattice(source);
        }
        worldPassOf = 0;
        if (blastDepth < BLASTS.length) BLASTS[blastDepth] = new Blast(k, r, small, large, interaction != Level.ExplosionInteraction.NONE);
        blastDepth++;
    }

    public static void endExplosion() {
        if (blastDepth > 0) blastDepth--;
    }

    /** The explosion packet to one player: inside the payload when the explosion is scaled and the player can take it. */
    public static void sendExplosion(ServerGamePacketListenerImpl connection, Packet<?> packet) {
        Blast b = blastDepth > 0 && blastDepth <= BLASTS.length ? BLASTS[blastDepth - 1] : null;
        if (b == null || b.lattice() == 0 || !(packet instanceof ClientboundExplodePacket p)) {
            connection.send(packet);
            return;
        }
        //#if MC >= 1.21.2
        // vanilla picks the big emitter from radius 2 on: in the explosion's own units
        ParticleOptions particle = p.explosionParticle();
        if (particle == b.small() && b.interacts() && b.radius() / Math.scalb(1.0F, b.lattice()) >= 2.0F) particle = b.large();
        ClientboundExplodePacket q = particle == p.explosionParticle() ? p
                //#if MC >= 26.3
                : new ClientboundExplodePacket(p.center(), p.radius(), p.blockCount(), p.playerKnockback(), particle, p.explosionSound(), p.blockParticles(), p.playSound());
                //#else
                //$$ : new ClientboundExplodePacket(p.center(), p.radius(), p.blockCount(), p.playerKnockback(), particle, p.explosionSound(), p.blockParticles());
                //#endif
        ProjectilePayloads.Effect effect = new ProjectilePayloads.Effect(b.lattice(), q.center().x, q.center().y, q.center().z, q, null);
        //#elif MC < 1.20.5
        //$$ // the client makes particles and sound from the power: in the explosion's own units
        //$$ ClientboundExplodePacket q = new ClientboundExplodePacket(p.getX(), p.getY(), p.getZ(), b.interacts() ? b.radius() / Math.scalb(1.0F, b.lattice()) : 1.0F, p.getToBlow(),
        //$$         new net.minecraft.world.phys.Vec3(p.getKnockbackX(), p.getKnockbackY(), p.getKnockbackZ()));
        //$$ ProjectilePayloads.Effect effect = new ProjectilePayloads.Effect(b.lattice(), q.getX(), q.getY(), q.getZ(), q, null);
        //#else
        //$$ // vanilla picks the big emitter from radius 2 on: in the explosion's own units; before 1.21.2 the client picks it from the
        //$$ // packet's power, so the packet names the chosen one as both
        //$$ ParticleOptions particle = b.interacts() && b.radius() / Math.scalb(1.0F, b.lattice()) >= 2.0F ? b.large() : b.small();
        //$$ ClientboundExplodePacket q = new ClientboundExplodePacket(p.getX(), p.getY(), p.getZ(), p.getPower(), p.getToBlow(),
        //$$         new net.minecraft.world.phys.Vec3(p.getKnockbackX(), p.getKnockbackY(), p.getKnockbackZ()), p.getBlockInteraction(), particle, particle,
        //$$         p.getExplosionSound());
        //$$ ProjectilePayloads.Effect effect = new ProjectilePayloads.Effect(b.lattice(), q.getX(), q.getY(), q.getZ(), q, null);
        //#endif
        ServerPlayer player = connection.player;
        if (player != null && Services.platform().canSend(player, effect)) Services.platform().sendToPlayer(player, effect);
        else connection.send(packet);
    }

    // ------------------------------------------------------------------ potion splashes

    private static @Nullable Entity splash;

    /** AbstractThrownPotion.onHit: the potion whose level events are about to be sent (null after). */
    public static void splashing(@Nullable Entity potion) {
        splash = potion != null && ProjectileScale.lattice(potion) != 0 ? potion : null;
    }

    /**
     * ServerLevel.levelEvent: a scaled potion's splash (2002, 2007) goes out at the potion's size and position; true
     * when sent here (vanilla's broadcast is then skipped).
     */
    public static boolean levelEvent(ServerLevel level, @Nullable Entity source, int type, BlockPos pos, int data) {
        Entity potion = splash;
        if (potion == null || (type != 2002 && type != 2007) || level instanceof LatticeLevel || potion.level() != level) return false;
        int k = ProjectileScale.lattice(potion);
        ClientboundLevelEventPacket packet = new ClientboundLevelEventPacket(type, pos, data, false);
        ProjectilePayloads.Effect effect = new ProjectilePayloads.Effect(k, potion.getX(), potion.getY(), potion.getZ(), null, packet);
        for (ServerPlayer player : level.players()) {
            if (player == source) continue;
            double dx = pos.getX() - player.getX(), dy = pos.getY() - player.getY(), dz = pos.getZ() - player.getZ();
            if (dx * dx + dy * dy + dz * dz >= 64.0D * 64.0D) continue;
            if (Services.platform().canSend(player, effect)) Services.platform().sendToPlayer(player, effect);
            else player.connection.send(packet);
        }
        return true;
    }
}
