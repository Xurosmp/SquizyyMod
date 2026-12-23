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

public class MenuScreen extends Screen {
    private static final String[] TABS = {"Preise", "Auktion", "Giveaway", "Freunde", "Global", "Clan", "Stats", "Optionen"};
    private static final int WHITE = 0xFFFFFFFF, ACCENT = 0xFF9B5CFF, GOLD = 0xFFFFAA00, GRAY = 0xFF9999AA;
    private static int tab;
    private record Btn(int x, int y, int w, String label, boolean selected, Runnable action) {
        boolean hit(double mx, double my) { return mx >= x && mx < x + w && my >= y && my < y + 18; }
    }
    private final List<Btn> buttons = new ArrayList<>();
    private final List<EditBox> boxes = new ArrayList<>();
    private int left, top, w, h, cx, cw, scroll;

    public MenuScreen() { super(Component.literal("SquizyyMod")); }

    private void button(String label, int x, int y, int bw, Runnable action) {
        buttons.add(new Btn(x, y, bw, label, false, action));
    }

    private EditBox box(String hint, int x, int y, int bw, int max) {
        EditBox b = new EditBox(font, x, y, bw, 18, Component.literal(hint));
        b.setMaxLength(max);
        b.setHint(Component.literal(hint));
        boxes.add(b);
        return addRenderableWidget(b);
    }

    private String value(int i) { return boxes.get(i).getValue().trim(); }

    @Override protected void init() {
        buttons.clear();
        boxes.clear();
        w = Math.min(400, width - 8);
        h = Math.min(230, height - 8);
        left = (width - w) / 2;
        top = (height - h) / 2;
        cx = left + 82;
        cw = w - 90;
        for (int i = 0; i < TABS.length; i++) {
            int t = i;
            buttons.add(new Btn(left + 6, top + 28 + i * 21, 68, TABS[i], tab == i,
                () -> { tab = t; scroll = 0; rebuildWidgets(); }));
        }
        int y = top + h - 24;
        switch (tab) {
            case 0, 6 -> box(tab == 0 ? "Item suchen..." : "Spielername...", cx, y, cw, 40);
            case 1 -> {
                if (Events.auction) button("Auktion beenden", cx, y, 110, () -> { Events.finishAuction(); rebuildWidgets(); });
                else {
                    box("Was wird versteigert?", cx, y - 22, cw, 40);
                    box("Sekunden", cx, y, 56, 5);
                    box("Mindestgebot", cx + 60, y, 80, 12);
                    button("Starten", cx + 144, y, 60, () -> {
                        long sec = Events.parse(value(1));
                        if (value(0).isEmpty()) return;
                        Events.startAuction(value(0), sec > 0 ? sec : 120, Events.parse(value(2)));
                        rebuildWidgets();
                    });
                    button("Rückzahlung", cx + 208, y, cw - 208, Events::copyRefund);
                }
            }
            case 2 -> {
                box("Twitch-Kanal", cx, y - 22, cw - 84, 25).setValue(Options.get("twitch", ""));
                button("Verbinden", cx + cw - 80, y - 22, 80, () -> Events.connectTwitch(value(0)));
                box("Stichwort", cx, y, 80, 25).setValue(Events.keyword);
                button("Start/Stopp", cx + 84, y, 72, () -> {
                    if (!value(1).isEmpty()) Events.keyword = value(1);
                    Events.giveaway = !Events.giveaway;
                });
                button("Ziehen", cx + 160, y, 56, Events::draw);
                button("Leeren", cx + 220, y, cw - 220, () -> { Events.entries.clear(); Events.winner = ""; });
            }
            case 3 -> {
                box("Spielername", cx, y, cw - 148, 16);
                button("Add/Annehmen", cx + cw - 144, y, 86, () -> friend("add"));
                button("Entfernen", cx + cw - 54, y, 54, () -> friend("remove"));
            }
            case 4, 5 -> {
                box("Nachricht...", cx, y, cw - 60, 200);
                button("Senden", cx + cw - 56, y, 56, this::chat);
            }
            default -> {
                toggle("HUD (Haltbarkeit)", "hud", top + 28);
                toggle("Koordinaten", "coords", top + 49);
                toggle("Preise im Tooltip", "tooltip", top + 70);
                box("https://name.netlify.app", cx, top + 112, cw, 100).setValue(Net.url());
                button("Speichern & neu verbinden", cx, top + 134, 150, () -> Net.setUrl(value(0)));
            }
        }
        if (!boxes.isEmpty() && tab != 7) setInitialFocus(boxes.get(0));
    }

    private void toggle(String label, String key, int y) {
        button(label + ": " + (Options.on(key) ? "§aAN" : "§cAUS"), cx, y, 150, () -> { Options.toggle(key); rebuildWidgets(); });
    }

    private void friend(String action) {
        if (!value(0).isEmpty()) Net.send("t", action, "name", value(0));
        boxes.get(0).setValue("");
    }

    private void chat() {
        if (!value(0).isEmpty()) Net.send("t", "chat", "ch", tab == 4 ? "global" : "clan", "text", value(0));
        boxes.get(0).setValue("");
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        for (Btn b : buttons) {
            if (b.hit(event.x(), event.y())) { b.action().run(); return true; }
        }
        return super.mouseClicked(event, doubled);
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (event.isConfirmation() && !boxes.isEmpty()) {
            if (tab == 3) friend("add");
            if (tab == 4 || tab == 5) chat();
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
            case 1 -> {
                if (Events.auction) {
                    out.add("§6" + Events.item + " §f- noch " + Math.max(0, (Events.end - System.currentTimeMillis()) / 1000) + "s");
                    for (var e : Events.ranking()) out.add(e.getKey() + " §a$" + e.getValue());
                } else {
                    if (!Events.refunds.isEmpty()) out.add("§eOffene Rückzahlungen: " + Events.refunds.size());
                    var past = new ArrayList<>(Events.history());
                    Collections.reverse(past);
                    out.addAll(past);
                }
            }
            case 2 -> {
                out.add("Twitch: " + Events.twitchStatus);
                out.add((Events.giveaway ? "§aläuft" : "§7gestoppt") + " §f| Teilnehmer: " + Events.entries.size());
                if (!Events.winner.isEmpty()) out.add("§d§lGewinner: " + Events.winner);
                out.addAll(Events.entries);
            }
            case 3 -> out.addAll(Net.friends);
            case 4 -> out.addAll(Net.global);
            case 5 -> out.addAll(Net.clan);
            case 6 -> {
                JsonObject all = Data.stats.getAsJsonObject("top");
                if (all == null) return List.of("Lade Daten...");
                String search = value(0).toLowerCase(Locale.ROOT);
                for (var cat : all.entrySet()) {
                    out.add("§6" + cat.getKey().toUpperCase(Locale.ROOT));
                    for (JsonElement el : cat.getValue().getAsJsonArray()) {
                        JsonObject e = el.getAsJsonObject();
                        String name = e.get("name").getAsString();
                        if (name.toLowerCase(Locale.ROOT).contains(search)) out.add(name + " §7" + e.get("value").getAsString());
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
        g.drawString(font, "Item", cx + 22, top + 28, GRAY);
        g.drawString(font, "Markt", cx + cw - 130, top + 28, GRAY);
        g.drawString(font, "AH-Schnitt", cx + cw - 62, top + 28, GRAY);
        int rows = Math.max(1, (h - 68) / 18);
        scroll = Math.min(scroll, Math.max(0, ids.size() - rows));
        for (int i = 0; i < rows && scroll + i < ids.size(); i++) {
            String id = ids.get(scroll + i);
            ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(id)));
            int y = top + 40 + i * 18;
            if (i % 2 == 0) g.fill(cx, y - 1, cx + cw, y + 17, 0x30FFFFFF);
            g.renderItem(stack, cx + 2, y);
            String name = stack.isEmpty() ? id : stack.getHoverName().getString();
            g.drawString(font, font.plainSubstrByWidth(name, cw - 156), cx + 22, y + 4, WHITE);
            g.drawString(font, Data.money(Data.market.get(id)), cx + cw - 130, y + 4, GOLD);
            double[] avg = Data.average(id);
            g.drawString(font, avg == null ? "-" : Data.money(avg[0]), cx + cw - 62, y + 4, WHITE);
        }
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        g.fill(left - 1, top - 1, left + w + 1, top + h + 1, ACCENT);
        g.fill(left, top, left + w, top + h, 0xF0121219);
        g.fill(left, top, left + 78, top + h, 0xFF1B1B26);
        g.fill(left, top, left + w, top + 22, 0xFF232333);
        super.render(g, mouseX, mouseY, delta);
        g.drawString(font, "§lSquizyyMod §r§7by xCrazySquizyy", left + 8, top + 7, WHITE);
        g.drawString(font, !Net.online ? "§c● Offline" : "§a● Online", left + w - 56, top + 7, WHITE);
        for (Btn b : buttons) {
            int color = b.selected() ? ACCENT : b.hit(mouseX, mouseY) ? 0xFF44445C : 0xFF2A2A3A;
            g.fill(b.x(), b.y(), b.x() + b.w(), b.y() + 18, color);
            g.drawCenteredString(font, b.label(), b.x() + b.w() / 2, b.y() + 5, WHITE);
        }
        if (tab == 0) { prices(g); return; }
        if (tab == 7) {
            g.drawString(font, "Chat-Server Adresse", cx, top + 100, GRAY);
            g.drawString(font, font.plainSubstrByWidth(Net.status, cw), cx, top + 158, GRAY);
            return;
        }
        List<String> list = lines();
        int bottom = tab == 1 || tab == 2 ? 50 : 30;
        int rows = Math.max(1, (h - 28 - bottom) / 11);
        int max = Math.max(0, list.size() - rows);
        scroll = Math.min(scroll, max);
        int start = tab == 4 || tab == 5 ? max - scroll : scroll;
        for (int i = 0; i < rows && start + i < list.size(); i++)
            g.drawString(font, font.plainSubstrByWidth(list.get(start + i), cw), cx, top + 28 + i * 11, WHITE);
        if (list.isEmpty()) g.drawString(font, !Net.online && tab >= 3 && tab <= 5 ? "§cOffline: Adresse unter Optionen prüfen" : "Noch nichts da.", cx, top + 28, GRAY);
    }

    @Override public boolean isPauseScreen() { return false; }
}
