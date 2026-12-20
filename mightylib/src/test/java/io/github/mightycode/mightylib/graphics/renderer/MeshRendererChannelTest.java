package io.github.mightycode.mightylib.graphics.renderer;

import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.cutout.Cutout2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// The texture units of addTextureChannel: 1 to MAX_TEXTURE_CHANNELS but the table of the 2D batch, an error otherwise
// (was silently ignored)
class MeshRendererChannelTest {
    @Test
    void channelsInRangeAreAccepted() {
        assertDoesNotThrow(() -> MeshRenderer.checkTextureChannel(1));
        assertDoesNotThrow(() -> MeshRenderer.checkTextureChannel(MeshRenderer.MAX_TEXTURE_CHANNELS));
    }

    @Test
    void channelsOutOfRangeAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> MeshRenderer.checkTextureChannel(0));
        assertThrows(IllegalArgumentException.class,
                () -> MeshRenderer.checkTextureChannel(MeshRenderer.MAX_TEXTURE_CHANNELS + 1));
    }

    @Test
    void unitOfTheBatchTableIsRefused() {
        assertThrows(IllegalArgumentException.class,
                () -> MeshRenderer.checkTextureChannel(DrawBatch2D.TABLE_UNIT));
    }

    @Test
    void unitsOfTheLightAndCutoutImagesAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> MeshRenderer.checkTextureChannel(Lighting2D.IMAGE_UNIT));
        assertThrows(IllegalArgumentException.class, () -> MeshRenderer.checkTextureChannel(Cutout2D.IMAGE_UNIT));
    }
}
