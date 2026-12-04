package com.volcanicmg.maphorizons.client.xaero;

import java.util.List;
import java.util.Set;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * Applies the Xaero mixins only when both Xaero's World Map and Distant Horizons are installed. Runs before any
 * entrypoint, so each loader subclasses it with its own early mod lookup.
 */
public abstract class TerrainMixinPlugin implements IMixinConfigPlugin {
    protected abstract boolean loaded(String modId);

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        return loaded("xaeroworldmap") && loaded("distanthorizons");
    }

    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }
}
