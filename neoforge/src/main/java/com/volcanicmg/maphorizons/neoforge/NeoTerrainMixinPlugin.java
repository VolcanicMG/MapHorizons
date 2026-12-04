package com.volcanicmg.maphorizons.neoforge;

import com.volcanicmg.maphorizons.client.xaero.TerrainMixinPlugin;
import net.neoforged.fml.loading.LoadingModList;

/** NeoForge's mod lookup for the Xaero mixin gate; ModList does not exist yet when mixins are configured. */
public final class NeoTerrainMixinPlugin extends TerrainMixinPlugin {
    @Override
    protected boolean loaded(String modId) {
        return LoadingModList.get().getModFileById(modId) != null;
    }
}
