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
    private static final String[] TABS = {"Preise", "Auktion", "Giveaway", "Freunde", "Global", "Clan", "Stats", "Optionen"};
    private static final int WHITE = 0xFFFFFFFF, GOLD = 0xFFFFAA00, GRAY = 0xFF9999AA;
    private static int tab;
    private record Btn(int x, int y, int w, String label, boolean selected, Runnable action) {
        boolean hit(double mx, double my) { return mx >= x && mx < x + w && my >= y && my < y + 19; }
    }
    private final List<Btn> buttons = new ArrayList<>();
    private final List<EditBox> boxes = new ArrayList<>();
    private int left, top, w, h, cx, cw, scroll;
    private final long opened = System.currentTimeMillis();
    private float marker = -1;
    private static final ItemStack[] ICONS = {new ItemStack(Items.EMERALD), new ItemStack(Items.GOLD_INGOT),
        new ItemStack(Items.FIREWORK_ROCKET), new ItemStack(Items.PLAYER_HEAD), new ItemStack(Items.ENDER_PEARL),
        new ItemStack(Items.SHIELD), new ItemStack(Items.NETHER_STAR), new ItemStack(Items.COMPARATOR)};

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
        h = Math.min(250, height - 8);
        left = (width - w) / 2;
        top = (height - h) / 2;
        cx = left + 102;
        cw = w - 112;
        for (int i = 0; i < TABS.length; i++) {
            int t = i;
            buttons.add(new Btn(left + 6, top + 34 + i * 22, 84, TABS[i], tab == i,
                () -> { tab = t; scroll = 0; rebuildWidgets(); }));
        }
        int y = top + h - 26;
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
                toggle("HUD (Haltbarkeit)", "hud", top + 34);
                toggle("Koordinaten", "coords", top + 55);
                toggle("Preise im Tooltip", "tooltip", top + 76);
                button("Farbe: " + Ui.NAMES[Ui.theme()], cx, top + 97, 150,
                    () -> { Options.set("theme", String.valueOf(Ui.theme() + 1)); rebuildWidgets(); });
                box("https://name.netlify.app", cx, top + 134, cw, 100).setValue(Net.url());
                button("Speichern & neu verbinden", cx, top + 156, 150, () -> Net.setUrl(value(0)));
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
        float target = top + 34 + tab * 22;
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
        if (tab == 0) { prices(g); return; }
        if (tab == 7) {
            g.drawString(font, "NETLIFY-ADRESSE", cx, top + 122, GRAY);
            g.drawString(font, font.plainSubstrByWidth(Net.status, cw), cx, top + 182, GRAY);
            return;
        }
        List<String> list = lines();
        int bottom = tab == 1 || tab == 2 ? 56 : 32;
        int rows = Math.max(1, (h - 34 - bottom) / 14);
        int max = Math.max(0, list.size() - rows);
        scroll = Math.min(scroll, max);
        int start = tab == 4 || tab == 5 ? max - scroll : scroll;
        for (int i = 0; i < rows && start + i < list.size(); i++) {
            int y = top + 34 + i * 14;
            Ui.round(g, cx, y, cw - 6, 13, (start + i) % 2 == 0 ? 0xFF1C1C2C : 0xFF171724);
            g.drawString(font, font.plainSubstrByWidth(list.get(start + i), cw - 16), cx + 5, y + 3, WHITE);
        }
        scrollbar(g, top + 34, rows * 14, list.size(), rows, start);
        if (list.isEmpty()) {
            g.renderItem(ICONS[tab], cx + cw / 2 - 8, top + h / 2 - 30);
            g.drawCenteredString(font, !Net.online && tab >= 3 && tab <= 5 ? "§cOffline: siehe Optionen" : "Noch nichts da.",
                cx + cw / 2, top + h / 2 - 8, GRAY);
        }
    }

    @Override public boolean isPauseScreen() { return false; }
}
