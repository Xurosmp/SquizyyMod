package de.squizyy;

import com.google.gson.*;
import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.loader.api.FabricLoader;

/** Lädt stats.json und sammelt AH-Angebote für den Durchschnitt. */
public final class Data {
    static final String URL = "https://raw.githubusercontent.com/GamerYTOG/nexosmp-stats/main/stats.json";
    static final HttpClient HTTP = HttpClient.newHttpClient();
    static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("squizyymod_ah.json");
    public static volatile JsonObject stats = new JsonObject();
    public static final Map<String, Double> market = new ConcurrentHashMap<>();
    /** Item -> {Zeit, Preis}, nur bei Änderung, seit Spielstart. */
    static final Map<String, List<double[]>> history = new ConcurrentHashMap<>();
    /** Schlüssel: Verkäufer|Item|Ende, damit jede Auktion nur einmal zählt. */
    static final Map<String, Double> seen = new ConcurrentHashMap<>();

    static void load() {
        try {
            JsonParser.parseString(Files.readString(FILE)).getAsJsonObject()
                .entrySet().forEach(e -> seen.put(e.getKey(), e.getValue().getAsDouble()));
        } catch (Exception ignored) { }
    }

    static void refresh() {
        Trusted.refresh();
        HTTP.sendAsync(HttpRequest.newBuilder(URI.create(URL)).build(), HttpResponse.BodyHandlers.ofString())
            .thenAccept(r -> {
                if (r.statusCode() != 200) return;
                JsonObject o = JsonParser.parseString(r.body()).getAsJsonObject();
                stats = o;
                for (JsonElement e : o.getAsJsonArray("items")) {
                    JsonArray a = e.getAsJsonArray();
                    String id = a.get(0).getAsString();
                    double price = a.get(2).getAsDouble();
                    Double old = market.put(id, price);
                    if (old == null || old != price) {
                        var list = history.computeIfAbsent(id, k -> new java.util.concurrent.CopyOnWriteArrayList<>());
                        list.add(new double[]{System.currentTimeMillis(), price});
                        if (list.size() > 30) list.remove(0);
                    }
                }
                for (JsonElement e : o.getAsJsonArray("ah")) {
                    JsonObject a = e.getAsJsonObject();
                    double price = a.get("buyNow").getAsDouble();
                    if (price <= 0) price = a.get("bid").getAsDouble();
                    if (price <= 0) continue;
                    String key = a.get("seller").getAsString() + "|" + a.get("item").getAsString() + "|" + a.get("ends").getAsLong();
                    seen.put(key, price / Math.max(1, a.get("amount").getAsInt()));
                }
                Value.record();
                try { Files.writeString(FILE, new Gson().toJson(seen)); } catch (Exception ignored) { }
            }).exceptionally(t -> null);
    }

    /** {Durchschnitt pro Stück, Anzahl Auktionen} oder null. */
    static double[] average(String item) {
        var s = seen.entrySet().stream().filter(e -> e.getKey().split("\\|")[1].equals(item))
            .mapToDouble(Map.Entry::getValue).summaryStatistics();
        return s.getCount() == 0 ? null : new double[]{s.getAverage(), s.getCount()};
    }

    static String money(double d) { return "$" + String.format(Locale.GERMANY, "%,.2f", d); }

    static List<String> priceLines(String item) {
        List<String> out = new ArrayList<>();
        double[] avg = average(item);
        if (avg != null) out.add("AH-Schnitt: " + money(avg[0]) + " (" + (int) avg[1] + " Auktionen)");
        Double m = market.get(item);
        if (m != null && m >= 0) out.add("Marktpreis: " + money(m));
        return out;
    }
}
