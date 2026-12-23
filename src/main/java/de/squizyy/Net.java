package de.squizyy;

import com.google.gson.*;
import java.net.URI;
import java.net.http.WebSocket;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** Verbindung zum SquizyyMod-Server (Freunde und Chats). */
public final class Net implements WebSocket.Listener {
    static volatile WebSocket socket;
    static boolean connecting;
    static CompletableFuture<?> queue = CompletableFuture.completedFuture(null);
    static final List<String> global = new ArrayList<>(), clan = new ArrayList<>(), friends = new ArrayList<>();
    private final StringBuilder buffer = new StringBuilder();

    static String url() {
        Path p = FabricLoader.getInstance().getConfigDir().resolve("squizyymod_server.txt");
        try {
            if (!Files.exists(p)) Files.writeString(p, "ws://localhost:8080");
            return Files.readString(p).trim();
        } catch (Exception e) { return "ws://localhost:8080"; }
    }

    static void connect() {
        if (socket != null || connecting) return;
        connecting = true;
        try {
            Data.HTTP.newWebSocketBuilder().buildAsync(URI.create(url()), new Net())
                .whenComplete((ws, err) -> connecting = false);
        } catch (Exception e) { connecting = false; }
    }

    static synchronized void send(String... kv) {
        WebSocket ws = socket;
        if (ws == null) { say("§cKeine Verbindung zum SquizyyMod-Server."); return; }
        JsonObject o = new JsonObject();
        for (int i = 0; i < kv.length; i += 2) o.addProperty(kv[i], kv[i + 1]);
        queue = queue.handle((a, b) -> null).thenCompose(x -> ws.sendText(o.toString(), true));
    }

    static void say(String s) {
        var mc = Minecraft.getInstance();
        mc.execute(() -> { if (mc.player != null) mc.player.displayClientMessage(Component.literal(s), false); });
    }

    @Override public void onOpen(WebSocket ws) { socket = ws; ws.request(1); }

    @Override public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
        buffer.append(data);
        if (last) {
            String text = buffer.toString();
            buffer.setLength(0);
            Minecraft.getInstance().execute(() -> handle(JsonParser.parseString(text).getAsJsonObject()));
        }
        ws.request(1);
        return null;
    }

    private static void handle(JsonObject o) {
        var mc = Minecraft.getInstance();
        switch (o.get("t").getAsString()) {
            case "hello" -> {
                var user = mc.getUser();
                String nonce = o.get("nonce").getAsString();
                // Anmeldung nur bei Mojang; der Token geht NIE an unseren Server.
                CompletableFuture.runAsync(() -> {
                    try {
                        mc.services().sessionService().joinServer(user.getProfileId(), user.getAccessToken(), nonce);
                        send("t", "auth", "name", user.getName());
                    } catch (Exception e) { say("§cSquizyyMod-Anmeldung fehlgeschlagen."); }
                });
            }
            case "chat" -> {
                boolean isClan = o.get("ch").getAsString().equals("clan");
                String line = (isClan ? "§a[Clan] " : "§b[Global] ") + "§f" + o.get("from").getAsString() + ": " + o.get("text").getAsString().replace("§", "");
                List<String> list = isClan ? clan : global;
                list.add(line);
                if (list.size() > 50) list.remove(0);
                say(line);
            }
            case "friends" -> {
                friends.clear();
                for (JsonElement e : o.getAsJsonArray("list")) {
                    JsonObject f = e.getAsJsonObject();
                    friends.add((f.get("online").getAsBoolean() ? "§a● " : "§7○ ") + f.get("n").getAsString());
                }
                for (JsonElement e : o.getAsJsonArray("requests")) friends.add("§eAnfrage von " + e.getAsString());
            }
            case "info" -> say("§d[SquizyyMod] " + o.get("text").getAsString());
        }
    }

    @Override public CompletionStage<?> onClose(WebSocket ws, int code, String reason) { socket = null; return null; }
    @Override public void onError(WebSocket ws, Throwable t) { socket = null; }
}
