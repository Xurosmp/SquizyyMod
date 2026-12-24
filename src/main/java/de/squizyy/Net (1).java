package de.squizyy;

import com.google.gson.*;
import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** Freunde und Chats über die Netlify-Function (regelmäßiges Abfragen). */
public final class Net {
    static volatile boolean online;
    static volatile String status = "Noch nicht verbunden";
    static final List<String> global = new ArrayList<>(), clan = new ArrayList<>(), friends = new ArrayList<>();
    private static final Set<String> seen = new HashSet<>(), requests = new HashSet<>();
    private static volatile String token;
    private static volatile boolean busy;
    private static long since, nextPoll;
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("squizyymod_server.txt");

    static String url() {
        try {
            String url = Files.readString(FILE).trim();
            return url.startsWith("http") ? url : "https://squizyymod.netlify.app";
        } catch (Exception e) { return "https://squizyymod.netlify.app"; }
    }

    static void setUrl(String url) {
        url = url.trim().replaceAll("/+$", "");
        if (!url.startsWith("http")) url = "https://" + url;
        try { Files.writeString(FILE, url); } catch (Exception e) { status = "Fehler beim Speichern"; return; }
        online = false;
        token = null;
        nextPoll = 0;
        status = "Verbinde...";
    }

    /** Wird jeden Client-Tick aufgerufen. */
    static void tick() {
        long now = System.currentTimeMillis();
        if (busy || now < nextPoll) return;
        if (url().isEmpty()) { status = "Netlify-Adresse unter Optionen eintragen"; nextPoll = now + 5000; return; }
        busy = true;
        // Bei offenem Menü öfter abfragen, sonst Credits sparen.
        nextPoll = now + (Minecraft.getInstance().screen instanceof MenuScreen ? 4000 : 12000);
        if (token == null) login();
        else post(json("t", "poll", "token", token, "since", String.valueOf(since)))
            .thenAccept(Net::apply).whenComplete((a, err) -> { busy = false; if (err != null) fail(err); });
    }

    private static void login() {
        var mc = Minecraft.getInstance();
        var user = mc.getUser();
        post(json("t", "hello")).thenCompose(hello -> {
            String nonce = hello.get("nonce").getAsString();
            // Der Minecraft-Token geht nur an Mojang, nie an Netlify.
            try { mc.services().sessionService().joinServer(user.getProfileId(), user.getAccessToken(), nonce); }
            catch (Exception e) { throw new RuntimeException("Mojang-Anmeldung fehlgeschlagen"); }
            return post(json("t", "auth", "name", user.getName(), "nonce", nonce));
        }).thenAccept(o -> {
            token = o.get("token").getAsString();
            since = o.get("now").getAsLong();
            online = true;
            status = "Verbunden";
            nextPoll = 0;
        }).whenComplete((a, err) -> {
            busy = false;
            if (err != null) { fail(err); nextPoll = System.currentTimeMillis() + 30_000; }
        });
    }

    private static void fail(Throwable err) {
        online = false;
        token = null;
        Throwable cause = err.getCause() != null ? err.getCause() : err;
        status = "Fehler: " + cause.getMessage();
    }

    private static JsonObject json(String... kv) {
        JsonObject o = new JsonObject();
        for (int i = 0; i < kv.length; i += 2) o.addProperty(kv[i], kv[i + 1]);
        return o;
    }

    private static CompletableFuture<JsonObject> post(JsonObject body) {
        try {
            var request = HttpRequest.newBuilder(URI.create(url() + "/api")).timeout(Duration.ofSeconds(15))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
            return Data.HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofString()).thenApply(r -> {
                if (r.statusCode() != 200) throw new RuntimeException("Server antwortet " + r.statusCode() + " " + r.body().replaceAll("[{}\"]", ""));
                return JsonParser.parseString(r.body()).getAsJsonObject();
            });
        } catch (Exception e) { return CompletableFuture.failedFuture(e); }
    }

    static void send(String... kv) {
        if (token == null) { say("§cKeine Verbindung: " + status); return; }
        JsonObject body = json(kv);
        body.addProperty("token", token);
        post(body).thenAccept(o -> {
            if (o.has("info")) say("§d[SquizyyMod] " + o.get("info").getAsString());
            nextPoll = 0;
        }).exceptionally(e -> { say("§cSenden fehlgeschlagen."); return null; });
    }

    private static void apply(JsonObject o) {
        Minecraft.getInstance().execute(() -> {
            since = o.get("now").getAsLong();
            for (JsonElement e : o.getAsJsonArray("messages")) {
                JsonObject m = e.getAsJsonObject();
                if (!seen.add(m.get("id").getAsString())) continue;
                boolean isClan = m.has("clan") && !m.get("clan").isJsonNull();
                String line = (isClan ? "§a[Clan] " : "§b[Global] ") + "§f" + m.get("from").getAsString() + (Trusted.logo(m.get("from").getAsString()) == null ? "" : " " + Trusted.logo(m.get("from").getAsString()))
                    + ": " + m.get("text").getAsString().replace("§", "");
                List<String> list = isClan ? clan : global;
                list.add(line);
                if (list.size() > 50) list.remove(0);
                say(line);
            }
            friends.clear();
            for (JsonElement e : o.getAsJsonArray("friends")) {
                JsonObject f = e.getAsJsonObject();
                friends.add((f.get("online").getAsBoolean() ? "§a● " : "§7○ ") + f.get("n").getAsString());
            }
            for (JsonElement e : o.getAsJsonArray("requests")) {
                friends.add("§eAnfrage von " + e.getAsString());
                if (requests.add(e.getAsString())) say("§d" + e.getAsString() + " möchte dein Freund sein (Menü: M)");
            }
        });
    }

    static void say(String s) {
        var mc = Minecraft.getInstance();
        mc.execute(() -> { if (mc.player != null) mc.player.displayClientMessage(Component.literal(s), false); });
    }
}
