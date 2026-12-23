package de.squizyy;

import net.minecraft.client.gui.GuiGraphics;

/** Farbthemen und Zeichenhilfen. */
public final class Ui {
    static final String[] NAMES = {"Violett", "Ozean", "Lava", "Smaragd"};
    private static final int[][] THEMES = {
        {0xFF9B5CFF, 0xFFFF4FD8}, {0xFF2F80FF, 0xFF2FE6D0}, {0xFFFF4D4D, 0xFFFFB13D}, {0xFF1FBF6B, 0xFFB6F35A}};

    static int theme() {
        try { return Math.floorMod(Integer.parseInt(Options.get("theme", "0")), THEMES.length); }
        catch (NumberFormatException e) { return 0; }
    }
    static int a() { return THEMES[theme()][0]; }
    static int b() { return THEMES[theme()][1]; }

    /** Rechteck mit abgerundeten Ecken. */
    static void round(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x + 2, y, x + w - 2, y + 1, color);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, color);
        g.fill(x, y + 2, x + w, y + h - 2, color);
        g.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, color);
        g.fill(x + 2, y + h - 1, x + w - 2, y + h, color);
    }

    static void card(GuiGraphics g, int x, int y, int w, int h) {
        round(g, x, y, w, h, 0xD0131320);
        g.fillGradient(x, y + 2, x + 2, y + h - 2, a(), b());
    }

    /** Waagerechter Farbverlauf. */
    static void gradient(GuiGraphics g, int x, int y, int w, int h) {
        int c1 = a(), c2 = b();
        for (int i = 0; i < w; i += 2) {
            int color = 0xFF000000;
            for (int shift = 0; shift <= 16; shift += 8) {
                int from = c1 >> shift & 255, to = c2 >> shift & 255;
                color |= (from + (to - from) * i / w) << shift;
            }
            g.fill(x + i, y, x + Math.min(i + 2, w), y + h, color);
        }
    }
}
