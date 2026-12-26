package io.github.mightycode.mightylib.resources.map.tiled;

import io.github.mightycode.mightylib.resources.ResourceException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

// The colors of Tiled: the alpha first, the # and the alpha optional
class TiledFormatTest {
    private static int color(String text) {
        return TiledFormat.color(text, "maps/room.tmj", "the tint");
    }

    @Test
    void theAlphaIsFirstAndOptional() {
        assertEquals(0xff336699, color("#336699"));
        assertEquals(0xff336699, color("336699"));
        assertEquals(0x80336699, color("#80336699"));
        assertEquals(0xffABCDEF, color("#FFabcdef"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "#", "#fff", "#gg0000", "#-12345", "+1234567", "#123456789"})
    void anotherTextIsRefusedWithItsFile(String text) {
        ResourceException refused = assertThrows(ResourceException.class, () -> color(text));
        assertTrue(refused.getMessage().contains("the tint: color " + text + " is not #AARRGGBB"),
                refused.getMessage());
    }
}
