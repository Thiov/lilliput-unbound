//#if !FORGE || MC < 1.20.5
package gulliverblocks.compat.jade;

import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;

/**
 * Jade (DESIGN.md 17: tooltips via the lattice hit result). Loaded by Jade
 * only: through the "jade" entrypoint on Fabric and the annotation on
 * NeoForge. Jade also instantiates plugins on a dedicated server, so this
 * class names no client class; the work is in {@link GBJadeClient}, which
 * is loaded when Jade asks for the client registration.
 */
@WailaPlugin
public class GBJadePlugin implements IWailaPlugin {
    @Override
    public void registerClient(IWailaClientRegistration registration) {
        GBJadeClient.register(registration);
    }
}
//#endif
