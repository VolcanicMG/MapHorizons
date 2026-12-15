package com.volcanicmg.maphorizons.fabric;

import com.volcanicmg.maphorizons.Config;
import com.volcanicmg.maphorizons.ConfigFile;
import com.volcanicmg.maphorizons.MapHorizons;
import com.volcanicmg.maphorizons.net.ExploredPayload;
import com.volcanicmg.maphorizons.net.SectionDataPayload;
import com.volcanicmg.maphorizons.net.SectionRequestPayload;
import com.volcanicmg.maphorizons.server.ExploredData;
import com.volcanicmg.maphorizons.server.ExploredSync;
import com.volcanicmg.maphorizons.server.ShareServer;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Fabric common entrypoint: server config, payload registration and the exploration tracker. Chunk sends come from
 * {@code PlayerChunkSenderMixin}. The server config is read once at server start (no hot reload, unlike NeoForge).
 */
public final class MapHorizonsFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        MapHorizons.platform = new FabricPlatform();
        FabricLoader fabric = FabricLoader.getInstance();
        boolean dh = fabric.isModLoaded("distanthorizons");
        // Registered types are only sent to peers that registered them too, so vanilla peers still work.
        PayloadTypeRegistry.clientboundPlay().register(ExploredPayload.TYPE, ExploredPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(SectionDataPayload.TYPE, SectionDataPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(SectionRequestPayload.TYPE, SectionRequestPayload.CODEC);
        // The share handler touches DH classes, so it bails out when DH is absent.
        ServerPlayNetworking.registerGlobalReceiver(SectionRequestPayload.TYPE, (payload, ctx) -> {
            if (dh) ShareServer.onRequest(ctx.player(), payload);
        });
        ServerLifecycleEvents.SERVER_STARTING.register(s -> {
            ConfigFile.load(fabric.getConfigDir().resolve("maphorizons-server.toml"), Config.SERVER);
            ExploredData.migrateLegacyFile(s);
        });
        ServerTickEvents.END_SERVER_TICK.register(ExploredSync::onTick);
        if (dh) ServerTickEvents.END_SERVER_TICK.register(ShareServer::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> ExploredSync.onLogout(handler.player.getUUID()));
        if (!MapHorizons.initFtbTeams())
            ServerPlayConnectionEvents.JOIN.register(
                    (handler, sender, server) -> ExploredSync.requestFull(handler.player.getUUID()));
    }
}
