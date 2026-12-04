package com.volcanicmg.maphorizons;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/** What common code needs from the mod loader. Payload sends only reach peers that registered the type. */
public interface Platform {
    boolean isModLoaded(String modId);

    /** The player's client registered this payload type (has MapHorizons). */
    boolean canSend(ServerPlayer player, CustomPacketPayload.Type<?> type);

    void send(ServerPlayer player, CustomPacketPayload payload);

    /** Client only: the connected server registered this payload type. Callers check a connection exists. */
    boolean serverAccepts(CustomPacketPayload.Type<?> type);

    /** Client only. */
    void sendToServer(CustomPacketPayload payload);
}
