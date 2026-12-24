package de.squizyy;

import com.google.gson.*;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.StringArgumentType;
import java.util.*;
import java.util.function.Consumer;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public class SquizyyMod implements ClientModInitializer {
    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND,
        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    /** Merkt sich Abnutzung der letzten 5 Minuten: {Zeit, Punkte}. */
    private static final class Wear {
        Item item; int damage; final Deque<long[]> events = new ArrayDeque<>();
    }
    private final Map<EquipmentSlot, Wear> wear = new EnumMap<>(EquipmentSlot.class);
    private int ticks;
    private boolean openMenu, bountyWarned;

    @Override public void onInitializeClient() {
        Data.load();
        Value.load();
        CalcWidget.init();
        Events.init();
        Features.init();
        Data.refresh();
        var category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("squizyymod", "main"));
        var key = KeyBindingHelper.registerKeyBinding(new KeyMapping("SquizyyMod Menü", InputConstants.KEY_M, category));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (key.consumeClick()) openMenu = true;
            if (++ticks % 1200 == 0) Data.refresh();
            Events.tick();
            if (mc.player == null) { bountyWarned = false; return; }
            if (openMenu) { openMenu = false; mc.setScreen(new MenuScreen()); }
            Net.tick();
            if (ticks % 20 == 0) { track(mc); bounty(mc); }
        });

        ItemTooltipCallback.EVENT.register((stack, context, type, lines) -> {
            if (Options.on("tooltip")) Value.tooltip(stack, lines);
        });

        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("squizyymod", "hud"), (g, delta) -> { hud(g); Events.hud(g); });

        ClientCommandRegistrationCallback.EVENT.register((d, access) -> {
            text(d, "gc", s -> Net.send("t", "chat", "ch", "global", "text", s));
            text(d, "cc", s -> Net.send("t", "chat", "ch", "clan", "text", s));
            text(d, "preis", s -> {
                var l = Data.priceLines(s.toLowerCase(Locale.ROOT).replace(' ', '_'));
                Net.say("§6" + s + ": " + (l.isEmpty() ? "keine Daten" : String.join(" | ", l)));
            });
            text(d, "nstats", SquizyyMod::playerStats);
            d.register(ClientCommandManager.literal("sq").executes(c -> { openMenu = true; return 1; }));
        });
    }

    private static void text(com.mojang.brigadier.CommandDispatcher<net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource> d,
                             String name, Consumer<String> action) {
        d.register(ClientCommandManager.literal(name).then(ClientCommandManager.argument("text", StringArgumentType.greedyString())
            .executes(c -> { action.accept(StringArgumentType.getString(c, "text")); return 1; })));
    }

    private static String id(ItemStack s) { return BuiltInRegistries.ITEM.getKey(s.getItem()).getPath(); }

    private static void playerStats(String name) {
        JsonObject top = Data.stats.getAsJsonObject("top");
        if (top == null) { Net.say("Daten werden noch geladen."); return; }
        boolean found = false;
        for (var cat : top.entrySet()) {
            JsonArray a = cat.getValue().getAsJsonArray();
            for (int i = 0; i < a.size(); i++) {
                JsonObject e = a.get(i).getAsJsonObject();
                if (!e.get("name").getAsString().equalsIgnoreCase(name)) continue;
                Net.say("§e" + cat.getKey() + ": §fPlatz " + (i + 1) + " (" + e.get("value").getAsString() + ")");
                found = true;
            }
        }
        if (!found) Net.say(name + " ist in keiner Top 10.");
    }

    private void bounty(Minecraft mc) {
        if (bountyWarned || !Data.stats.has("bounties")) return;
        for (JsonElement e : Data.stats.getAsJsonArray("bounties")) {
            JsonObject b = e.getAsJsonObject();
            if (b.get("name").getAsString().equalsIgnoreCase(mc.getUser().getName())) {
                Net.say("§cAchtung: Auf dich ist ein Kopfgeld von " + Data.money(b.get("amount").getAsDouble()) + " ausgesetzt!");
                bountyWarned = true;
            }
        }
    }

    private void track(Minecraft mc) {
        long now = System.currentTimeMillis();
        for (EquipmentSlot slot : SLOTS) {
            ItemStack s = mc.player.getItemBySlot(slot);
            Wear w = wear.computeIfAbsent(slot, k -> new Wear());
            if (w.item != s.getItem()) { w.item = s.getItem(); w.events.clear(); }
            else if (s.getDamageValue() > w.damage) w.events.add(new long[]{now, s.getDamageValue() - w.damage});
            w.damage = s.getDamageValue();
            while (!w.events.isEmpty() && now - w.events.peekFirst()[0] > 300_000) w.events.removeFirst();
        }
    }

    private String eta(EquipmentSlot slot, int left) {
        Wear w = wear.get(slot);
        if (w == null || w.events.size() < 2) return "";
        long first = w.events.peekFirst()[0];
        long points = w.events.stream().mapToLong(e -> e[1]).sum() - w.events.peekFirst()[1];
        double secs = (System.currentTimeMillis() - first) / 1000.0;
        if (secs < 5 || points <= 0) return "";
        long rest = (long) (left * secs / points);
        return rest < 60 ? " ~" + rest + "s" : rest < 3600 ? " ~" + rest / 60 + "min" : " ~" + rest / 3600 + "h " + rest % 3600 / 60 + "min";
    }

    private void hud(GuiGraphics g) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || !Options.on("hud")) return;
        int y = 6;
        if (Options.on("coords")) {
            var p = mc.player.blockPosition();
            String xyz = "XYZ " + p.getX() + " / " + p.getY() + " / " + p.getZ();
            Ui.card(g, 4, y, mc.font.width(xyz) + 14, 15);
            g.drawString(mc.font, xyz, 11, y + 4, 0xFFFFFFFF);
            y += 19;
        }
        for (EquipmentSlot slot : SLOTS) {
            ItemStack s = mc.player.getItemBySlot(slot);
            if (!s.isDamageableItem()) continue;
            int left = s.getMaxDamage() - s.getDamageValue();
            int pct = left * 100 / s.getMaxDamage();
            int color = pct > 50 ? 0xFF55FF88 : pct > 15 ? 0xFFFFD94A : 0xFFFF4D5E;
            String text = left + " (" + pct + "%)" + eta(slot, left);
            int w = Math.max(70, mc.font.width(text) + 30);
            Ui.card(g, 4, y, w, 21);
            g.renderItem(s, 9, y + 2);
            g.drawString(mc.font, text, 29, y + 4, 0xFFFFFFFF);
            g.fill(29, y + 15, w, y + 17, 0xFF303048);
            g.fill(29, y + 15, 29 + (w - 29) * pct / 100, y + 17, color);
            y += 23;
        }
        Features.hud(g, y);
    }
}
