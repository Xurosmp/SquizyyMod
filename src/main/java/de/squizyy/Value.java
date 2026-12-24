package de.squizyy;

import com.google.gson.*;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Item- und Shulker-Werte im Tooltip, mit 7-Tage-Verlauf. */
public final class Value {
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("squizyymod_7tage.json");
    /** Item -> (Tag -> Marktpreis) */
    private static final Map<String, TreeMap<Long, Double>> days = new ConcurrentHashMap<>();

    static void load() {
        try {
            JsonParser.parseString(Files.readString(FILE)).getAsJsonObject().entrySet().forEach(e -> {
                var map = new TreeMap<Long, Double>();
                e.getValue().getAsJsonObject().entrySet().forEach(d -> map.put(Long.parseLong(d.getKey()), d.getValue().getAsDouble()));
                days.put(e.getKey(), map);
            });
        } catch (Exception ignored) { }
    }

    /** Nach jedem Laden der API: heutigen Preis merken, Älteres als 7 Tage löschen. */
    static synchronized void record() {
        long today = LocalDate.now().toEpochDay();
        Map<String, TreeMap<Long, Double>> copy = new HashMap<>();
        Data.market.forEach((id, price) -> {
            if (price < 0) return;
            var map = new TreeMap<>(days.getOrDefault(id, new TreeMap<>()));
            map.put(today, price);
            map.headMap(today - 6).clear();
            copy.put(id, map);
        });
        days.putAll(copy);
        try { Files.writeString(FILE, new Gson().toJson(days)); } catch (Exception ignored) { }
    }

    private static String id(ItemStack s) { return BuiltInRegistries.ITEM.getKey(s.getItem()).getPath(); }

    static String shortMoney(double v) {
        String unit = v >= 1e9 ? "B" : v >= 1e6 ? "M" : v >= 1e3 ? "K" : "";
        double n = v >= 1e9 ? v / 1e9 : v >= 1e6 ? v / 1e6 : v >= 1e3 ? v / 1e3 : v;
        return "$" + String.format(Locale.GERMANY, "%.1f", n) + unit;
    }

    private static double order(String id) {
        double best = 0;
        if (Data.stats.has("orders")) for (JsonElement e : Data.stats.getAsJsonArray("orders")) {
            var o = e.getAsJsonObject();
            if (o.get("item").getAsString().equals(id)) best = Math.max(best, o.get("price").getAsDouble());
        }
        return best;
    }

    static void tooltip(ItemStack stack, List<Component> lines) {
        String id = id(stack);
        int count = stack.getCount();
        double[] avg = Data.average(id);
        Double market = Data.market.get(id);
        if (market != null && market >= 0) add(lines, "§7Markt-Wert: §6" + shortMoney(market * count));
        if (avg != null) {
            String change = "";
            if (market != null && market > 0) {
                long percent = Math.round((avg[0] - market) * 100 / market);
                change = percent >= 0 ? " §a▲ +" + percent + " %" : " §c▼ " + percent + " %";
            }
            add(lines, "§7AH-Wert: §b" + shortMoney(avg[0] * count) + change);
        }
        double order = order(id);
        if (order > 0) add(lines, "§7Order-Wert: §b" + shortMoney(order * count));
        var week = days.get(id);
        if (week != null && week.size() > 1) {
            double min = Collections.min(week.values()), max = Collections.max(week.values());
            StringBuilder bars = new StringBuilder();
            for (double p : week.values()) bars.append("▁▂▃▄▅▆▇".charAt(max == min ? 0 : (int) Math.round((p - min) / (max - min) * 6)));
            add(lines, "§7" + week.size() + " Tage: §c" + bars);
            add(lines, "§8 min " + shortMoney(min * count) + "  max " + shortMoney(max * count));
        }
        var box = stack.get(DataComponents.CONTAINER);
        if (box == null) return;
        double ah = 0, orders = 0;
        int missing = 0, stacks = 0;
        for (ItemStack in : box.nonEmptyItems()) {
            stacks++;
            double[] a = Data.average(id(in));
            if (a == null) missing++; else ah += a[0] * in.getCount();
            orders += order(id(in)) * in.getCount();
        }
        if (stacks == 0) return;
        add(lines, "§fInhalt AH: §b" + shortMoney(ah) + (missing > 0 ? " §8(" + missing + " ohne Daten)" : ""));
        add(lines, "§fInhalt Orders: §b" + shortMoney(orders));
    }

    private static void add(List<Component> lines, String text) { lines.add(Component.literal(text)); }
}
