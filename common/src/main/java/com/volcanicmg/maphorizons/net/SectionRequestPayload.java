package com.volcanicmg.maphorizons.net;

import com.volcanicmg.maphorizons.MapHorizons;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Client to server: DH leaf sections (section detail 6, {@code DhSectionPos}-encoded) the client wants.
 *
 * @param positions at most {@link #MAX} per request
 */
public record SectionRequestPayload(Identifier dim, long[] positions) implements CustomPacketPayload {
    public static final int MAX = 32;
    public static final Type<SectionRequestPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(MapHorizons.MODID, "section_request"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SectionRequestPayload> CODEC =
            CustomPacketPayload.codec(SectionRequestPayload::write, SectionRequestPayload::read);

    private void write(FriendlyByteBuf buf) {
        buf.writeIdentifier(dim);
        buf.writeLongArray(positions);
    }

    private static SectionRequestPayload read(FriendlyByteBuf buf) {
        Identifier dim = buf.readIdentifier();
        // Bounded before allocating: this comes from clients.
        int n = buf.readVarInt();
        if (n < 0 || n > MAX) throw new DecoderException("Section request of " + n + " exceeds " + MAX);
        long[] positions = new long[n];
        for (int i = 0; i < n; i++) positions[i] = buf.readLong();
        return new SectionRequestPayload(dim, positions);
    }

    @Override
    public Type<SectionRequestPayload> type() {
        return TYPE;
    }
}
