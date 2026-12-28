package io.github.mightycode.mightylib.resources;

import org.junit.jupiter.api.Test;

import java.util.List;

import static io.github.mightycode.mightylib.resources.DataType.TYPE_SET_UP.MAIN_CONTEXT;
import static org.junit.jupiter.api.Assertions.*;

// A few data loaded before Resources.init (the icon of the window), the others registered and loaded as usual
class ResourcesBeforeInitTest extends ResourcesTestBase {
    private static final String OWNER = "engine icon";

    @Test
    void onlyTheAskedDataAreLoadedAndTheRestFollows() throws Exception {
        FakeData icon = fake(MAIN_CONTEXT, "icon");
        FakeData other = fake(MAIN_CONTEXT, "other");
        batch("first", "icon", "other");

        assertEquals(List.of(icon), resources.loadBeforeInit(FakeData.class, List.of("icon", "unknown"), OWNER));
        assertTrue(icon.isLoaded());
        assertFalse(other.isLoaded());
        assertFalse(resources.isInitialized());

        start();
        assertSame(icon, resources.getResource(FakeData.class, "icon"), "registered once");
        resources.loadBatch("first");
        pump();
        assertTrue(other.isLoaded());

        resources.unloadBatch("first");
        pump();
        assertTrue(icon.isLoaded(), "still held by its owner");
        assertFalse(other.isLoaded());
    }

    @Test
    void refusedOnceInitialized() {
        start();
        assertThrows(IllegalStateException.class,
                () -> resources.loadBeforeInit(FakeData.class, List.of("icon"), OWNER));
    }
}
