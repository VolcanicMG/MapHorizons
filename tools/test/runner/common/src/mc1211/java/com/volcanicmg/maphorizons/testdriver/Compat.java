package com.volcanicmg.maphorizons.testdriver;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import xaero.map.region.texture.LeafRegionTexture;

/** Minecraft 1.21.1 / Xaero 1.47.0 calls of the test driver (runner/common/src/mc1211). */
final class Compat {
    private Compat() {
    }

    static Screen screen(Minecraft mc) {
        return mc.screen;
    }

    static void setScreen(Minecraft mc, Screen s) {
        mc.setScreen(s);
    }

    /** Creative, peaceful, cheats on, default world type. */
    static void createWorld(Minecraft mc, String name, long seed) {
        LevelSettings settings = new LevelSettings(name, GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
                new GameRules(), WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(name, settings, new WorldOptions(seed, true, false),
                WorldPresets::createNormalWorldDimensions, mc.screen);
    }

    /** Saves {@code screenshots/<name>.png} and returns its size as "WxH". */
    static String shot(Minecraft mc, String name) {
        RenderTarget t = mc.getMainRenderTarget();
        Screenshot.grab(mc.gameDirectory, name + ".png", t, c -> {
        });
        return t.width + "x" + t.height;
    }

    static Object dimension(Minecraft mc) {
        return mc.level.dimension().location();
    }

    static boolean hasGlTexture(LeafRegionTexture t) {
        return t.getGlColorTexture() != -1;
    }

    /** Colour buffer format; -1 when unset. */
    static Object format(LeafRegionTexture t) {
        return t.getColorBufferFormat();
    }
}
