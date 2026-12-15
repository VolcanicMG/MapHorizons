package com.volcanicmg.maphorizons.testdriver.fabric;

import com.volcanicmg.maphorizons.testdriver.TestDriver;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

/** Fabric entry for the test driver. */
public final class FabricTestDriver implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(mc -> TestDriver.tick());
    }
}
