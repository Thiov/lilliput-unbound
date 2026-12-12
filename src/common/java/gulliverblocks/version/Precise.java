//#if MC < 1.21.2
//$$ package gulliverblocks.version;
//$$
//$$ import net.minecraft.world.entity.Entity;
//$$
//$$ import java.util.Collections;
//$$ import java.util.Set;
//$$ import java.util.WeakHashMap;
//$$
//$$ /**
//$$  * Before 1.21.2 an entity has no "requires precise position" flag: the things whose watchers get their exact position
//$$  * (round 12 D440: scaled boats) are kept here, and MixinServerEntityPreciseClassic sends them teleports, which carry the
//$$  * exact position, instead of quantized moves (server thread only).
//$$  */
//$$ public final class Precise {
//$$     private static final Set<Entity> PRECISE = Collections.newSetFromMap(new WeakHashMap<>());
//$$
//$$     private Precise() {}
//$$
//$$     public static void set(Entity e, boolean precise) {
//$$         if (precise) PRECISE.add(e);
//$$         else PRECISE.remove(e);
//$$     }
//$$
//$$     public static boolean get(Entity e) {
//$$         return PRECISE.contains(e);
//$$     }
//$$ }
//#endif
