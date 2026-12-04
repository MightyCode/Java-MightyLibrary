package io.github.mightycode.mightylib.resources.texture;

import io.github.mightycode.mightylib.graphics.internal.GLShareGroup;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ETextureUploadTest {
    @Test
    void parseIgnoresCaseAndSpaces() {
        assertEquals(ETextureUpload.PBO, ETextureUpload.parse("pbo"));
        assertEquals(ETextureUpload.PBO, ETextureUpload.parse(" PBO "));
        assertEquals(ETextureUpload.DIRECT, ETextureUpload.parse("Direct"));
    }

    @Test
    void parseGivesNullForAnUnknownOrMissingName() {
        assertNull(ETextureUpload.parse("dma"));
        assertNull(ETextureUpload.parse(""));
        assertNull(ETextureUpload.parse(null));
    }

    @Test
    void modeCanBeChangedAndNullMeansDirect() {
        TextureUploader uploader = new TextureUploader();
        assertEquals(ETextureUpload.DIRECT, uploader.getMode());

        uploader.setMode(ETextureUpload.PBO);
        assertEquals(ETextureUpload.PBO, uploader.getMode());

        uploader.setMode(null);
        assertEquals(ETextureUpload.DIRECT, uploader.getMode());
    }

    @Test
    void describeStartsAtZeroWhenTheModeIsSet() {
        TextureUploader uploader = new TextureUploader();
        uploader.setMode(ETextureUpload.PBO);
        JSONObject description = uploader.describe();

        assertEquals("PBO", description.getString("mode"));
        assertEquals(0, description.getInt("strips"));
        assertEquals(0, description.getInt("pixelBuffers"));
    }

    // One uploader per share group (per engine): the mode of one never changes the other
    @Test
    void eachShareGroupHasItsOwnUploader() {
        GLShareGroup first = new GLShareGroup();
        GLShareGroup second = new GLShareGroup();

        TextureUploader.ofGroup(first).setMode(ETextureUpload.PBO);

        assertSame(TextureUploader.ofGroup(first), TextureUploader.ofGroup(first));
        assertEquals(ETextureUpload.PBO, TextureUploader.ofGroup(first).getMode());
        assertEquals(ETextureUpload.DIRECT, TextureUploader.ofGroup(second).getMode());
    }

    @Test
    void theMeasuredSpeedIsSmoothed() {
        TextureUploader uploader = new TextureUploader();
        double start = uploader.bytesPerMillisecond();

        uploader.measured((long) (start * 2), 1);

        assertEquals(start * 1.3, uploader.bytesPerMillisecond(), 1e-6);
    }
}
