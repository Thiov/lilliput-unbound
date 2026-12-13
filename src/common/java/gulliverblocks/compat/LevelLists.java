package gulliverblocks.compat;

import gulliverblocks.GBConfig;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The level allow/deny list of DESIGN.md 17. Lattice levels are real levels
 * in the server's level map; a mod that walks {@code getAllLevels()} visits
 * them. Callers on the deny list get the list without lattice levels
 * (mixin/MixinMinecraftServerLevelLists).
 *
 * An entry names code by class name prefix: {@code "xaero.map."} is every class
 * in that package tree; an entry without a dot ({@code "journeymap"}) means
 * the package of that name. Map mods are denied out of the box (17: they
 * draw splits and covers by the world's marker blocks); the config's
 * {@code latticeLevelsDeny} adds entries, {@code latticeLevelsAllow} takes
 * entries (also built-in ones) out again. Minecraft, the mod loaders and
 * this mod itself always see every level: the server ticks and saves
 * lattice levels through that list.
 */
public final class LevelLists {
    /**
     * Denied without any config: the map mods. JourneyMap 6.0.12 builds its dimension list from getAllLevels;
     * Xaero's Minimap 26.6.3 doesn't call it (a precaution, as is the World Map's package). Not "xaero.":
     * Open Parties and Claims lives in xaero.pac.
     */
    public static final List<String> BUILT_IN = List.of("journeymap.", "xaero.map.", "xaero.minimap.", "xaero.hud.", "xaero.common.");
    private static final List<String> NEVER = List.of("net.minecraft.", "com.mojang.", "gulliverblocks.", "net.fabricmc.", "net.neoforged.",
            //#if FORGE
            //$$ "net.minecraftforge.",
            //#endif
            "java.", "jdk.", "org.spongepowered.");

    private static volatile List<String> deny = BUILT_IN;
    private static volatile List<String> allow = List.of();
    private static final Set<Class<?>> HIDDEN = ConcurrentHashMap.newKeySet(), SHOWN = ConcurrentHashMap.newKeySet();
    /** Self-test: one class of this mod that is judged like a foreign one. */
    private static volatile Class<?> probe;
    private static final StackWalker WALKER = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE);

    private LevelLists() {}

    static String prefix(String entry) {
        String e = entry.trim();
        return e.indexOf('.') < 0 ? e + "." : e;
    }

    /** The lists a config gives: {deny, allow} as class name prefixes. */
    public static List<List<String>> lists(GBConfig c) {
        List<String> d = new ArrayList<>(BUILT_IN);
        for (String s : c.latticeLevelsDeny) d.add(prefix(s));
        List<String> a = new ArrayList<>();
        for (String s : c.latticeLevelsAllow) a.add(prefix(s));
        return List.of(List.copyOf(d), List.copyOf(a));
    }

    /** Takes the lists from the config in force. */
    public static void reload() {
        List<List<String>> l = lists(GBConfig.INSTANCE);
        deny = l.get(0);
        allow = l.get(1);
        HIDDEN.clear();
        SHOWN.clear();
    }

    /** Whether code of this class name is kept from lattice levels by the given lists. */
    public static boolean denied(String className, List<String> deny, List<String> allow) {
        for (String n : NEVER) if (className.startsWith(n)) return false;
        return listed(className, deny, allow);
    }

    private static boolean listed(String className, List<String> deny, List<String> allow) {
        for (String a : allow) if (className.startsWith(a)) return false;
        for (String d : deny) if (className.startsWith(d)) return true;
        return false;
    }

    private static boolean hiddenFrom(Class<?> caller) {
        if (HIDDEN.contains(caller)) return true;
        if (SHOWN.contains(caller)) return false;
        boolean hidden = caller == probe ? listed(caller.getName(), deny, allow) : denied(caller.getName(), deny, allow);
        (hidden ? HIDDEN : SHOWN).add(caller);
        return hidden;
    }

    /**
     * Whether whoever called {@code MinecraftServer.getAllLevels()} is kept from lattice levels. {@code skip}
     * is the number of frames between this method and that caller.
     */
    public static boolean callerDenied(int skip) {
        Class<?> caller = WALKER.walk(s -> s.skip(skip + 1).findFirst().map(StackWalker.StackFrame::getDeclaringClass).orElse(null));
        return caller != null && hiddenFrom(caller);
    }

    public static void setProbe(Class<?> c) {
        probe = c;
        HIDDEN.clear();
        SHOWN.clear();
    }
}
