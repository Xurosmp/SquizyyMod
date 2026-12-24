package de.squizyy;

import java.math.BigDecimal;
import java.math.RoundingMode;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Taschenrechner links neben Inventar und Kisten. */
public final class CalcWidget extends AbstractWidget {
    private static final String[] KEYS = {
        "k", "m", "b", "( )",  "⌫", "C", "%", "÷",  "7", "8", "9", "×",
        "4", "5", "6", "−",    "1", "2", "3", "+",  "√", "0", ",", "="};
    private static final int W = 108, H = 182;
    private static String input = "";

    private CalcWidget(int x, int y) { super(x, y, W, H, Component.literal("Rechner")); }

    static void init() {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!(screen instanceof AbstractContainerScreen<?>) || !Options.on("calc")) return;
            int x = width / 2 - 88 - W - 6;
            if (x >= 2) Screens.getButtons(screen).add(new CalcWidget(x, Math.max(2, height / 2 - H / 2)));
        });
    }

    private static String format(double v) {
        return BigDecimal.valueOf(v).setScale(4, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString().replace('.', ',');
    }

    private int keyX(int i) { return getX() + 4 + (i % 4) * 26; }
    private int keyY(int i) { return getY() + 58 + (i / 4) * 20; }

    @Override protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
        var font = Minecraft.getInstance().font;
        Ui.round(g, getX(), getY(), W, H, Ui.a());
        Ui.round(g, getX() + 1, getY() + 1, W - 2, H - 2, 0xF5101420);
        g.drawString(font, "Σ Rechner", getX() + 6, getY() + 5, 0xFFFFFFFF);
        double v = Calc.eval(input);
        String result = Double.isNaN(v) ? "…" : format(v);
        String shown = input;
        while (font.width(shown) > W - 12) shown = shown.substring(1);
        g.drawString(font, shown, getX() + W - 6 - font.width(shown), getY() + 18, 0xFF9999AA);
        g.drawString(font, "§l" + result, getX() + W - 6 - font.width("§l" + result), getY() + 30, 0xFFFFFFFF);
        if (!Double.isNaN(v)) g.drawString(font, "≈ " + Math.round(v), getX() + 6, getY() + 44, 0xFF55FFCC);
        Ui.round(g, getX() + W - 34, getY() + 41, 30, 13, 0xFF2C2C44);
        g.drawCenteredString(font, "/pay", getX() + W - 19, getY() + 44, 0xFFFFFFFF);
        for (int i = 0; i < KEYS.length; i++) {
            int x = keyX(i), y = keyY(i);
            boolean hover = mouseX >= x && mouseX < x + 22 && mouseY >= y && mouseY < y + 18;
            int color = KEYS[i].equals("=") ? 0xFFD9A62E : i % 4 == 3 && i > 3 ? Ui.a() : 0xFF2C2C44;
            Ui.round(g, x, y, 22, 18, hover ? Ui.b() : color);
            g.drawCenteredString(font, KEYS[i], x + 11, y + 5, 0xFFFFFFFF);
        }
    }

    @Override public void onClick(MouseButtonEvent event, boolean doubled) {
        double mx = event.x(), my = event.y(), v = Calc.eval(input);
        if (my >= getY() + 41 && my < getY() + 54 && mx >= getX() + W - 34) {
            // Nur kopieren: Namen ergänzen und selbst absenden.
            if (!Double.isNaN(v) && v >= 1) {
                Minecraft.getInstance().keyboardHandler.setClipboard("/pay  " + Math.round(v));
                Net.say("§eKopiert: /pay <Name> " + Math.round(v));
            }
            return;
        }
        for (int i = 0; i < KEYS.length; i++) {
            if (mx < keyX(i) || mx >= keyX(i) + 22 || my < keyY(i) || my >= keyY(i) + 18) continue;
            switch (KEYS[i]) {
                case "C" -> input = "";
                case "⌫" -> { if (!input.isEmpty()) input = input.substring(0, input.length() - 1); }
                case "=" -> { if (!Double.isNaN(v)) input = format(v); }
                case "( )" -> input += input.chars().filter(c -> c == '(').count() > input.chars().filter(c -> c == ')').count()
                    && !input.endsWith("(") ? ")" : "(";
                default -> { if (input.length() < 40) input += KEYS[i]; }
            }
        }
    }

    @Override protected void updateWidgetNarration(NarrationElementOutput output) { }
}
