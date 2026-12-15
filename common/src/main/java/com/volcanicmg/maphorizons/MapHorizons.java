package com.volcanicmg.maphorizons;

import com.mojang.logging.LogUtils;
import java.lang.reflect.InvocationTargetException;

/** Mod id and the loader services; each loader's main entrypoint sets {@link #platform} first. */
public final class MapHorizons {
    public static final String MODID = "maphorizons";

    public static Platform platform;

    private MapHorizons() {
    }

    /**
     * Starts FTB Teams scoping when FTB Teams is installed and this build compiled its compat (Gradle
     * {@code ftb_teams=true}); called by reflection so builds without the FTB jars still compile.
     *
     * @return true when team scoping is active; false means the caller syncs on plain login instead
     */
    public static boolean initFtbTeams() {
        if (!platform.isModLoaded("ftbteams")) return false;
        Class<?> compat;
        try {
            compat = Class.forName("com.volcanicmg.maphorizons.server.FtbTeamsCompat");
        } catch (ClassNotFoundException e) {
            LogUtils.getLogger().warn("MapHorizons: FTB Teams is installed but this build has no FTB Teams support; team scoping is off");
            return false;
        }
        try {
            compat.getMethod("init").invoke(null);
            return true;
        } catch (InvocationTargetException e) {
            LogUtils.getLogger().warn("MapHorizons: FTB Teams support failed to start; team scoping is off", e.getCause());
        } catch (ReflectiveOperationException | LinkageError e) {
            LogUtils.getLogger().warn("MapHorizons: FTB Teams support does not match this FTB Teams version; team scoping is off", e);
        }
        return false;
    }
}
