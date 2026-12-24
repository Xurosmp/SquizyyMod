package de.squizyy;

import com.google.gson.JsonParser;
import java.net.URI;
import java.net.http.*;
import java.util.*;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

/** TRUSTED-Liste, verwaltet auf der Admin-Seite bei Netlify. */
public final class Trusted {
    private static final String URL = "https://squizyymod.netlify.app/trusted";
    // Reihenfolge = Zeichen in assets/minecraft/font/default.json
    private static final List<String> RANKS = List.of("trusted", "vip", "mod", "admin", "owner", "media");
    private static volatile Map<String, String> ranks = Map.of();

    private static long next;

    static void refresh() {
        // Nur alle 3 Minuten, spart Netlify-Credits.
        if (System.currentTimeMillis() < next) return;
        next = System.currentTimeMillis() + 180_000;
        Data.HTTP.sendAsync(HttpRequest.newBuilder(URI.create(URL)).build(), HttpResponse.BodyHandlers.ofString())
            .thenAccept(r -> {
                if (r.statusCode() != 200) return;
                Map<String, String> map = new HashMap<>();
                for (var e : JsonParser.parseString(r.body()).getAsJsonObject().entrySet())
                    map.put(e.getKey().toLowerCase(Locale.ROOT), e.getValue().getAsString());
                ranks = map;
            }).exceptionally(t -> null);
    }

    /** Abzeichen-Zeichen des Spielers oder null ohne Rang. */
    public static String logo(String player) {
        int i = RANKS.indexOf(ranks.getOrDefault(player.toLowerCase(Locale.ROOT), ""));
        return i < 0 ? null : String.valueOf((char) (0xE5A0 + i));
    }

    public static boolean is(String player) { return logo(player) != null || Features.color(player) != null; }

    public static Component badge(String player, Component name) {
        var color = Features.color(player);
        var out = Component.empty().append(color == null ? name : Component.literal(name.getString()).withStyle(color));
        // Rang rechts neben dem Namen
        if (logo(player) != null) out.append(" ").append(Component.literal(logo(player)).withStyle(ChatFormatting.WHITE));
        return out;
    }
}
