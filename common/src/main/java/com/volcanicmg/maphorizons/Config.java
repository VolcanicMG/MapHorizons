package com.volcanicmg.maphorizons;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * Server and client options: key, comment, default and range, defined once. Each loader binds them to its own
 * config file (NeoForge: ModConfigSpec built from these; Fabric: {@link ConfigFile}); common code only calls get().
 */
public final class Config {
    public enum ColorMode { XAERO, DH }

    /** One option; {@code min}/{@code max} are inclusive and only set for numbers. */
    public static final class Option<T> {
        public final String key;
        public final String[] comment;
        public final T def, min, max;
        private volatile Supplier<T> source;

        private Option(List<Option<?>> to, String key, T def, T min, T max, String... comment) {
            this.key = key;
            this.comment = comment;
            this.def = def;
            this.min = min;
            this.max = max;
            this.source = () -> def;
            to.add(this);
        }

        public T get() {
            return source.get();
        }

        /** Reads through to a loader's live config value. */
        public void bind(Supplier<T> source) {
            this.source = source;
        }

        public void set(T value) {
            this.source = () -> value;
        }
    }

    public static final List<Option<?>> SERVER = new ArrayList<>();
    public static final List<Option<?>> CLIENT = new ArrayList<>();

    /** Client options have been read from their file (NeoForge throws on get() before that). */
    public static volatile BooleanSupplier clientLoaded = () -> false;

    // Order is the file order.
    public static final Option<Boolean> TEAM_SCOPED = new Option<>(SERVER, "teamScoped", false, null, null,
            "Opt-in restriction (needs FTB Teams): only paint what your team explored.",
            "False (default) = no team restriction.");
    public static final Option<Boolean> SHARE_WITH_ALLIES = new Option<>(SERVER, "shareWithAllies", true, null, null,
            "With teamScoped: also paint what FTB Teams allies explored. False = your own team only.");
    public static final Option<Boolean> SHOW_UNEXPLORED_TERRAIN = new Option<>(SERVER, "showUnexploredTerrain", true, null, null,
            "Paint terrain nobody has explored. Default true with teamScoped=false = paint everything",
            "your Distant Horizons has (full atlas). False = only what players explored.",
            "Warning: with team scoping this reveals where other teams have been; the unpainted gaps",
            "trace their trails and bases.");
    public static final Option<Integer> SYNC_INTERVAL_SECONDS = new Option<>(SERVER, "syncIntervalSeconds", 5, 1, 300,
            "Seconds between exploration syncs.");
    public static final Option<Boolean> SHARE_TERRAIN = new Option<>(SERVER, "shareTerrain", true, null, null,
            "Send players the server's Distant Horizons terrain for areas they may see but have not loaded",
            "themselves (needs Distant Horizons on the server). Team mode: the team's (and allies') exploration.",
            "Otherwise everyone's exploration is fetchable by everyone.",
            "Sharing works per 64x64-block section, so it can reveal up to ~48 blocks past the explored edge.");
    public static final Option<Integer> SHARE_KBPS = new Option<>(SERVER, "shareKBps", 512, 16, 65536,
            "Terrain sharing bandwidth per player, KB/s.");
    public static final Option<Integer> SHARE_GLOBAL_KBPS = new Option<>(SERVER, "shareGlobalKBps", 4096, 16, 1048576,
            "Terrain sharing bandwidth for all players together, KB/s.");

    public static final Option<Boolean> ENABLED = new Option<>(CLIENT, "enabled", true, null, null);
    public static final Option<ColorMode> COLOR_MODE = new Option<>(CLIENT, "colorMode", ColorMode.XAERO, null, null,
            "XAERO: Xaero's top-face texture colours, biome tints and see-through water, to match explored",
            "terrain. DH: Distant Horizons' own colours (whole-model average).");
    public static final Option<Integer> CACHE_REGIONS = new Option<>(CLIENT, "cacheRegions", 48, 4, 256,
            "512x512-block regions of colours kept in memory (~1 MB each).");
    public static final Option<Double> SHADE_STRENGTH = new Option<>(CLIENT, "shadeStrength", 1.0, 0.0, 2.0,
            "Height shading against the north/west neighbours, 0 = flat, 1 = about Xaero's slopes.");
    public static final Option<Boolean> PAINT_WITHOUT_SERVER = new Option<>(CLIENT, "paintWithoutServer", true, null, null,
            "On servers without MapHorizons, paint all Distant Horizons data.");
    public static final Option<Integer> FETCH_MAX_DISTANCE = new Option<>(CLIENT, "fetchMaxDistance", 16384, 512, 1_000_000,
            "Only fetch shared terrain within this many blocks of you.");
    public static final Option<Boolean> DEBUG_LOGGING = new Option<>(CLIENT, "debugLogging", false, null, null,
            "Log each painted region (sections indexed / empty / columns) to latest.log.");

    private Config() {
    }
}
