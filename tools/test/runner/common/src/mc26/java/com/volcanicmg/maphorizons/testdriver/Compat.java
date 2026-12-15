package com.volcanicmg.maphorizons.testdriver;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import xaero.map.region.texture.LeafRegionTexture;

/** Minecraft 26.x / Xaero 1.47.3+ calls of the test driver (runner/common/src/mc26). */
final class Compat {
    private Compat() {
    }

    static Screen screen(Minecraft mc) {
        return mc.gui.screen();
    }

    static void setScreen(Minecraft mc, Screen s) {
        mc.gui.setScreen(s);
    }

    /** Creative, peaceful, cheats on, default world type. */
    static void createWorld(Minecraft mc, String name, long seed) {
        LevelSettings settings = new LevelSettings(name, GameType.CREATIVE,
                new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false, false), true,
                WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(name, settings, new WorldOptions(seed, true, false),
                WorldPresets::createNormalWorldDimensions, mc.gui.screen());
    }

    /** Saves {@code screenshots/<name>.png} and returns its size as "WxH". */
    static String shot(Minecraft mc, String name) {
        RenderTarget t = mc.gameRenderer.mainRenderTarget();
        Screenshot.grab(mc.gameDirectory, name + ".png", t, 1, c -> {
        });
        return t.width + "x" + t.height;
    }

    static Object dimension(Minecraft mc) {
        return mc.level.dimension().identifier();
    }

    static boolean hasGlTexture(LeafRegionTexture t) {
        return t.getGlColorTexture() != null;
    }

    /** Colour buffer format; -1 when unset (26.x returns a GpuFormat, null once the buffer is dropped). */
    static Object format(LeafRegionTexture t) {
        Object f = t.getColorBufferFormat();
        return f == null ? -1 : f;
    }
}
