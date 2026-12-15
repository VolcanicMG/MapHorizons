package com.volcanicmg.maphorizons.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

/** Adds a "MapHorizons…" button to another mod's settings screen, opening our config with that screen as parent. */
public final class ConfigButton {
    private static final int W = 90, H = 20, MARGIN = 4;

    private ConfigButton() {
    }

    /**
     * Places the button in the first screen corner not covered by an existing widget; skips it if all are taken.
     * {@code config} builds our config screen for a parent, or returns null when there is none.
     */
    public static void add(Screen parent, List<? extends GuiEventListener> existing, Consumer<Button> add,
                           UnaryOperator<Screen> config) {
        int right = parent.width - W - MARGIN, bottom = parent.height - H - MARGIN;
        int[][] corners = {{right, bottom}, {right, MARGIN}, {MARGIN, bottom}, {MARGIN, MARGIN}};
        for (int[] c : corners) {
            if (overlaps(existing, c[0], c[1])) continue;
            add.accept(Button.builder(Component.translatable("maphorizons.config.button"), b -> {
                Screen s = config.apply(parent);
                if (s != null) Minecraft.getInstance().gui.setScreen(s);
            }).bounds(c[0], c[1], W, H).build());
            return;
        }
    }

    private static boolean overlaps(List<? extends GuiEventListener> existing, int x, int y) {
        for (GuiEventListener l : existing)
            if (l instanceof AbstractWidget w && x < w.getX() + w.getWidth() && w.getX() < x + W
                    && y < w.getY() + w.getHeight() && w.getY() < y + H) return true;
        return false;
    }
}
