package com.volcanicmg.maphorizons.fabric;

import com.volcanicmg.maphorizons.client.xaero.TerrainMixinPlugin;
import net.fabricmc.loader.api.FabricLoader;

/** Fabric's mod lookup for the Xaero mixin gate (Fabric Loader knows all mods before mixins apply). */
public final class FabricTerrainMixinPlugin extends TerrainMixinPlugin {
    @Override
    protected boolean loaded(String modId) {
        return FabricLoader.getInstance().isModLoaded(modId);
    }
}
