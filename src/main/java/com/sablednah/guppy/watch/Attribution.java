package com.sablednah.guppy.watch;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;

/**
 * Which mod's code asked for an extra tick: the first frame on the stack that is not Minecraft,
 * the loader, a mixin library or us.
 *
 * <p>Walked once, when an acceleration starts, never per tick. A stack with no such frame is
 * vanilla's own business (bone meal on a fully grown stem random-ticks it, a game test does too),
 * and is not reported.</p>
 */
public final class Attribution {

    /** Who did it in code, or {@link #VANILLA}. */
    public record Caller(String modId, String className) {}

    public static final Caller VANILLA = new Caller("minecraft", "");

    private static final String[] SKIP = {
            "java.", "jdk.", "sun.", "com.sun.",
            "net.minecraft.", "com.mojang.", "net.fabricmc.", "net.neoforged.", "net.minecraftforge.",
            "org.spongepowered.", "com.llamalad7.", "it.unimi.", "com.google.",
            "com.sablednah.guppy.",
    };
    /** Fabric API is some fifty small mods: {@code fabric-lifecycle-events-v1} and so on. */
    private static final Pattern FABRIC_API_MODULE = Pattern.compile("fabric-.*-v\\d+");
    /** The self-test plays an accelerator, so it must not be skipped as one of ours. */
    private static final String SELF_TEST = "com.sablednah.guppy.neoforge.SelfTest";

    private static final Map<Class<?>, String> MOD_OF = new HashMap<>();
    private static final StackWalker WALKER = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE);

    private Attribution() {}

    public static Caller caller() {
        Optional<Class<?>> found = WALKER.walk(frames -> frames
                .map(StackWalker.StackFrame::getDeclaringClass)
                .filter(Attribution::foreign)
                .findFirst());
        if (found.isEmpty()) return VANILLA;
        Class<?> c = found.get();
        String mod = modOf(c);
        if (isVanillaMod(mod)) return VANILLA;
        return new Caller(mod, c.getName());
    }

    private static boolean foreign(Class<?> c) {
        String name = c.getName();
        if (name.startsWith(SELF_TEST)) return true;
        for (String prefix : SKIP) {
            if (name.startsWith(prefix)) return false;
        }
        return !isVanillaMod(modOf(c));
    }

    private static boolean isVanillaMod(String mod) {
        return "minecraft".equals(mod) || "java".equals(mod) || "fabricloader".equals(mod)
                || "mixinextras".equals(mod) || "fabric-api".equals(mod) || FABRIC_API_MODULE.matcher(mod).matches();
    }

    /**
     * The mod a class came from. FABRIC LINES: the loader can look a file up inside each mod, so the mod
     * that contains the class file is the answer, a library nested in another mod's jar included. Every
     * mod is asked, but only once per class, and only when an acceleration starts.
     */
    public static String modOf(Class<?> c) {
        return MOD_OF.computeIfAbsent(c, Attribution::lookUp);
    }

    private static String lookUp(Class<?> c) {
        String name = c.getName();
        if (name.startsWith(SELF_TEST)) return "guppy-selftest";
        // A lambda's class (Foo$$Lambda/0x...) has no file; the class it was written in has.
        int lambda = name.indexOf("$$Lambda");
        if (lambda > 0) name = name.substring(0, lambda);
        String file = name.replace('.', '/') + ".class";
        for (ModContainer mod : FabricLoader.getInstance().getAllMods()) {
            if (mod.findPath(file).isPresent()) return mod.getMetadata().getId();
        }
        return "unknown";
    }
}
