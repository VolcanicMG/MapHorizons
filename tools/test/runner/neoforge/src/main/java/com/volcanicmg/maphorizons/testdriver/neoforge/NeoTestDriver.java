package com.volcanicmg.maphorizons.testdriver.neoforge;

import com.volcanicmg.maphorizons.testdriver.TestDriver;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** NeoForge entry for the test driver. */
@Mod(value = "mhtestdriver", dist = Dist.CLIENT)
@EventBusSubscriber(modid = "mhtestdriver", value = Dist.CLIENT)
public final class NeoTestDriver {
    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        TestDriver.tick();
    }
}
