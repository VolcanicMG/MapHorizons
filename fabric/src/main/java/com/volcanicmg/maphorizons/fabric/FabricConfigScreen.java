package com.volcanicmg.maphorizons.fabric;

import com.volcanicmg.maphorizons.Config;
import com.volcanicmg.maphorizons.ConfigFile;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/**
 * Client options on Fabric: one row per option (cycle button or number field), comment as tooltip. Rows scroll
 * when the screen is short. Done applies through {@link ConfigFile} (invalid input keeps the current value),
 * saves and repaints; Cancel discards.
 */
final class FabricConfigScreen extends Screen {
    private static final int ROW = 24, W = 150, TOP = 32;

    private final Screen parent;
    private final Path file;
    private final Runnable repaint;
    private final List<Config.Option<?>> options = new ArrayList<>();
    private final List<AbstractWidget> rows = new ArrayList<>();
    private final List<Supplier<String>> values = new ArrayList<>();
    private int scroll;

    FabricConfigScreen(Screen parent, Path file, Runnable repaint) {
        super(Component.translatable("maphorizons.configuration.title"));
        this.parent = parent;
        this.file = file;
        this.repaint = repaint;
    }

    @Override
    protected void init() {
        options.clear();
        rows.clear();
        values.clear();
        for (Config.Option<?> o : Config.CLIENT) {
            AbstractWidget w;
            if (o.def instanceof Boolean || o.def instanceof Enum<?>) {
                List<String> choices = o.def instanceof Enum<?> e
                        ? Arrays.stream(e.getDeclaringClass().getEnumConstants()).map(Enum::name).toList()
                        : List.of("true", "false");
                CycleButton<String> b = CycleButton.builder(Component::literal, String.valueOf(o.get()))
                        .withValues(choices).displayOnlyValue()
                        .create(width / 2 + 5, TOP, W, 20, label(o));
                values.add(b::getValue);
                w = b;
            } else {
                EditBox box = new EditBox(font, width / 2 + 5, TOP, W, 20, label(o));
                box.setValue(String.valueOf(o.get()));
                values.add(box::getValue);
                w = box;
            }
            // Full label first: the drawn label may be cut to fit its column.
            String tip = label(o).getString() + (o.comment.length > 0 ? "\n" + String.join("\n", o.comment) : "");
            w.setTooltip(Tooltip.create(Component.literal(tip)));
            options.add(o);
            rows.add(addRenderableWidget(w));
        }
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> save())
                .bounds(width / 2 - 155, height - 28, W, 20).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> onClose())
                .bounds(width / 2 + 5, height - 28, W, 20).build());
        layoutRows();
    }

    // Rows between the title and the Done/Cancel bar; ones outside it are hidden.
    private void layoutRows() {
        int bottom = height - 34;
        scroll = Math.max(0, Math.min(scroll, rows.size() * ROW - (bottom - TOP)));
        for (int i = 0; i < rows.size(); i++) {
            AbstractWidget w = rows.get(i);
            w.setY(TOP + i * ROW - scroll);
            w.visible = w.getY() >= TOP && w.getY() + 20 <= bottom;
            if (!w.visible && getFocused() == w) setFocused(null);
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scroll -= (int) (scrollY * ROW);
        layoutRows();
        return true;
    }

    private static Component label(Config.Option<?> o) {
        return Component.translatable("maphorizons.configuration." + o.key);
    }

    private void save() {
        Map<String, String> raw = new HashMap<>();
        for (int i = 0; i < options.size(); i++) raw.put(options.get(i).key, values.get(i).get().strip());
        ConfigFile.update(Config.CLIENT, raw);
        ConfigFile.save(file, Config.CLIENT);
        repaint.run();
        onClose();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(g, mouseX, mouseY, partialTick);
        g.centeredText(font, fit(title, width - 10), width / 2, 12, 0xFFFFFFFF);
        for (int i = 0; i < rows.size(); i++)
            if (rows.get(i).visible)
                g.text(font, fit(label(options.get(i)), W), width / 2 - 155, rows.get(i).getY() + 6, 0xFFFFFFFF);
    }

    // Cuts text to maxWidth with an ellipsis; the full label is in the row's tooltip.
    private Component fit(Component text, int maxWidth) {
        if (font.width(text) <= maxWidth) return text;
        return Component.literal(font.substrByWidth(text, maxWidth - font.width("…")).getString() + "…");
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }
}
