package de.squizyy;

import com.google.gson.*;
import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

public class MenuScreen extends Screen {
    private static final String[] TABS = {"Preise", "Freunde", "Global", "Clan", "Stats", "Optionen"};
    private static final int W = 320, WHITE = 0xFFFFFFFF, GOLD = 0xFFFFAA00, GRAY = 0xFFAAAAAA;
    private static int tab; // bleibt beim nächsten Öffnen erhalten
    private EditBox input;
    private int left, scroll;

    public MenuScreen() { super(Component.literal("SquizyyMod")); }

    private Button button(String label, int x, int y, int w, Runnable action) {
        return addRenderableWidget(Button.builder(Component.literal(label), b -> action.run()).bounds(x, y, w, 20).build());
    }

    @Override protected void init() {
        left = width / 2 - W / 2;
        input = null;
        for (int i = 0; i < TABS.length; i++) {
            int t = i;
            button(TABS[i], left + 2 + i * 53, 24, 51, () -> { tab = t; scroll = 0; rebuildWidgets(); }).active = tab != i;
        }
        if (tab == 5) {
            toggle("HUD (Haltbarkeit)", "hud", 60);
            toggle("Koordinaten", "coords", 84);
            toggle("Preise im Tooltip", "tooltip", 108);
            return;
        }
        int y = height - 32;
        int w = tab == 1 ? 160 : tab == 2 || tab == 3 ? 232 : W - 12;
        input = new EditBox(font, left + 6, y, w, 20, Component.literal("Eingabe"));
        input.setMaxLength(tab == 2 || tab == 3 ? 200 : 40);
        input.setHint(Component.literal(tab == 0 ? "Item suchen..." : tab == 1 || tab == 4 ? "Spielername..." : "Nachricht..."));
        input.setResponder(s -> scroll = 0);
        addRenderableWidget(input);
        if (tab == 1) {
            button("Add/Annehmen", left + 170, y, 90, () -> submit("add"));
            button("Entfernen", left + 262, y, 52, () -> submit("remove"));
        } else if (tab == 2 || tab == 3) button("Senden", left + 242, y, 72, () -> submit("chat"));
        setInitialFocus(input);
    }

    private void toggle(String label, String key, int y) {
        button(label + ": " + (Options.on(key) ? "§aAN" : "§cAUS"), width / 2 - 90, y, 180,
            () -> { Options.toggle(key); rebuildWidgets(); });
    }

    private void submit(String action) {
        String v = input.getValue().trim();
        if (v.isEmpty()) return;
        if (tab == 1) Net.send("t", action, "name", v);
        else Net.send("t", "chat", "ch", tab == 2 ? "global" : "clan", "text", v);
        input.setValue("");
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (event.isConfirmation() && input != null && tab >= 1 && tab <= 3) {
            submit(tab == 1 ? "add" : "chat");
            return true;
        }
        return super.keyPressed(event);
    }

    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        scroll = Math.max(0, scroll - (int) Math.signum(dy) * 2);
        return true;
    }

    /** Zeilen für Listen-Reiter. */
    private List<String> lines() {
        if (tab == 1) return Net.friends;
        if (tab == 2) return Net.global;
        if (tab == 3) return Net.clan;
        List<String> out = new ArrayList<>();
        JsonObject top = Data.stats.getAsJsonObject("top");
        if (top == null) return List.of("Lade Daten...");
        String search = input.getValue().trim().toLowerCase(Locale.ROOT);
        for (var cat : top.entrySet()) {
            out.add("§6" + cat.getKey().toUpperCase(Locale.ROOT));
            JsonArray a = cat.getValue().getAsJsonArray();
            for (int i = 0; i < a.size(); i++) {
                JsonObject e = a.get(i).getAsJsonObject();
                String name = e.get("name").getAsString();
                if (name.toLowerCase(Locale.ROOT).contains(search))
                    out.add((i + 1) + ". " + name + " §7" + e.get("value").getAsString());
            }
        }
        return out;
    }

    private void prices(GuiGraphics g) {
        String search = input.getValue().trim().toLowerCase(Locale.ROOT).replace(' ', '_');
        List<String> ids = Data.market.keySet().stream()
            .filter(id -> id.contains(search) && Data.market.get(id) >= 0)
            .sorted(Comparator.comparing((String id) -> Data.average(id) == null).thenComparing(id -> id))
            .toList();
        g.drawString(font, "Item", left + 28, 50, GRAY);
        g.drawString(font, "Markt", left + 180, 50, GRAY);
        g.drawString(font, "AH-Schnitt", left + 250, 50, GRAY);
        int rows = Math.max(1, (height - 100) / 18);
        scroll = Math.min(scroll, Math.max(0, ids.size() - rows));
        for (int i = 0; i < rows && scroll + i < ids.size(); i++) {
            String id = ids.get(scroll + i);
            ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(id)));
            int y = 62 + i * 18;
            g.renderItem(stack, left + 6, y);
            String name = stack.isEmpty() ? id : stack.getHoverName().getString();
            g.drawString(font, font.plainSubstrByWidth(name, 146), left + 28, y + 4, WHITE);
            g.drawString(font, Data.money(Data.market.get(id)), left + 180, y + 4, GOLD);
            double[] avg = Data.average(id);
            g.drawString(font, avg == null ? "-" : Data.money(avg[0]), left + 250, y + 4, WHITE);
        }
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        g.fill(left, 4, left + W, height - 6, 0xD0101018);
        g.fill(left, 4, left + W, 6, GOLD);
        super.render(g, mouseX, mouseY, delta);
        g.drawString(font, "§lSquizyyMod", left + 6, 11, GOLD);
        g.drawString(font, Net.socket == null ? "§cOffline" : "§aVerbunden", left + W - 60, 11, WHITE);
        if (tab == 0) { prices(g); return; }
        if (tab == 5) return;
        List<String> list = lines();
        int rows = Math.max(1, (height - 90) / 11);
        int max = Math.max(0, list.size() - rows);
        scroll = Math.min(scroll, max);
        // Chats beginnen unten (neueste Nachricht), Listen oben.
        int start = tab == 2 || tab == 3 ? max - scroll : scroll;
        for (int i = 0; i < rows && start + i < list.size(); i++)
            g.drawString(font, font.plainSubstrByWidth(list.get(start + i), W - 12), left + 6, 50 + i * 11, WHITE);
        if (list.isEmpty()) g.drawString(font, "Noch nichts da.", left + 6, 50, GRAY);
    }

    @Override public boolean isPauseScreen() { return false; }
}
