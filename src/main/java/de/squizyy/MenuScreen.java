package de.squizyy;

import com.google.gson.*;
import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public class MenuScreen extends Screen {
    private static final String[] TABS = {"Start", "Preise", "Auktion", "Giveaway", "Freunde", "Global", "Clan", "Stats", "Spieler", "Optionen"};
    private static final int WHITE = 0xFFFFFFFF, GOLD = 0xFFFFAA00, GRAY = 0xFF9999AA;
    private static int tab;
    private String detail;
    private List<String> shown = List.of();
    private static String draftItem = "", draftMin = "", draftTime = "120";
    private boolean wasAuction;
    private record Btn(int x, int y, int w, String label, boolean selected, Runnable action) {
        boolean hit(double mx, double my) { return mx >= x && mx < x + w && my >= y && my < y + 19; }
    }
    private final List<Btn> buttons = new ArrayList<>();
    private final List<EditBox> boxes = new ArrayList<>();
    private int left, top, w, h, cx, cw, scroll;
    private final long opened = System.currentTimeMillis();
    private float marker = -1;
    private static final ItemStack[] ICONS = {new ItemStack(Items.COMPASS), new ItemStack(Items.EMERALD), new ItemStack(Items.GOLD_INGOT),
        new ItemStack(Items.FIREWORK_ROCKET), new ItemStack(Items.PLAYER_HEAD), new ItemStack(Items.ENDER_PEARL),
        new ItemStack(Items.SHIELD), new ItemStack(Items.NETHER_STAR), new ItemStack(Items.SPYGLASS), new ItemStack(Items.COMPARATOR)};

    public MenuScreen() { super(Component.literal("SquizyyMod")); }

    private void button(String label, int x, int y, int bw, Runnable action) {
        buttons.add(new Btn(x, y, bw, label, false, action));
    }

    private EditBox box(String hint, int x, int y, int bw, int max) {
        // Ohne Vanilla-Rahmen, den Hintergrund zeichnen wir selbst.
        EditBox b = new EditBox(font, x + 6, y + 5, bw - 12, 12, Component.literal(hint));
        b.setBordered(false);
        b.setMaxLength(max);
        b.setHint(Component.literal(hint));
        boxes.add(b);
        return addRenderableWidget(b);
    }

    private String value(int i) { return boxes.get(i).getValue().trim(); }

    @Override protected void init() {
        buttons.clear();
        boxes.clear();
        w = Math.min(440, width - 8);
        h = Math.min(260, height - 8);
        left = (width - w) / 2;
        top = (height - h) / 2;
        cx = left + 102;
        cw = w - 112;
        for (int i = 0; i < TABS.length; i++) {
            int t = i;
            buttons.add(new Btn(left + 6, top + 31 + i * 19, 84, TABS[i], tab == i,
                () -> { tab = t; scroll = 0; detail = null; rebuildWidgets(); }));
        }
        int y = top + h - 26;
        wasAuction = Events.auction;
        int y2 = y - 22, y3 = y - 44;
        switch (tab) {
            case 0 -> {
                int third = (cw - 8) / 3;
                button("Auktion", cx, y, third, () -> open(2));
                button("Giveaway", cx + third + 4, y, third, () -> open(3));
                button("Chat", cx + 2 * third + 8, y, third, () -> open(5));
            }
            case 1, 7 -> box(tab == 1 ? "Item suchen..." : "Spielername...", cx, y, cw, 40);
            case 2 -> {
                String say = "Ansagen: " + (Options.get("announce", "false").equals("true") ? "§aAN" : "§cAUS");
                Runnable toggleSay = () -> {
                    Options.set("announce", String.valueOf(!Options.get("announce", "false").equals("true")));
                    rebuildWidgets();
                };
                int half = (cw - 4) / 2, quarter = (cw - 12) / 4;
                if (Events.auction) {
                    button(Events.paused ? "Weiter" : "Pause", cx, y2, quarter, () -> { Events.pause(); rebuildWidgets(); });
                    button("+30s", cx + quarter + 4, y2, quarter, Events::extend);
                    button("Zuschlag", cx + 2 * (quarter + 4), y2, quarter, Events::finishAuction);
                    button("Abbrechen", cx + 3 * (quarter + 4), y2, quarter, Events::cancelAuction);
                    button(say, cx, y, half, toggleSay);
                    button("Rückzahlung", cx + half + 4, y, half, Events::copyRefund);
                } else {
                    EditBox item = box("Was wird versteigert?", cx, y3, cw - 74, 40);
                    item.setValue(draftItem);
                    item.setResponder(v -> draftItem = v);
                    button("Aus Hand", cx + cw - 70, y3, 70, () -> {
                        ItemStack held = minecraft.player.getMainHandItem();
                        if (!held.isEmpty()) item.setValue(held.getCount() + "x " + held.getHoverName().getString());
                    });
                    EditBox time = box("Sekunden", cx, y2, 50, 5);
                    time.setValue(draftTime);
                    time.setResponder(v -> draftTime = v);
                    button("1m", cx + 54, y2, 28, () -> time.setValue("60"));
                    button("2m", cx + 85, y2, 28, () -> time.setValue("120"));
                    button("5m", cx + 116, y2, 28, () -> time.setValue("300"));
                    EditBox min = box("Startgebot", cx + 148, y2, cw - 148, 12);
                    min.setValue(draftMin);
                    min.setResponder(v -> draftMin = v);
                    int third = (cw - 8) / 3;
                    button("Starten", cx, y, third, () -> {
                        if (draftItem.isBlank()) return;
                        long sec = Events.parse(draftTime);
                        Events.startAuction(draftItem.trim(), sec > 0 ? sec : 120, Events.parse(draftMin));
                        rebuildWidgets();
                    });
                    button(say, cx + third + 4, y, third, toggleSay);
                    button("Rückzahlung", cx + 2 * third + 8, y, third, Events::copyRefund);
                }
            }
            case 3 -> {
                box("Twitch-Kanal", cx, y3, cw - 84, 25).setValue(Options.get("twitch", ""));
                button("Verbinden", cx + cw - 80, y3, 80, () -> Events.connectTwitch(value(0)));
                box("Stichwort", cx, y2, 90, 25).setValue(Events.keyword);
                box("Sek. (0=manuell)", cx + 94, y2, 100, 5);
                button("Start/Stopp", cx + 198, y2, cw - 198, () -> {
                    if (!value(1).isEmpty()) Events.keyword = value(1);
                    Events.startGiveaway(Events.parse(value(2)));
                });
                int quarter = (cw - 12) / 4;
                button("Ziehen", cx, y, quarter, Events::draw);
                button("Leeren", cx + quarter + 4, y, quarter, () -> { Events.entries.clear(); Events.winner = ""; });
                button("Sub x2: " + (Events.subBonus ? "§aAN" : "§cAUS"), cx + 2 * (quarter + 4), y, quarter,
                    () -> { Events.subBonus = !Events.subBonus; rebuildWidgets(); });
                button("Nur Subs: " + (Events.subsOnly ? "§aAN" : "§cAUS"), cx + 3 * (quarter + 4), y, quarter,
                    () -> { Events.subsOnly = !Events.subsOnly; rebuildWidgets(); });
            }
            case 4 -> {
                box("Spielername", cx, y, cw - 148, 16);
                button("Add/Annehmen", cx + cw - 144, y, 86, () -> friend("add"));
                button("Entfernen", cx + cw - 54, y, 54, () -> friend("remove"));
            }
            case 5, 6 -> {
                box("Nachricht...", cx, y, cw - 60, 200);
                button("Senden", cx + cw - 56, y, 56, this::chat);
            }
            case 8 -> {
                box("Spielername (leer = Team & Kopfgelder)", cx, y2, cw, 16);
                int third = (cw - 8) / 3;
                button("Freund", cx, y, third, () -> Features.note(value(0), "freund"));
                button("Feind", cx + third + 4, y, third, () -> Features.note(value(0), "feind"));
                button("Neutral", cx + 2 * third + 8, y, third, () -> Features.note(value(0), "neutral"));
            }
            default -> {
                String[][] keys = {{"HUD", "hud"}, {"Koordinaten", "coords"}, {"Tooltip-Preise", "tooltip"}, {"Killstreak", "streak"},
                    {"Totems", "totem"}, {"FPS", "fps"}, {"Ping", "ping"}, {"CPS", "cps"}, {"Spielzeit", "playtime"}, {"Rechner", "calc"}};
                int half = (cw - 4) / 2;
                for (int i = 0; i < keys.length; i++) {
                    String key = keys[i][1];
                    button(keys[i][0] + ": " + (Options.on(key) ? "§aAN" : "§cAUS"), cx + (i % 2) * (half + 4), top + 30 + (i / 2) * 21, half,
                        () -> { Options.toggle(key); rebuildWidgets(); });
                }
                boolean gg = Options.get("autogg", "false").equals("true");
                button("Auto-GG: " + (gg ? "§aAN" : "§cAUS"), cx + half + 4, top + 135, half,
                    () -> { Options.set("autogg", String.valueOf(!gg)); rebuildWidgets(); });
                button("Farbe: " + Ui.NAMES[Ui.theme()], cx, top + 135 , half,
                    () -> { Options.set("theme", String.valueOf(Ui.theme() + 1)); rebuildWidgets(); });
                box("https://name.netlify.app", cx, top + 164, cw, 100).setValue(Net.url());
                button("Speichern & neu verbinden", cx, top + 185, 150, () -> Net.setUrl(value(0)));
            }
        }
        if (!boxes.isEmpty() && tab != 9) setInitialFocus(boxes.get(0));
    }

    private void open(int t) { tab = t; scroll = 0; rebuildWidgets(); }

    @Override public void tick() {
        if (tab == 2 && wasAuction != Events.auction) rebuildWidgets();
    }

    private void friend(String action) {
        if (!value(0).isEmpty()) Net.send("t", action, "name", value(0));
        boxes.get(0).setValue("");
    }

    private void chat() {
        if (!value(0).isEmpty()) Net.send("t", "chat", "ch", tab == 5 ? "global" : "clan", "text", value(0));
        boxes.get(0).setValue("");
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        for (Btn b : buttons) {
            if (b.hit(event.x(), event.y())) { b.action().run(); return true; }
        }
        // Klick auf eine Preiszeile öffnet die Details.
        if (tab == 1 && detail == null && event.x() >= cx && event.x() < cx + cw && event.y() >= top + 46) {
            int i = (int) (event.y() - top - 46) / 20;
            if (i < shown.size()) { detail = shown.get(i); scroll = 0; return true; }
        }
        return super.mouseClicked(event, doubled);
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (event.isConfirmation() && !boxes.isEmpty()) {
            if (tab == 4) friend("add");
            if (tab == 5 || tab == 6) chat();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        scroll = Math.max(0, scroll - (int) Math.signum(dy) * 2);
        return true;
    }

    private List<String> lines() {
        List<String> out = new ArrayList<>();
        switch (tab) {
            case 1 -> out.addAll(Features.itemDetails(detail));
            case 8 -> out.addAll(Features.profile(value(0)));
            case 2 -> {
                if (Events.auction) {
                    out.add("§6" + Events.item + (Events.paused ? " §ePAUSE" : " §f- noch " + Events.secondsLeft() + "s"));
                    out.add("§7Startgebot $" + Events.minBid + " | " + Events.bids.size() + " Bieter");
                    int place = 1;
                    for (var e : Events.ranking()) out.add((place == 1 ? "§6★ " : "§8" + place + ". ") + "§f" + e.getKey() + " §a$" + e.getValue() + (place++ == 1 ? " §6führt" : ""));
                } else {
                    if (!Events.refunds.isEmpty()) out.add("§eOffene Rückzahlungen: " + Events.refunds.size());
                    var past = new ArrayList<>(Events.history());
                    Collections.reverse(past);
                    out.addAll(past);
                }
            }
            case 3 -> {
                out.add("Twitch: " + Events.twitchStatus);
                out.add((Events.giveaway ? "§aläuft" : "§7gestoppt") + " §f| Teilnehmer: " + Events.entries.size()
                    + (Events.drawAt > 0 ? " | noch " + Math.max(0, (Events.drawAt - System.currentTimeMillis()) / 1000) + "s" : ""));
                if (!Events.winner.isEmpty()) out.add("§d§lGewinner: " + Events.winner + (Events.answered ? " §a✔ hat sich gemeldet" : " §7wartet..."));
                Events.entries.forEach((n, t) -> out.add(n + (t > 1 ? " §dx" + t : "")));
            }
            case 4 -> out.addAll(Net.friends);
            case 5 -> out.addAll(Net.global);
            case 6 -> out.addAll(Net.clan);
            case 7 -> {
                JsonObject all = Data.stats.getAsJsonObject("top");
                if (all == null) return List.of("Lade Daten...");
                String search = value(0).toLowerCase(Locale.ROOT);
                for (var cat : all.entrySet()) {
                    out.add("§6" + cat.getKey().toUpperCase(Locale.ROOT));
                    int rank = 0;
                    for (JsonElement el : cat.getValue().getAsJsonArray()) {
                        rank++;
                        JsonObject e = el.getAsJsonObject();
                        String name = e.get("name").getAsString();
                        if (name.toLowerCase(Locale.ROOT).contains(search)) out.add((rank == 1 ? "§6★ " : rank == 2 ? "§f★ " : rank == 3 ? "§c★ " : "§8" + rank + ". ") + "§f" + name + " §7" + e.get("value").getAsString());
                    }
                }
            }
        }
        return out;
    }

    private void prices(GuiGraphics g) {
        String search = value(0).toLowerCase(Locale.ROOT).replace(' ', '_');
        List<String> ids = Data.market.keySet().stream()
            .filter(id -> id.contains(search) && Data.market.get(id) >= 0)
            .sorted(Comparator.comparing((String id) -> Data.average(id) == null).thenComparing(id -> id))
            .toList();
        g.drawString(font, "ITEM", cx + 24, top + 34, GRAY);
        g.drawString(font, "MARKT", cx + cw - 140, top + 34, GRAY);
        g.drawString(font, "AH-SCHNITT", cx + cw - 70, top + 34, GRAY);
        int rows = Math.max(1, (h - 78) / 20);
        scroll = Math.min(scroll, Math.max(0, ids.size() - rows));
        shown = ids.subList(scroll, Math.min(ids.size(), scroll + rows));
        for (int i = 0; i < rows && scroll + i < ids.size(); i++) {
            String id = ids.get(scroll + i);
            ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(id)));
            int y = top + 46 + i * 20;
            Ui.round(g, cx, y, cw - 6, 18, 0xFF1C1C2C);
            g.renderItem(stack, cx + 3, y + 1);
            String name = stack.isEmpty() ? id : stack.getHoverName().getString();
            g.drawString(font, font.plainSubstrByWidth(name, cw - 170), cx + 24, y + 5, WHITE);
            g.drawString(font, Data.money(Data.market.get(id)), cx + cw - 140, y + 5, GOLD);
            double[] avg = Data.average(id);
            g.drawString(font, avg == null ? "-" : Data.money(avg[0]), cx + cw - 70, y + 5, avg == null ? GRAY : 0xFF55FF99);
        }
        scrollbar(g, top + 46, rows * 20, ids.size(), rows, scroll);
    }

    private void home(GuiGraphics g) {
        String me = minecraft.getUser().getName();
        Ui.card(g, cx, top + 34, cw, 46);
        g.drawString(font, "Willkommen zurück,", cx + 10, top + 42, GRAY);
        g.drawString(font, "§l" + me, cx + 10, top + 55, WHITE);
        String badge = Trusted.logo(me);
        if (badge != null) {
            g.pose().pushMatrix();
            g.pose().translate(cx + cw - 80f, top + 44f);
            g.pose().scale(2f, 2f);
            g.drawString(font, badge, 0, 0, WHITE);
            g.pose().popMatrix();
        }
        String[][] cards = {
            {"AUKTION", Events.auction ? "§a" + Events.item : "§7keine"},
            {"GIVEAWAY", Events.giveaway ? "§d" + Events.entries.size() + " dabei" : "§7aus"},
            {"FREUNDE ONLINE", "§a" + Net.friends.stream().filter(f -> f.startsWith("§a")).count()},
            {"RÜCKZAHLUNGEN", Events.refunds.isEmpty() ? "§7keine" : "§e" + Events.refunds.size() + " offen"}};
        int half = (cw - 4) / 2;
        for (int i = 0; i < 4; i++) {
            int x = cx + (i % 2) * (half + 4), y = top + 86 + (i / 2) * 38;
            Ui.card(g, x, y, half, 34);
            g.drawString(font, cards[i][0], x + 9, y + 6, GRAY);
            g.drawString(font, font.plainSubstrByWidth(cards[i][1], half - 14), x + 9, y + 20, WHITE);
        }
    }

    private void scrollbar(GuiGraphics g, int y, int height, int total, int rows, int pos) {
        if (total <= rows) return;
        int size = Math.max(12, height * rows / total);
        int offset = (height - size) * pos / (total - rows);
        g.fill(cx + cw - 2, y, cx + cw, y + height, 0x30FFFFFF);
        g.fill(cx + cw - 2, y + offset, cx + cw, y + offset + size, Ui.a());
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        // Kurzes Hereingleiten beim Öffnen.
        float t = Math.min(1f, (System.currentTimeMillis() - opened) / 220f);
        g.pose().pushMatrix();
        g.pose().translate(0f, (1 - t) * (1 - t) * 24);
        Ui.round(g, left - 3, top - 3, w + 6, h + 6, (Ui.a() & 0xFFFFFF) | 0x30000000);
        Ui.round(g, left - 1, top - 1, w + 2, h + 2, Ui.a());
        Ui.round(g, left, top, w, h, 0xFA0E0E18);
        g.fill(left, top + 27, left + 96, top + h - 2, 0xFF141422);
        g.fillGradient(left + 96, top + 27, left + w, top + 90, (Ui.a() & 0xFFFFFF) | 0x28000000, 0x00000000);
        Ui.gradient(g, left + 2, top + 26, w - 4, 2);
        g.drawString(font, "§l✦ SQUIZYYMOD", left + 9, top + 6, Ui.a());
        g.drawString(font, "by xCrazySquizyy", left + 9, top + 16, GRAY);
        g.drawString(font, "§l" + TABS[tab], cx, top + 10, WHITE);
        Ui.round(g, left + w - 64, top + 6, 56, 15, Net.online ? 0xFF123A25 : 0xFF3A1620);
        g.drawCenteredString(font, Net.online ? "§a● Online" : "§c● Offline", left + w - 36, top + 10, WHITE);
        // Markierung gleitet zum aktiven Reiter.
        float target = top + 31 + tab * 19;
        marker = marker < 0 ? target : marker + (target - marker) * Math.min(1f, delta * 0.6f);
        Ui.gradient(g, left + 6, Math.round(marker), 84, 19);
        for (int i = 0; i < buttons.size(); i++) {
            Btn b = buttons.get(i);
            boolean hover = b.hit(mouseX, mouseY);
            if (i < TABS.length) {
                if (hover && !b.selected()) Ui.round(g, b.x(), b.y(), b.w(), 19, 0xFF25253A);
                int shift = hover && !b.selected() ? 2 : 0;
                g.renderItem(ICONS[i], b.x() + 3 + shift, b.y() + 2);
                g.drawString(font, b.label(), b.x() + 23 + shift, b.y() + 6, b.selected() || hover ? WHITE : GRAY);
            } else {
                Ui.round(g, b.x(), b.y(), b.w(), 19, hover ? Ui.a() : 0xFF2C2C44);
                if (!hover) g.fill(b.x() + 3, b.y() + 17, b.x() + b.w() - 3, b.y() + 18, Ui.b());
                g.drawCenteredString(font, b.label(), b.x() + b.w() / 2, b.y() + 5, WHITE);
            }
        }
        for (EditBox box : boxes) {
            Ui.round(g, box.getX() - 7, box.getY() - 6, box.getWidth() + 14, 20, box.isFocused() ? Ui.a() : 0xFF35354F);
            Ui.round(g, box.getX() - 6, box.getY() - 5, box.getWidth() + 12, 18, 0xFF181828);
        }
        super.render(g, mouseX, mouseY, delta);
        content(g);
        g.pose().popMatrix();
    }

    private void content(GuiGraphics g) {
        if (tab == 0) { home(g); return; }
        if (tab == 1 && detail == null) { prices(g); return; }
        if (tab == 9) {
            g.drawString(font, "NETLIFY-ADRESSE", cx, top + 156, GRAY);
            g.drawString(font, font.plainSubstrByWidth(Net.status, cw), cx, top + 210, GRAY);
            return;
        }
        List<String> list = lines();
        int bottom = tab == 2 || tab == 3 ? 76 : tab == 8 ? 54 : 32;
        int rows = Math.max(1, (h - 34 - bottom) / 14);
        int max = Math.max(0, list.size() - rows);
        scroll = Math.min(scroll, max);
        int start = tab == 5 || tab == 6 ? max - scroll : scroll;
        for (int i = 0; i < rows && start + i < list.size(); i++) {
            int y = top + 34 + i * 14;
            Ui.round(g, cx, y, cw - 6, 13, (start + i) % 2 == 0 ? 0xFF1C1C2C : 0xFF171724);
            g.drawString(font, font.plainSubstrByWidth(list.get(start + i), cw - 16), cx + 5, y + 3, WHITE);
        }
        scrollbar(g, top + 34, rows * 14, list.size(), rows, start);
        if (list.isEmpty()) {
            g.renderItem(ICONS[tab], cx + cw / 2 - 8, top + h / 2 - 30);
            g.drawCenteredString(font, !Net.online && tab >= 4 && tab <= 6 ? "§cOffline: siehe Optionen" : "Noch nichts da.",
                cx + cw / 2, top + h / 2 - 8, GRAY);
        }
    }

    @Override public boolean isPauseScreen() { return false; }
}
