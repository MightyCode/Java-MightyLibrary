package io.github.mightycode.mightylib.resources.texture;

import io.github.mightycode.mightylib.resources.LoaderTestAccess;
import io.github.mightycode.mightylib.resources.ResourceException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The files taken for icons; a wrong icon file is a failure of the data (one line, the default icon stays), not a stack
// trace
class IconLoaderTest {
    @TempDir
    Path folder;

    @Test
    void aPngOfAFolderIconIsAnIconAndTheOthersAreNot() {
        IconLoader loader = new IconLoader();
        assertEquals("icon", loader.filterFile("icon/icon.png"));
        assertEquals("small", loader.filterFile("assets/game/icon/small.png"));
        assertEquals("icon", loader.filterFile("icon/icon.ico"));
        assertEquals("logo", loader.filterFile("logo.ico"));
        assertNull(loader.filterFile("textures/player.png"));
        assertNull(loader.filterFile("textures/myicon/player.png"));
        assertNull(loader.filterFile("icon/world/player.png"));
        assertNull(loader.filterFile("icon.png"));
        assertNull(loader.filterFile("icon/readme.txt"));
    }

    @Test
    void anIconOfWindowsIsRefusedWithWhatToGive() throws IOException {
        // The header of a real .ico file
        Files.write(folder.resolve("icon.ico"), new byte[]{0, 0, 1, 0, 1, 0, 16, 16, 0, 0, 1, 0, 32, 0});
        IconLoader loader = LoaderTestAccess.attached(new IconLoader(), folder);
        ResourceException error = assertThrows(ResourceException.class,
                () -> loader.initWithFile(new Icon("icon", "icon.ico")));
        assertTrue(error.getMessage().contains("give a PNG"), error.getMessage());
    }

    @Test
    void aMissingFileIsAResourceFailure() {
        IconLoader loader = LoaderTestAccess.attached(new IconLoader(), folder);
        Icon icon = new Icon("icon", "missing.png");
        ResourceException error = assertThrows(ResourceException.class, () -> loader.initWithFile(icon));
        assertTrue(error.getMessage().contains("missing.png"));
    }

    @Test
    void aFileThatIsNotAnImageIsAResourceFailure() throws IOException {
        Files.write(folder.resolve("text.png"), "not an image".getBytes());
        IconLoader loader = LoaderTestAccess.attached(new IconLoader(), folder);
        Icon icon = new Icon("icon", "text.png");
        assertThrows(ResourceException.class, () -> loader.initWithFile(icon));
    }
}
