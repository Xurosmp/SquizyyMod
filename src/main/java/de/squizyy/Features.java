package de.squizyy;

import com.google.gson.*;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import java.nio.file.*;
import java.text.SimpleDateFormat;
import java.util.*;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.event.client.player.ClientPreAttackCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.Items;

/** Killstreak, Zähler, Profile, Notizen, "zuletzt online" und Preisvergleich. */
public final class Features {
    private static final Path SEEN = FabricLoader.getInstance().getConfigDir().resolve("squizyymod_seen.properties");
    private static final Properties seen = new Properties();
    private static final Deque<Long> clicks = new ArrayDeque<>();
    private static final long started = System.currentTimeMillis();
    private static int streak, ticks;
    private static long lastGg;

    static int number(String key) {
        try { return Integer.parseInt(Options.get(key, "0")); } catch (NumberFormatException e) { return 0; }
    }

    static void init() {
        try (var in = Files.newInputStream(SEEN)) { seen.load(in); } catch (Exception ignored) { }
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> { if (!overlay) death(message); });
        ClientPreAttackCallback.EVENT.register((mc, player, count) -> {
            for (int i = 0; i < count; i++) clicks.add(System.currentTimeMillis());
            return false;
        });
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (++ticks % 200 != 0 || mc.getConnection() == null) return;
            String now = String.valueOf(System.currentTimeMillis());
            for (var p : mc.getConnection().getOnlinePlayers()) seen.setProperty(p.getProfile().name().toLowerCase(Locale.ROOT), now);
            if (ticks % 1200 == 0) try (var out = Files.newOutputStream(SEEN)) { seen.store(out, null); } catch (Exception ignored) { }
        });
        ClientCommandRegistrationCallback.EVENT.register((d, access) -> {
            d.register(ClientCommandManager.literal("profit")
                .then(ClientCommandManager.argument("einkauf", DoubleArgumentType.doubleArg(0))
                .then(ClientCommandManager.argument("verkauf", DoubleArgumentType.doubleArg(0))
                .then(ClientCommandManager.argument("menge", DoubleArgumentType.doubleArg(1)).executes(c -> {
                    double buy = DoubleArgumentType.getDouble(c, "einkauf"), sell = DoubleArgumentType.getDouble(c, "verkauf");
                    Net.say("§6Gewinn: " + Data.money((sell - buy) * DoubleArgumentType.getDouble(c, "menge")));
                    return 1;
                })))));
            d.register(ClientCommandManager.literal("wert").executes(c -> {
                var held = Minecraft.getInstance().player.getMainHandItem();
                String id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(held.getItem()).getPath();
                Double price = Data.market.get(id);
                Net.say(price == null || price < 0 ? "Kein Marktwert bekannt."
                    : "§6" + held.getCount() + "x " + id + " ≈ " + Data.money(price * held.getCount()));
                return 1;
            }));
        });
    }

    private static void death(Component message) {
        var mc = Minecraft.getInstance();
        if (mc.player == null) return;
        String me = mc.getUser().getName(), victim = null, killer = null;
        if (message.getContents() instanceof TranslatableContents t && t.getKey().startsWith("death.")) {
            Object[] a = t.getArgs();
            if (a.length > 0 && a[0] instanceof Component c) victim = c.getString();
            if (a.length > 1 && a[1] instanceof Component c) killer = c.getString();
        } else {
            var m = java.util.regex.Pattern.compile("^\\W*(\\.?\\w{3,16}) (?:wurde von|was slain by|was killed by) (\\.?\\w{3,16})")
                .matcher(message.getString().replaceAll("§.", ""));
            if (m.find()) { victim = m.group(1); killer = m.group(2); }
        }
        if (victim == null) return;
        if (victim.contains(me)) {
            streak = 0;
            Options.set("deaths", String.valueOf(number("deaths") + 1));
        } else if (killer != null && killer.contains(me)) {
            streak++;
            Options.set("kills", String.valueOf(number("kills") + 1));
            Options.set("best", String.valueOf(Math.max(streak, number("best"))));
            if (Options.get("autogg", "false").equals("true") && System.currentTimeMillis() - lastGg > 10_000) {
                lastGg = System.currentTimeMillis();
                mc.player.connection.sendChat("gg");
            }
        }
    }

    // ---------- Markierungen ----------
    static void note(String name, String mark) {
        if (!name.isBlank()) Options.set("note." + name.toLowerCase(Locale.ROOT), mark);
    }

    private static List<JsonObject> list(String key) {
        List<JsonObject> out = new ArrayList<>();
        if (Data.stats.has(key)) for (JsonElement e : Data.stats.getAsJsonArray(key)) out.add(e.getAsJsonObject());
        return out;
    }

    private static String teamRole(String name) {
        for (var t : list("team")) if (t.get("name").getAsString().equalsIgnoreCase(name))
            return t.getAsJsonArray("roles").get(0).getAsString();
        return null;
    }

    /** Namensfarbe: Feind rot, Freund grün, Server-Team gold, sonst null. */
    public static ChatFormatting color(String name) {
        String mark = Options.get("note." + name.toLowerCase(Locale.ROOT), "");
        if (mark.equals("feind")) return ChatFormatting.RED;
        if (mark.equals("freund")) return ChatFormatting.GREEN;
        return teamRole(name) != null ? ChatFormatting.GOLD : null;
    }

    private static String lastSeen(String name) {
        var con = Minecraft.getInstance().getConnection();
        if (con != null) for (var p : con.getOnlinePlayers())
            if (p.getProfile().name().equalsIgnoreCase(name)) return "§ajetzt online";
        String t = seen.getProperty(name.toLowerCase(Locale.ROOT));
        return t == null ? "§7noch nie gesehen" : new SimpleDateFormat("dd.MM. HH:mm").format(new Date(Long.parseLong(t)));
    }

    /** Profil eines Spielers; ohne Name die Übersicht mit Team und Kopfgeldern. */
    static List<String> profile(String name) {
        List<String> out = new ArrayList<>();
        if (name.isBlank()) {
            out.add("§6TEAM");
            for (var t : list("team")) out.add(t.get("name").getAsString() + " §e" + teamRole(t.get("name").getAsString())
                + " §7- " + lastSeen(t.get("name").getAsString()));
            out.add("§6KOPFGELDER");
            for (var b : list("bounties")) out.add(b.get("name").getAsString() + " §c" + Data.money(b.get("amount").getAsDouble()));
            return out;
        }
        out.add("§6§l" + name);
        out.add("Zuletzt online: " + lastSeen(name));
        out.add("Markierung: " + Options.get("note." + name.toLowerCase(Locale.ROOT), "keine"));
        String role = teamRole(name);
        if (role != null) out.add("Server-Team: §e" + role);
        for (var c : list("clanlist")) for (JsonElement m : c.getAsJsonArray("members")) {
            var o = m.getAsJsonObject();
            if (o.get("name").getAsString().equalsIgnoreCase(name))
                out.add("Clan: §b" + c.get("name").getAsString() + " §7(" + o.get("role").getAsString() + ", "
                    + c.getAsJsonArray("members").size() + " Mitglieder)");
        }
        var top = Data.stats.getAsJsonObject("top");
        if (top != null) for (String cat : new String[]{"kills", "spielzeit", "geld", "gems"}) {
            String value = "§7nicht in der Top-Liste";
            if (top.has(cat)) for (JsonElement e : top.getAsJsonArray(cat))
                if (e.getAsJsonObject().get("name").getAsString().equalsIgnoreCase(name))
                    value = e.getAsJsonObject().get("value").getAsString();
            out.add(Character.toUpperCase(cat.charAt(0)) + cat.substring(1) + ": " + value);
        }
        for (var b : list("bounties")) if (b.get("name").getAsString().equalsIgnoreCase(name))
            out.add("§cKopfgeld: " + Data.money(b.get("amount").getAsDouble()));
        return out;
    }

    // ---------- Economy ----------
    static List<String> itemDetails(String id) {
        List<String> out = new ArrayList<>();
        out.add("§6§l" + id + " §7(Klick auf \"Preise\" = zurück)");
        out.addAll(Data.priceLines(id));
        out.add("§6GÜNSTIGSTE ANGEBOTE (pro Stück)");
        list("ah").stream().filter(a -> a.get("item").getAsString().equals(id) && a.get("buyNow").getAsDouble() > 0)
            .sorted(Comparator.comparingDouble(a -> a.get("buyNow").getAsDouble() / a.get("amount").getAsInt())).limit(5)
            .forEach(a -> out.add(Data.money(a.get("buyNow").getAsDouble() / a.get("amount").getAsInt()) + " §7x"
                + a.get("amount").getAsInt() + " von " + a.get("seller").getAsString()));
        out.add("§6KAUFAUFTRÄGE (hier kannst du liefern)");
        list("orders").stream().filter(o -> o.get("item").getAsString().equals(id))
            .sorted(Comparator.comparingDouble(o -> -o.get("price").getAsDouble())).limit(5)
            .forEach(o -> out.add(Data.money(o.get("price").getAsDouble()) + " §7von " + o.get("owner").getAsString()));
        out.add("§6PREISVERLAUF (Marktpreis)");
        for (double[] h : Data.history.getOrDefault(id, List.of()))
            out.add(new SimpleDateFormat("dd.MM. HH:mm").format(new Date((long) h[0])) + "  " + Data.money(h[1]));
        return out;
    }

    // ---------- HUD ----------
    static void hud(GuiGraphics g, int y) {
        var mc = Minecraft.getInstance();
        long now = System.currentTimeMillis();
        while (!clicks.isEmpty() && now - clicks.peekFirst() > 1000) clicks.removeFirst();
        List<String> lines = new ArrayList<>();
        if (Options.on("streak")) lines.add("§cKillstreak §f" + streak + " §7(Best " + number("best") + ") K/D " + number("kills") + "/" + number("deaths"));
        if (Options.on("totem")) {
            int totems = 0;
            var inv = mc.player.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++)
                if (inv.getItem(i).is(Items.TOTEM_OF_UNDYING)) totems += inv.getItem(i).getCount();
            lines.add("§6Totems §f" + totems);
        }
        StringBuilder info = new StringBuilder();
        if (Options.on("fps")) info.append("§7FPS §f").append(mc.getFps()).append("  ");
        if (Options.on("ping") && mc.getConnection() != null) {
            var p = mc.getConnection().getPlayerInfo(mc.player.getUUID());
            if (p != null) info.append("§7Ping §f").append(p.getLatency()).append("  ");
        }
        if (Options.on("cps")) info.append("§7CPS §f").append(clicks.size());
        if (info.length() > 0) lines.add(info.toString().trim());
        if (Options.on("playtime")) {
            long min = (now - started) / 60_000;
            lines.add("§7Spielzeit §f" + min / 60 + "h " + min % 60 + "m");
        }
        if (lines.isEmpty()) return;
        int w = lines.stream().mapToInt(mc.font::width).max().orElse(0) + 14;
        Ui.card(g, 4, y, w, 6 + lines.size() * 10);
        for (int i = 0; i < lines.size(); i++) g.drawString(mc.font, lines.get(i), 11, y + 4 + i * 10, 0xFFFFFFFF);
    }
}
