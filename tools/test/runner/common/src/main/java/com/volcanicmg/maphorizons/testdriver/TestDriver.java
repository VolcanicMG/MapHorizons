package com.volcanicmg.maphorizons.testdriver;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.logging.LogUtils;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import org.slf4j.Logger;
import xaero.map.MapProcessor;
import xaero.map.WorldMapSession;
import xaero.map.region.MapRegion;
import xaero.map.region.MapTileChunk;
import xaero.map.region.texture.LeafRegionTexture;

/**
 * Test-only client driver for MapHorizons' headless test suite (tools/test). Runs the commands in
 * {@code <gameDir>/devscript.txt} one per client tick, logging {@code TESTDRIVER} lines. Never part of the mod jar.
 *
 * <p>Commands: {@code create <world> <seed>}, {@code open <world>}, {@code waitworld}, {@code wait <ticks>},
 * {@code cmd <server command>}, {@code map <zoom>}, {@code close}, {@code shot <name>}, {@code stats <tag>},
 * {@code arm [highlight|explored|all]}, {@code quit}. MapHorizons is only reached by reflection so any MapHorizons jar can be tested.
 */
public final class TestDriver {
    private static final Logger LOG = LogUtils.getLogger();
    private static List<String> script;
    private static int pc, waitTicks, ticks, titleWait;
    private static final List<LeafRegionTexture> armed = new ArrayList<>();

    private TestDriver() {
    }

    /** Call once per client tick (end of tick) on the render thread. */
    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        try {
            if (script == null) {
                Path p = mc.gameDirectory.toPath().resolve("devscript.txt");
                script = Files.exists(p) ? Files.readAllLines(p) : List.of();
                LOG.info("TESTDRIVER script {} lines", script.size());
            }
            ticks++;
            watch();
            if (waitTicks > 0) {
                waitTicks--;
                return;
            }
            if (pc >= script.size()) return;
            String line = script.get(pc).trim();
            String[] a = line.split(" ", 2);
            String arg = a.length > 1 ? a[1] : "";
            switch (a[0]) {
                case "", "#" -> {
                }
                case "create" -> {
                    if (!onTitle(mc)) return;
                    String[] w = arg.split(" ");
                    LevelSettings settings = new LevelSettings(w[0], GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
                            new GameRules(), WorldDataConfiguration.DEFAULT);
                    mc.createWorldOpenFlows().createFreshLevel(w[0], settings,
                            new WorldOptions(Long.parseLong(w[1]), true, false),
                            WorldPresets::createNormalWorldDimensions, mc.screen);
                }
                case "open" -> {
                    if (!onTitle(mc)) return;
                    mc.createWorldOpenFlows().openWorld(arg, () -> LOG.error("TESTDRIVER open failed"));
                }
                case "waitworld" -> {
                    if (mc.player == null || processor() == null) return;
                }
                case "wait" -> waitTicks = Integer.parseInt(arg);
                case "cmd" -> {
                    IntegratedServer s = mc.getSingleplayerServer();
                    s.execute(() -> s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), arg));
                }
                case "map" -> {
                    // Reflection: GuiMap's superclass lives in xaerolib, which is nested in the Xaero jar.
                    Class<?> gui = Class.forName("xaero.map.gui.GuiMap");
                    Field f = gui.getDeclaredField("destScale");
                    f.setAccessible(true);
                    f.setDouble(null, Double.parseDouble(arg));
                    mc.setScreen((Screen) gui.getConstructor(Screen.class, Screen.class, MapProcessor.class, Entity.class)
                            .newInstance(null, null, processor(), mc.player));
                }
                case "close" -> mc.setScreen(null);
                case "shot" -> {
                    RenderTarget t = mc.getMainRenderTarget();
                    Screenshot.grab(mc.gameDirectory, arg + ".png", t, c -> {
                    });
                    LOG.info("TESTDRIVER shot {} {}x{} minimapCaving={}", arg, t.width, t.height, minimapCaving());
                }
                case "stats" -> LOG.info("TESTDRIVER stats [{}] dim={} pos={} caveLayer={} {}", arg,
                        mc.level.dimension().location(), mc.player.blockPosition().toShortString(),
                        processor().getCurrentCaveLayer(), mapHorizons("client.Diagnostics", "summary"));
                case "arm" -> arm(mc, processor(), arg.isEmpty() ? "all" : arg);
                case "quit" -> {
                    LOG.info("TESTDRIVER quit");
                    mc.stop();
                }
                default -> LOG.warn("TESTDRIVER unknown command {}", line);
            }
            LOG.info("TESTDRIVER step {}: {}", pc, line);
            pc++;
        } catch (Exception e) {
            LOG.error("TESTDRIVER error at step {}", pc, e);
            pc++;
        }
    }

    /** True on the title screen; after 10 s on another pre-world screen (e.g. a mod's update notice), goes there. */
    private static boolean onTitle(Minecraft mc) {
        if (mc.screen instanceof TitleScreen) return true;
        if (mc.level == null && mc.screen != null && ++titleWait > 200) {
            LOG.info("TESTDRIVER leaving {} for the title screen", mc.screen.getClass().getName());
            titleWait = 0;
            mc.setScreen(new TitleScreen());
        }
        return false;
    }

    private static MapProcessor processor() {
        WorldMapSession s = WorldMapSession.getCurrentSession();
        return s == null ? null : s.getMapProcessor();
    }

    /**
     * The cave layer start Xaero's Minimap is showing (Integer.MAX_VALUE = surface), or "none" without the Minimap.
     * Its auto cave mode probes the blocks above the player and can settle differently between identical runs.
     */
    private static Object minimapCaving() {
        try {
            Object module = Class.forName("xaero.hud.minimap.BuiltInHudModules").getField("MINIMAP").get(null);
            Object session = module.getClass().getMethod("getCurrentSession").invoke(module);
            Object processor = session.getClass().getMethod("getProcessor").invoke(session);
            Object writer = processor.getClass().getMethod("getMinimapWriter").invoke(processor);
            return writer.getClass().getMethod("getLoadedCaving").invoke(writer);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return "none";
        }
    }

    private static Object mapHorizons(String cls, String method) {
        try {
            return Class.forName("com.volcanicmg.maphorizons." + cls).getMethod(method).invoke(null);
        } catch (ReflectiveOperationException e) {
            return "(" + cls + "." + method + " unavailable)";
        }
    }

    private static void watch() {
        if (armed.isEmpty() || ticks % 20 != 0) return;
        for (LeafRegionTexture t : armed)
            LOG.info("TESTDRIVER tile {} {}: toUpload={} uploaded={} colorBuffer={} format={} textureVersion={}",
                    t.getTileChunk().getX(), t.getTileChunk().getZ(), t.shouldUpload(), t.isUploaded(),
                    t.getColorBuffer() != null, t.getColorBufferFormat(), t.getTextureVersion());
        if (armed.stream().noneMatch(LeafRegionTexture::shouldUpload)) {
            LOG.info("TESTDRIVER all armed tiles uploaded, no crash");
            armed.clear();
        }
    }

    /**
     * Issue #1 repro: leaves MapHorizons-painted tiles the way Xaero's WorldDataReader.buildRegion does (heights
     * reset, colour buffer dropped, still queued for upload), then lets Xaero's own upload run. {@code highlight}: the
     * two nearest highlight-only tiles (should look unchanged after); {@code explored}: the two nearest explored tiles
     * (should turn into DH paint); {@code all}: both.
     */
    private static void arm(Minecraft mc, MapProcessor mp, String mode) throws ReflectiveOperationException {
        Class<?> hl = Class.forName("com.volcanicmg.maphorizons.client.xaero.TerrainHighlighter");
        Object instance = hl.getField("INSTANCE").get(null);
        Method colour = hl.getMethod("getChunkHighlitColor", net.minecraft.resources.ResourceKey.class, int.class, int.class);
        int px = mc.player.getBlockX() >> 9, pz = mc.player.getBlockZ() >> 9, layer = mp.getCurrentCaveLayer();
        List<MapTileChunk> paintOnly = new ArrayList<>(), explored = new ArrayList<>();
        for (int rx = px - 1; rx <= px + 1; rx++)
            for (int rz = pz - 1; rz <= pz + 1; rz++) {
                MapRegion region = mp.getLeafMapRegion(layer, rx, rz, false);
                if (region == null) continue;
                for (int i = 0; i < 8; i++)
                    for (int j = 0; j < 8; j++) {
                        MapTileChunk tc = region.getChunk(i, j);
                        if (tc == null) continue;
                        LeafRegionTexture t = tc.getLeafTexture();
                        if (tc.getLoadState() < 2 || !tc.hasHighlights() || tc.getToUpdateBuffers() || t.shouldUpload()
                                || t.getGlColorTexture() == -1 || !painted(mc, tc, instance, colour)) continue;
                        (tc.hasHadTerrain() ? explored : paintOnly).add(tc);
                    }
            }
        // Nearest first: only regions on screen are processed, so far tiles would stay queued.
        java.util.Comparator<MapTileChunk> near = java.util.Comparator.comparingDouble(tc -> Math.hypot(
                (tc.getX() << 6) + 32 - mc.player.getX(), (tc.getZ() << 6) + 32 - mc.player.getZ()));
        paintOnly.sort(near);
        explored.sort(near);
        LOG.info("TESTDRIVER candidates: {} highlight-only, {} explored", paintOnly.size(), explored.size());
        List<MapTileChunk> pick = new ArrayList<>();
        if (!mode.equals("explored")) pick.addAll(paintOnly.subList(0, Math.min(2, paintOnly.size())));
        if (!mode.equals("highlight")) pick.addAll(explored.subList(0, Math.min(2, explored.size())));
        for (MapTileChunk tc : pick) {
            LeafRegionTexture t = tc.getLeafTexture();
            boolean hadTerrain = tc.hasHadTerrain();
            synchronized (tc.getInRegion()) {
                t.resetHeights();
                t.deleteColorBuffer();
                tc.unsetHasHadTerrain();
                t.setShouldDownloadFromPBO(false);
                t.setToUpload(true);
            }
            armed.add(t);
            LOG.info("TESTDRIVER armed tile {} {} ({}; blocks x {}..{}, z {}..{}) layer {}: colorBuffer={} format={} toUpload={}",
                    tc.getX(), tc.getZ(), hadTerrain ? "explored" : "highlight-only", tc.getX() << 6,
                    (tc.getX() << 6) + 63, tc.getZ() << 6, (tc.getZ() << 6) + 63, layer, t.getColorBuffer() != null,
                    t.getColorBufferFormat(), t.shouldUpload());
        }
        LOG.info("TESTDRIVER armed {} ({})", pick.size(), mode);
    }

    private static boolean painted(Minecraft mc, MapTileChunk tc, Object hl, Method colour)
            throws ReflectiveOperationException {
        for (int i = 0; i < 4; i++)
            for (int j = 0; j < 4; j++)
                if (colour.invoke(hl, mc.level.dimension(), (tc.getX() << 2) + i, (tc.getZ() << 2) + j) != null)
                    return true;
        return false;
    }
}
