package com.volcanicmg.maphorizons;

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.slf4j.Logger;

/**
 * Small TOML-subset config file for loaders without a config library (Fabric): {@code key = value} lines and
 * {@code #} comments, same keys, comments, defaults and ranges as the NeoForge files. Missing or invalid values
 * fall back to the default, out-of-range numbers are clamped, and the file is rewritten so it always lists every key.
 */
public final class ConfigFile {
    private static final Logger LOG = LogUtils.getLogger();

    private ConfigFile() {
    }

    /**
     * Reads {@code file} (writing defaults on first run) into the options, then rewrites it normalised. An unreadable
     * file is left untouched and the defaults are used in memory.
     */
    public static void load(Path file, List<Config.Option<?>> options) {
        String text = "";
        try {
            // Lenient decoding: bad bytes become U+FFFD instead of throwing.
            if (Files.exists(file)) text = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOG.warn("MapHorizons: could not read {}, using defaults without rewriting it", file, e);
            apply(options, Map.of());
            return;
        }
        apply(options, parse(text));
        save(file, options);
    }

    /** Writes a temp file beside {@code file} and moves it into place, so a crash never leaves half a file. */
    public static void save(Path file, List<Config.Option<?>> options) {
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(tmp, render(options));
            try {
                Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            LOG.warn("MapHorizons: could not write {}", file, e);
            try {
                Files.deleteIfExists(tmp);
            } catch (IOException ignored) {
            }
        }
    }

    /** {@code key = value} pairs; quotes around strings are dropped. */
    static Map<String, String> parse(String text) {
        Map<String, String> out = new HashMap<>();
        for (String line : text.split("\\R")) {
            line = line.strip();
            int eq = line.indexOf('=');
            if (line.isEmpty() || line.startsWith("#") || eq < 0) continue;
            String v = line.substring(eq + 1).strip();
            // Inline comment; quoted values (enums) never contain '#'.
            if (v.indexOf('#') >= 0) v = v.substring(0, v.indexOf('#')).strip();
            if (v.length() >= 2 && v.startsWith("\"") && v.endsWith("\"")) v = v.substring(1, v.length() - 1);
            out.put(line.substring(0, eq).strip(), v);
        }
        return out;
    }

    /** Sets every option from its raw text; absent or invalid = default. */
    public static void apply(List<Config.Option<?>> options, Map<String, String> raw) {
        for (Config.Option<?> o : options) set(o, raw.get(o.key), false);
    }

    /** Like {@link #apply}, but absent or invalid text keeps the option's current value (settings screen). */
    public static void update(List<Config.Option<?>> options, Map<String, String> raw) {
        for (Config.Option<?> o : options) set(o, raw.get(o.key), true);
    }

    private static <T> void set(Config.Option<T> o, String text, boolean keepCurrent) {
        o.set(value(o, text, keepCurrent ? o.get() : o.def));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    static <T> T value(Config.Option<T> o, String text, T fallback) {
        if (text == null) return fallback;
        try {
            if (o.def instanceof Boolean) {
                if (text.equalsIgnoreCase("true") || text.equalsIgnoreCase("false"))
                    return (T) Boolean.valueOf(text.equalsIgnoreCase("true"));
            } else if (o.def instanceof Integer) {
                long v = Long.parseLong(text);
                return (T) (Integer) (int) Math.max((Integer) o.min, Math.min((Integer) o.max, v));
            } else if (o.def instanceof Double) {
                double v = Double.parseDouble(text);
                if (!Double.isNaN(v)) return (T) (Double) Math.max((Double) o.min, Math.min((Double) o.max, v));
            } else if (o.def instanceof Enum<?> e) {
                return (T) Enum.valueOf((Class) e.getDeclaringClass(), text.toUpperCase(java.util.Locale.ROOT));
            }
        } catch (IllegalArgumentException ignored) {
            // Unparseable: fallback below.
        }
        LOG.warn("MapHorizons: invalid value {} for {}, using {}", text, o.key, fallback);
        return fallback;
    }

    static String render(List<Config.Option<?>> options) {
        StringBuilder b = new StringBuilder();
        for (Config.Option<?> o : options) {
            for (String c : o.comment) b.append("# ").append(c).append('\n');
            Object v = o.get();
            if (o.min != null) b.append("# Range: ").append(o.min).append(" ~ ").append(o.max).append('\n');
            if (v instanceof Enum<?> e) {
                b.append("# Allowed Values: ").append(Arrays.stream(e.getDeclaringClass().getEnumConstants())
                        .map(Enum::name).collect(Collectors.joining(", "))).append('\n');
                b.append(o.key).append(" = \"").append(e.name()).append("\"\n\n");
            } else {
                b.append(o.key).append(" = ").append(v).append("\n\n");
            }
        }
        return b.toString();
    }
}
