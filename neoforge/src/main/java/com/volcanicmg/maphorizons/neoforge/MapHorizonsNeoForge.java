package com.volcanicmg.maphorizons.neoforge;

import com.mojang.logging.LogUtils;
import com.volcanicmg.maphorizons.MapHorizons;
import com.volcanicmg.maphorizons.client.ExploredClient;
import com.volcanicmg.maphorizons.client.ShareFetch;
import com.volcanicmg.maphorizons.net.ExploredPayload;
import com.volcanicmg.maphorizons.net.SectionDataPayload;
import com.volcanicmg.maphorizons.net.SectionRequestPayload;
import com.volcanicmg.maphorizons.server.ExploredData;
import com.volcanicmg.maphorizons.server.ExploredSync;
import com.volcanicmg.maphorizons.server.ShareServer;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.ChunkWatchEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** NeoForge common entrypoint: server config, payload registration and the exploration tracker. */
@Mod(MapHorizons.MODID)
public final class MapHorizonsNeoForge {
    public MapHorizonsNeoForge(IEventBus modBus, ModContainer container) {
        MapHorizons.platform = new NeoPlatform();
        // FML 12 renamed SERVER to SYNCED; the explicit name keeps config/maphorizons-server.toml (and matches Fabric).
        container.registerConfig(ModConfig.Type.SYNCED, NeoConfig.SERVER_SPEC, "maphorizons-server.toml");
        modBus.addListener(MapHorizonsNeoForge::registerPayloads);
        modBus.addListener(ModConfigEvent.Reloading.class, e -> {
            if (e.getConfig().getSpec() != NeoConfig.SERVER_SPEC) return;
            ExploredSync.requestFullForAll();
            if (ModList.get().isLoaded("distanthorizons")) ShareServer.resetBuckets();
        });
        NeoForge.EVENT_BUS.addListener(ChunkWatchEvent.Sent.class,
                e -> ExploredSync.onChunkSent(e.getPlayer(), e.getLevel(), e.getPos()));
        NeoForge.EVENT_BUS.addListener(ServerAboutToStartEvent.class, e -> {
            ExploredData.migrateLegacyFile(e.getServer());
            warnOldWorldConfig(e.getServer());
        });
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, e -> ExploredSync.onTick(e.getServer()));
        if (ModList.get().isLoaded("distanthorizons"))
            NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, e -> ShareServer.tick(e.getServer()));
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedOutEvent.class,
                e -> ExploredSync.onLogout(e.getEntity().getUUID()));
        if (!MapHorizons.initFtbTeams())
            NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedInEvent.class,
                    e -> ExploredSync.requestFull(e.getEntity().getUUID()));
    }

    // FML 12 reads per-world overrides from syncedconfig/, so a pre-26.x serverconfig/ copy is silently ignored.
    private static void warnOldWorldConfig(MinecraftServer server) {
        Path root = server.getWorldPath(LevelResource.ROOT).normalize();
        Path old = root.resolve("serverconfig/maphorizons-server.toml");
        if (Files.exists(old))
            LogUtils.getLogger().warn("MapHorizons: {} is ignored on NeoForge 26.x; move it to {} to keep those settings",
                    old, root.resolve("syncedconfig/maphorizons-server.toml"));
    }

    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        // Optional both ways; the handler lambda keeps client classes unloaded on servers.
        event.registrar("1").optional()
                .playToClient(ExploredPayload.TYPE, ExploredPayload.CODEC, (payload, ctx) -> ExploredClient.apply(payload))
                // Both share handlers touch DH classes, so they bail out when DH is absent on that side.
                .playToServer(SectionRequestPayload.TYPE, SectionRequestPayload.CODEC, (payload, ctx) -> {
                    if (ModList.get().isLoaded("distanthorizons") && ctx.player() instanceof ServerPlayer p)
                        ShareServer.onRequest(p, payload);
                })
                .playToClient(SectionDataPayload.TYPE, SectionDataPayload.CODEC, (payload, ctx) -> {
                    if (ModList.get().isLoaded("distanthorizons") && ModList.get().isLoaded("xaeroworldmap"))
                        ShareFetch.onData(payload);
                });
    }
}
