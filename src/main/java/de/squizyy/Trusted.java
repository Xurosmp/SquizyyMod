package de.squizyy;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.http.*;
import java.util.*;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

/** TRUSTED-Liste, verwaltet auf der Admin-Seite bei Netlify. */
public final class Trusted {
    private static final String URL = "https://squizyymod.netlify.app/trusted";
    static final String LOGO = "\ue5a0";
    private static volatile Set<String> names = Set.of();

    private static long next;

    static void refresh() {
        // Nur alle 3 Minuten, spart Netlify-Credits.
        if (System.currentTimeMillis() < next) return;
        next = System.currentTimeMillis() + 180_000;
        Data.HTTP.sendAsync(HttpRequest.newBuilder(URI.create(URL)).build(), HttpResponse.BodyHandlers.ofString())
            .thenAccept(r -> {
                if (r.statusCode() != 200) return;
                Set<String> list = new HashSet<>();
                for (JsonElement e : JsonParser.parseString(r.body()).getAsJsonArray())
                    list.add(e.getAsString().toLowerCase(Locale.ROOT));
                names = list;
            }).exceptionally(t -> null);
    }

    public static boolean is(String name) { return names.contains(name.toLowerCase(Locale.ROOT)); }

    public static Component badge(Component name) {
        return Component.empty().append(Component.literal(LOGO).withStyle(ChatFormatting.WHITE)).append(" ").append(name);
    }
}
