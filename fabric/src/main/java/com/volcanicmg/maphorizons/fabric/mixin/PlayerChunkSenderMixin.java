package com.volcanicmg.maphorizons.fabric.mixin;

import com.volcanicmg.maphorizons.server.ExploredSync;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.PlayerChunkSender;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Fabric stand-in for NeoForge's ChunkWatchEvent.Sent: NeoForge fires it at the end of this same method. */
@Mixin(PlayerChunkSender.class)
public abstract class PlayerChunkSenderMixin {
    @Inject(method = "sendChunk", at = @At("TAIL"))
    private static void maphorizons$sent(ServerGamePacketListenerImpl listener, ServerLevel level, LevelChunk chunk,
                                         CallbackInfo ci) {
        ExploredSync.onChunkSent(listener.player, level, chunk.getPos());
    }
}
