package com.volcanicmg.maphorizons.mixin;

import com.volcanicmg.maphorizons.client.xaero.LeafTextures;
import java.nio.ByteBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import xaero.map.highlight.DimensionHighlighterHandler;
import xaero.map.pool.buffer.PoolTextureDirectBufferUnit;
import xaero.map.region.texture.LeafRegionTexture;

/**
 * Exposes the texture being highlighted so the terrain highlighter can skip chunks Xaero has real data for, and
 * guards Xaero's upload of a texture whose colour buffer was dropped while it was queued (issue #1).
 */
@Mixin(value = LeafRegionTexture.class, remap = false)
public abstract class LeafTextureMixin {
    private static final ByteBuffer NO_BUFFER = ByteBuffer.allocate(0);

    /**
     * Xaero 1.47.0 rewinds {@code this.colorBuffer} after uploading the highlighted copy, but its world-save refresh
     * can null that buffer on a texture still queued for upload; the highlight-only upload then NPEs. Rewinding a
     * missing buffer is a no-op, as in Xaero's other upload branch. Optional so a fixed Xaero still loads.
     */
    @Redirect(method = "uploadNonCache", require = 0, at = @At(value = "INVOKE",
            target = "Lxaero/map/pool/buffer/PoolTextureDirectBufferUnit;getDirectBuffer()Ljava/nio/ByteBuffer;"))
    private ByteBuffer maphorizons$nullSafeColorBuffer(PoolTextureDirectBufferUnit unit) {
        return unit == null ? NO_BUFFER : unit.getDirectBuffer();
    }

    @Inject(method = "applyHighlights", at = @At("HEAD"))
    private void maphorizons$enter(DimensionHighlighterHandler handler, PoolTextureDirectBufferUnit buffer,
                                   boolean separateBuffer, CallbackInfoReturnable<PoolTextureDirectBufferUnit> cir) {
        LeafTextures.CURRENT.set((LeafRegionTexture) (Object) this);
    }

    @Inject(method = "applyHighlights", at = @At("RETURN"))
    private void maphorizons$exit(DimensionHighlighterHandler handler, PoolTextureDirectBufferUnit buffer,
                                  boolean separateBuffer, CallbackInfoReturnable<PoolTextureDirectBufferUnit> cir) {
        LeafTextures.CURRENT.remove();
    }
}
