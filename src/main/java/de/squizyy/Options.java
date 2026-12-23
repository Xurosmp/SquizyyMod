package de.squizyy;

import java.nio.file.*;
import java.util.Properties;
import net.fabricmc.loader.api.FabricLoader;

/** Ein/Aus-Schalter, werden gespeichert. */
public final class Options {
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("squizyymod.properties");
    private static final Properties P = new Properties();
    static {
        try (var in = Files.newInputStream(FILE)) { P.load(in); } catch (Exception ignored) { }
    }
    static boolean on(String key) { return Boolean.parseBoolean(P.getProperty(key, "true")); }
    static String get(String key, String fallback) { return P.getProperty(key, fallback); }
    static void toggle(String key) { set(key, String.valueOf(!on(key))); }
    static void set(String key, String value) {
        P.setProperty(key, value);
        try (var out = Files.newOutputStream(FILE)) { P.store(out, "SquizyyMod"); } catch (Exception ignored) { }
    }
}
