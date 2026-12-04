package com.volcanicmg.maphorizons.fabric;

import com.volcanicmg.maphorizons.Config;
import com.volcanicmg.maphorizons.ConfigFile;
import com.volcanicmg.maphorizons.MapHorizons;
import com.volcanicmg.maphorizons.client.ConfigButton;
import com.volcanicmg.maphorizons.client.ExploredClient;
import com.volcanicmg.maphorizons.client.RegionColours;
import com.volcanicmg.maphorizons.client.ShareFetch;
import com.volcanicmg.maphorizons.client.dh.DhSource;
import com.volcanicmg.maphorizons.client.xaero.XaeroColours;
import com.volcanicmg.maphorizons.client.xaero.XaeroHashes;
import com.volcanicmg.maphorizons.client.xaero.XaeroSettingsScreen;
import com.volcanicmg.maphorizons.net.ExploredPayload;
import com.volcanicmg.maphorizons.net.SectionDataPayload;
import com.volcanicmg.maphorizons.net.SectionRequestPayload;
import java.nio.file.Path;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;

/** Fabric client entrypoint: client config, login/logout state and, with DH + Xaero World Map, the terrain pipeline. */
public final class MapHorizonsFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        FabricLoader fabric = FabricLoader.getInstance();
        Path file = fabric.getConfigDir().resolve("maphorizons-client.toml");
        ConfigFile.load(file, Config.CLIENT);
        Config.clientLoaded = () -> true;
        boolean xaero = fabric.isModLoaded("xaeroworldmap");
        boolean terrain = xaero && fabric.isModLoaded("distanthorizons");
        ClientPlayNetworking.registerGlobalReceiver(ExploredPayload.TYPE, (payload, ctx) -> ExploredClient.apply(payload));
        // Touches DH classes, so it bails out when DH or Xaero is absent.
        ClientPlayNetworking.registerGlobalReceiver(SectionDataPayload.TYPE, (payload, ctx) -> {
            if (terrain) ShareFetch.onData(payload);
        });
        // The server registers a receiver for requests exactly when it has MapHorizons.
        ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) ->
                ExploredClient.onLogin(handler, ClientPlayNetworking.canSend(SectionRequestPayload.TYPE)));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> ExploredClient.clear());
        Runnable repaint = terrain ? () -> {
            XaeroColours.clear();
            RegionColours.clearAll();
        } : () -> {
        };
        if (xaero)
            ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
                if (XaeroSettingsScreen.is(screen))
                    ConfigButton.add(screen, Screens.getButtons(screen), Screens.getButtons(screen)::add,
                            parent -> new FabricConfigScreen(parent, file, repaint));
            });
        if (!terrain) return;
        RegionColours.install(DhSource::computeRegion, new XaeroHashes());
        DhSource.init();
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            DhSource.tick();
            ShareFetch.tick();
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> {
            DhSource.reset();
            ShareFetch.reset();
            // Biome holders in the colour cache belong to that connection's registries.
            XaeroColours.clear();
        });
        ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> XaeroColours.resetFailure());
        // Resource packs change texture colours.
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new SimpleSynchronousResourceReloadListener() {
            @Override
            public ResourceLocation getFabricId() {
                return ResourceLocation.fromNamespaceAndPath(MapHorizons.MODID, "colours");
            }

            @Override
            public void onResourceManagerReload(ResourceManager manager) {
                repaint.run();
            }
        });
    }
}
