package gulliverblocks.common;

/** Duck interface mixed into PrimedTnt to carry a network-synced render/explosion scale. */
public interface ScaledTnt {
    float gulliverblocks$getScale();

    void gulliverblocks$setScale(float scale);

    /** Backed by an @Accessor on PrimedTnt's private explosionPower field. */
    void gulliverblocks$setExplosionPower(float power);
}
