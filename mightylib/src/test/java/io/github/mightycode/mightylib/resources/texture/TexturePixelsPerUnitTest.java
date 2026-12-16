package io.github.mightycode.mightylib.resources.texture;

import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.DataTypeTestAccess;
import io.github.mightycode.mightylib.resources.LoaderTestAccess;
import org.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

// Field "pixelsPerUnit" of textures.json: the image pixels per world unit of a texture, read with the list (no GL)
class TexturePixelsPerUnitTest {
    @TempDir
    Path folder;

    private TextureDataLoader loader;

    @BeforeEach
    void setUp() throws IOException {
        Files.createDirectories(folder.resolve("textures"));
        loader = LoaderTestAccess.attached(new TextureDataLoader(), folder);
    }

    private Map<String, DataType> list(String textures) throws IOException {
        Files.write(folder.resolve("textures/textures.json"),
                ("{\"textures\":" + textures + "}").getBytes(StandardCharsets.UTF_8));
        Map<String, DataType> data = new HashMap<>();
        loader.create(data);
        return data;
    }

    private static float ppu(Map<String, DataType> data, String name) {
        return ((TextureData) data.get(name)).getPixelsPerUnit();
    }

    @Test
    void absentIsZeroAndWrittenIsRead() throws IOException {
        Map<String, DataType> data = list("{"
                + "\"low\":{\"file\":\"low.png\",\"qualityType\":\"pixelart\"},"
                + "\"high\":{\"file\":\"high.png\",\"qualityType\":\"pixelart\",\"pixelsPerUnit\":32},"
                + "\"half\":{\"file\":\"half.png\",\"qualityType\":\"pixelart\",\"pixelsPerUnit\":0.5}}");

        assertEquals(0f, ppu(data, "low"));
        assertEquals(32f, ppu(data, "high"));
        assertEquals(0.5f, ppu(data, "half"));
    }

    // The texture is still listed, its value ignored: the camera of its renderers decides
    @Test
    void zeroNegativeOrNotANumberIgnored() throws IOException {
        Map<String, DataType> data = list("{"
                + "\"zero\":{\"file\":\"zero.png\",\"qualityType\":\"pixelart\",\"pixelsPerUnit\":0},"
                + "\"negative\":{\"file\":\"negative.png\",\"qualityType\":\"pixelart\",\"pixelsPerUnit\":-16},"
                + "\"text\":{\"file\":\"text.png\",\"qualityType\":\"pixelart\",\"pixelsPerUnit\":\"16\"}}");

        assertEquals(0f, ppu(data, "zero"));
        assertEquals(0f, ppu(data, "negative"));
        assertEquals(0f, ppu(data, "text"));
    }

    @Test
    void setterRefusesNegative() {
        TextureData data = new TextureData("test", "test.png");
        assertThrows(IllegalArgumentException.class, () -> data.setPixelsPerUnit(-1f));
        assertThrows(IllegalArgumentException.class, () -> data.setPixelsPerUnit(Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> data.setPixelsPerUnit(Float.POSITIVE_INFINITY));
        data.setPixelsPerUnit(0f);
        assertEquals(0f, data.getPixelsPerUnit());
    }

    // A hot reload keeps the value of the list
    @Test
    void reloadCopyKeepsIt() {
        TextureData data = new TextureData("test", "test.png");
        data.setPixelsPerUnit(32f);
        TextureData copy = (TextureData) DataTypeTestAccess.reloadCopy(data);

        assertEquals(32f, copy.getPixelsPerUnit());
    }

    @Test
    void describedByTheCommandResourcesWhenDeclared() {
        TextureData data = new TextureData("test", "test.png");
        assertFalse(details(data).has("pixelsPerUnit"));
        data.setPixelsPerUnit(32f);
        assertEquals(32.0, details(data).getDouble("pixelsPerUnit"));
    }

    private static JSONObject details(TextureData data) {
        JSONObject details = new JSONObject();
        DataTypeTestAccess.describeDetails(data, details);
        return details;
    }
}
