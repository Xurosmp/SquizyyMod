package de.squizyy;

import java.net.URI;
import java.net.http.WebSocket;
import java.nio.file.*;
import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.CompletionStage;
import java.util.regex.*;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/** Auktion (Gebote per /pay) und Twitch-Giveaway. Autor: xCrazySquizyy */
public final class Events {
    // Nur Zeilen, die so BEGINNEN. Spielerchat ("Name: ...") zählt damit nicht als Zahlung.
    private static final String[] PAY = {
        "^(?:\\[[\\w. ]* head\\]|[^\\w\\[])*(?<name>\\.?\\w{3,16}) hat dir (?<betrag>[\\d.,]+[kKmMbB]?) ?\\$ gegeben\\.?\\s*$"
    };
    private static final Path LOG = FabricLoader.getInstance().getConfigDir().resolve("squizyymod_verlauf.txt");

    static boolean auction;
    static String item = "";
    static long end, minBid;
    static final Map<String, Long> bids = new HashMap<>();
    static final Deque<String> refunds = new ArrayDeque<>();

    static boolean giveaway;
    static String keyword = "!join", winner = "", twitchStatus = "§7nicht verbunden";
    static final Set<String> entries = new LinkedHashSet<>();
    private static volatile WebSocket twitch;

    static void init() {
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay) onMessage(message.getString().replaceAll("§.", ""));
        });
    }

    static long parse(String s) {
        s = s.toLowerCase(Locale.ROOT).replaceAll("[$ ]", "");
        long factor = s.endsWith("k") ? 1_000 : s.endsWith("m") ? 1_000_000 : s.endsWith("b") ? 1_000_000_000 : 1;
        if (factor > 1) s = s.substring(0, s.length() - 1);
        else s = s.replaceAll("[.,](?=\\d{3}(\\D|$))", "");
        try { return Math.round(Double.parseDouble(s.replace(',', '.')) * factor); }
        catch (NumberFormatException e) { return 0; }
    }

    private static void onMessage(String text) {
        String own = Options.get("pay", "");
        for (String regex : own.isEmpty() ? PAY : new String[]{own}) {
            Matcher m = Pattern.compile(regex).matcher(text);
            if (!m.find()) continue;
            String name = m.group("name");
            long amount = parse(m.group("betrag"));
            if (amount <= 0) return;
            if (!auction) {
                if (!refunds.isEmpty()) Net.say("§cZahlung nach Auktionsende von " + name + ": $" + amount);
                return;
            }
            bids.merge(name, amount, Long::sum);
            // Anti-Snipe: Gebot kurz vor Schluss verlängert auf 15 Sekunden.
            end = Math.max(end, System.currentTimeMillis() + 15_000);
            return;
        }
    }

    static void startAuction(String what, long seconds, long min) {
        item = what; minBid = min; bids.clear(); refunds.clear();
        end = System.currentTimeMillis() + seconds * 1000;
        auction = true;
    }

    static List<Map.Entry<String, Long>> ranking() {
        return bids.entrySet().stream().sorted(Map.Entry.<String, Long>comparingByValue().reversed()).toList();
    }

    static void finishAuction() {
        if (!auction) return;
        auction = false;
        var r = ranking();
        boolean sold = !r.isEmpty() && r.get(0).getValue() >= minBid;
        String result = item + ": " + (sold ? r.get(0).getKey() + " für $" + r.get(0).getValue() : "nicht verkauft");
        for (int i = sold ? 1 : 0; i < r.size(); i++) refunds.add("/pay " + r.get(i).getKey() + " " + r.get(i).getValue());
        Net.say("§6[Auktion] " + result);
        try { Files.writeString(LOG, result + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND); }
        catch (Exception ignored) { }
    }

    static List<String> history() {
        try { return Files.readAllLines(LOG); } catch (Exception e) { return List.of(); }
    }

    /** Kopiert den nächsten Rückzahl-Befehl; gesendet wird er von dir selbst. */
    static void copyRefund() {
        String cmd = refunds.poll();
        if (cmd == null) return;
        Minecraft.getInstance().keyboardHandler.setClipboard(cmd);
        Net.say("§eKopiert: " + cmd);
    }

    static void connectTwitch(String channel) {
        if (!channel.matches("\\w{1,25}")) { twitchStatus = "§cUngültiger Kanalname"; return; }
        if (twitch != null) twitch.abort();
        twitch = null;
        Options.set("twitch", channel);
        twitchStatus = "§everbinde...";
        Data.HTTP.newWebSocketBuilder()
            .buildAsync(URI.create("wss://irc-ws.chat.twitch.tv:443"), new Chat(channel.toLowerCase(Locale.ROOT)))
            .exceptionally(t -> { twitchStatus = "§cVerbindung fehlgeschlagen"; return null; });
    }

    /** Liest den Twitch-Chat anonym, ohne Login oder Token. */
    private static final class Chat implements WebSocket.Listener {
        private final String channel;
        private final StringBuilder buffer = new StringBuilder();
        Chat(String channel) { this.channel = channel; }

        @Override public void onOpen(WebSocket ws) {
            twitch = ws;
            ws.sendText("NICK justinfan" + (10000 + new SecureRandom().nextInt(80000)), true)
                .thenCompose(w -> w.sendText("JOIN #" + channel, true));
            twitchStatus = "§a#" + channel;
            ws.request(1);
        }

        @Override public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
            buffer.append(data);
            if (last) {
                for (String line : buffer.toString().split("\r\n")) {
                    if (line.startsWith("PING")) ws.sendText("PONG :tmi.twitch.tv", true);
                    Matcher m = Pattern.compile("^:(\\w+)!\\S+ PRIVMSG #\\w+ :(.*)$").matcher(line);
                    if (m.find()) Minecraft.getInstance().execute(() -> {
                        if (giveaway && m.group(2).trim().equalsIgnoreCase(keyword)) entries.add(m.group(1));
                    });
                }
                buffer.setLength(0);
            }
            ws.request(1);
            return null;
        }

        @Override public CompletionStage<?> onClose(WebSocket ws, int code, String reason) {
            if (twitch == ws) twitchStatus = "§cgetrennt";
            return null;
        }
        @Override public void onError(WebSocket ws, Throwable t) { if (twitch == ws) twitchStatus = "§cgetrennt"; }
    }

    static void draw() {
        if (entries.isEmpty()) return;
        giveaway = false;
        winner = new ArrayList<>(entries).get(new SecureRandom().nextInt(entries.size()));
        entries.remove(winner); // "Neu ziehen" trifft jemand anderen
        Net.say("§d[Giveaway] Gewinner: " + winner);
    }

    static void tick() {
        if (auction && System.currentTimeMillis() >= end) finishAuction();
    }

    static void hud(GuiGraphics g) {
        List<String> lines = new ArrayList<>();
        if (auction) {
            lines.add("§6§l" + item + " §f" + Math.max(0, (end - System.currentTimeMillis()) / 1000) + "s");
            var r = ranking();
            for (int i = 0; i < Math.min(3, r.size()); i++) lines.add((i + 1) + ". " + r.get(i).getKey() + " §a$" + r.get(i).getValue());
            if (r.isEmpty()) lines.add("§7Gebote per /pay, ab $" + minBid);
        }
        if (giveaway) lines.add("§d§lGiveaway §f" + keyword + " §7(" + entries.size() + ")");
        if (lines.isEmpty()) return;
        var font = Minecraft.getInstance().font;
        int w = lines.stream().mapToInt(font::width).max().orElse(0) + 10;
        int x = g.guiWidth() - w - 4;
        g.fill(x, 4, x + w, 10 + lines.size() * 11, 0xB0101018);
        g.fill(x, 4, x + 2, 10 + lines.size() * 11, 0xFFFFAA00);
        for (int i = 0; i < lines.size(); i++) g.drawString(font, lines.get(i), x + 6, 8 + i * 11, 0xFFFFFFFF);
    }
}
