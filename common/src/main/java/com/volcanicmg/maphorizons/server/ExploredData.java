package com.volcanicmg.maphorizons.server;

import com.volcanicmg.maphorizons.Bits;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Chunks each player has been sent, per dimension, as region bitsets. Per-player storage means team changes need
 * no migration. Lives in the world's {@code data/maphorizons/explored.dat}.
 */
public final class ExploredData extends SavedData {
    // No DataFixTypes: NeoForge and Fabric API both skip datafixing for null.
    private static final SavedDataType<ExploredData> TYPE = new SavedDataType<>(
            Identifier.fromNamespaceAndPath("maphorizons", "explored"), ExploredData::new,
            CompoundTag.CODEC.xmap(ExploredData::load, ExploredData::save), null);
    private final Map<UUID, Map<Identifier, Long2ObjectOpenHashMap<long[]>>> players = new HashMap<>();

    public static ExploredData get(MinecraftServer server) {
        return server.getDataStorage().computeIfAbsent(TYPE);
    }

    /**
     * Moves a pre-26.x {@code data/maphorizons_explored.dat} (vanilla's upgrade leaves mod files in place) to the
     * namespaced path, so upgraded worlds keep their exploration. Call before the first {@link #get}.
     */
    public static void migrateLegacyFile(MinecraftServer server) {
        Path data = server.getWorldPath(LevelResource.DATA);
        Path old = data.resolve("maphorizons_explored.dat"), now = data.resolve("maphorizons/explored.dat");
        if (!Files.exists(old)) return;
        if (Files.exists(now)) {
            LogUtils.getLogger().warn("MapHorizons: both {} and {} exist; using the second, the first is left untouched",
                    old, now);
            return;
        }
        try {
            Files.createDirectories(now.getParent());
            Files.move(old, now);
            LogUtils.getLogger().info("MapHorizons: moved {} to {}", old, now);
        } catch (IOException e) {
            LogUtils.getLogger().warn("MapHorizons: could not move {}; exploration starts empty", old, e);
        }
    }

    /** @return true if the chunk was newly marked */
    public boolean mark(UUID player, Identifier dim, int cx, int cz) {
        long[] words = players.computeIfAbsent(player, k -> new HashMap<>())
                .computeIfAbsent(dim, k -> new Long2ObjectOpenHashMap<>())
                .computeIfAbsent(Bits.regionKey(cx, cz), k -> new long[Bits.WORDS]);
        if (!Bits.set(words, cx, cz)) return false;
        setDirty();
        return true;
    }

    /** @return the player's regions in a dimension, or null */
    public Long2ObjectOpenHashMap<long[]> regions(UUID player, Identifier dim) {
        Map<Identifier, Long2ObjectOpenHashMap<long[]>> dims = players.get(player);
        return dims == null ? null : dims.get(dim);
    }

    public Set<UUID> players() {
        return players.keySet();
    }

    /** @return every dimension anyone explored in */
    public Set<Identifier> dimensions() {
        Set<Identifier> out = new java.util.HashSet<>();
        players.values().forEach(d -> out.addAll(d.keySet()));
        return out;
    }

    private CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        CompoundTag all = new CompoundTag();
        players.forEach((uuid, dims) -> {
            CompoundTag p = new CompoundTag();
            dims.forEach((dim, regions) -> {
                long[] keys = new long[regions.size()];
                long[] words = new long[regions.size() * Bits.WORDS];
                int i = 0;
                for (Long2ObjectMap.Entry<long[]> e : regions.long2ObjectEntrySet()) {
                    keys[i] = e.getLongKey();
                    System.arraycopy(e.getValue(), 0, words, i++ * Bits.WORDS, Bits.WORDS);
                }
                CompoundTag d = new CompoundTag();
                d.putLongArray("k", keys);
                d.putLongArray("w", words);
                p.put(dim.toString(), d);
            });
            all.put(uuid.toString(), p);
        });
        tag.put("players", all);
        return tag;
    }

    private static ExploredData load(CompoundTag tag) {
        ExploredData data = new ExploredData();
        CompoundTag all = tag.getCompoundOrEmpty("players");
        for (String id : all.keySet()) {
            CompoundTag p = all.getCompoundOrEmpty(id);
            Map<Identifier, Long2ObjectOpenHashMap<long[]>> dims = new HashMap<>();
            for (String dimId : p.keySet()) {
                Identifier dim = Identifier.tryParse(dimId);
                CompoundTag d = p.getCompoundOrEmpty(dimId);
                long[] keys = d.getLongArray("k").orElse(new long[0]);
                long[] words = d.getLongArray("w").orElse(new long[0]);
                if (dim == null || words.length != keys.length * Bits.WORDS) continue;
                Long2ObjectOpenHashMap<long[]> regions = new Long2ObjectOpenHashMap<>(keys.length);
                for (int i = 0; i < keys.length; i++)
                    regions.put(keys[i], java.util.Arrays.copyOfRange(words, i * Bits.WORDS, (i + 1) * Bits.WORDS));
                dims.put(dim, regions);
            }
            try {
                data.players.put(UUID.fromString(id), dims);
            } catch (IllegalArgumentException ignored) {
                // Skip a corrupt key rather than lose the whole file.
            }
        }
        return data;
    }
}
