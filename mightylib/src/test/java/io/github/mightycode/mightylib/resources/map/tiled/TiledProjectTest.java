package io.github.mightycode.mightylib.resources.map.tiled;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.resources.DataTypeTestAccess;
import io.github.mightycode.mightylib.resources.ResourceException;
import io.github.mightycode.mightylib.resources.map.EPropertyType;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.map.TileSet;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

// The classes and enums of the projects of Tiled complete the elements of the files: class < file
@ExtendWith(BareEngineExtension.class)
class TiledProjectTest {
    private static final String GAME = "project/game.tiled-project";
    private static final String MOD = "project/mod.tiled-project";

    @BeforeEach
    void setUp() {
        MainThreadTestAccess.setCurrentAsMain();
    }

    private static TiledTestResources files(String... projects) {
        TiledProjects declared = new TiledProjects(List.of(projects));
        return new TiledTestResources(List.of(new TiledProjectLoader()), new TiledTileSetReader(declared));
    }

    @Test
    void projectClassesAndEnums() {
        TiledTestResources files = files();
        TiledProject game = files.resources.getResource(TiledProject.class, "game");
        assertNotNull(game);
        TiledProjectLoader loader = files.projectLoader();
        loader.initWithFile(game);

        assertEquals(List.of("Shadow", "Ground", "Room"), List.copyOf(game.classNames()));
        assertEquals(List.of("Surface", "Layer"), List.copyOf(game.enumNames()));
        assertEquals(List.of("Stone", "Wood", "Ice"), game.enumValues("Surface"));
        assertFalse(game.enumStoredAsInt("Surface"));
        assertTrue(game.enumStoredAsInt("Layer"));
        assertEquals(Set.of("tile", "object"), game.classUsage("Ground"));

        MapProperties ground = game.classDefaults("Ground");
        assertEquals("Ground", ground.className());
        assertTrue(ground.getBool("Solid", false));
        assertEquals(0.5f, ground.getFloat("Friction", 0));
        assertEquals("Stone", ground.getString("Material", ""));
        assertEquals("Surface", ground.customType("Material"));
        assertEquals(1, ground.getInt("Order", 0));
        assertEquals("Layer", ground.customType("Order"));
        assertEquals(0xff808080, ground.getColorArgb("Tint", 0));
        assertEquals("sounds/ground.ogg", ground.getFile("Sound", null), "relative to the project");
        assertEquals(EPropertyType.OBJECT, ground.type("Target"));
        MapProperties shade = ground.getNested("Shade");
        assertEquals("Shadow", shade.className());
        assertEquals(4f, shade.getFloat("Length", 0), "a nested class: its defaults");
        assertEquals(2, shade.getInt("Blur", 0), "then the values of the member");
        assertSame(MapProperties.EMPTY, game.classDefaults("Missing"));
    }

    @Test
    void tileCompletedByItsClass() {
        TiledTestResources files = files(GAME);
        TileSet classy = files.resources.getResource(TileSet.class, "classy");
        files.tileSets.initWithFile(classy);

        MapProperties ground = classy.tileProperties(0);
        assertEquals("Ground", ground.className());
        assertFalse(ground.getBool("Solid", true), "the file wins over its class");
        assertEquals(0.5f, ground.getFloat("Friction", 0), "a value the file does not write: the one of the class");
        assertEquals("Ice", ground.getString("Material", ""));
        assertEquals(6f, ground.getNested("Shade").getFloat("Length", 0));
        assertEquals(1, ground.getNested("Shade").getInt("Blur", 0), "the defaults of the nested class");

        MapProperties unknown = classy.tileProperties(1);
        assertEquals("Unknown", unknown.className(), "an unknown class is not an error");
        assertEquals(2, unknown.getInt("Size", 0));

        assertTrue(DataTypeTestAccess.dependencies(classy).contains(
                files.resources.getResource(TiledProject.class, "game")), "a project saved again reads the tile set again");
    }

    @Test
    void projectsMergedInTheirOrder() {
        TiledTestResources files = files(GAME, MOD);
        TileSet classy = files.resources.getResource(TileSet.class, "classy");
        files.tileSets.initWithFile(classy);

        MapProperties ground = classy.tileProperties(0);
        assertEquals(0.9f, ground.getFloat("Friction", 0), "a class of a later project replaces the earlier one");
        assertFalse(ground.has("Tint"), "the whole class is replaced");
        assertTrue(classy.tileProperties(2).getBool("Slippery", false), "a class of the later project only");
    }

    @Test
    void withoutProjectTheFileValuesOnly() {
        TiledTestResources files = files();
        TileSet classy = files.resources.getResource(TileSet.class, "classy");
        files.tileSets.initWithFile(classy);

        MapProperties ground = classy.tileProperties(0);
        assertEquals("Ground", ground.className());
        assertFalse(ground.has("Friction"));
        assertEquals(6f, ground.getNested("Shade").getFloat("Length", 0));
        assertFalse(ground.getNested("Shade").has("Blur"));
    }

    @Test
    void declaredProjectMissing() {
        TiledTestResources files = files("project/missing.tiled-project");
        TileSet classy = files.resources.getResource(TileSet.class, "classy");
        ResourceException failure = assertThrows(ResourceException.class, () -> files.tileSets.initWithFile(classy));
        assertTrue(failure.getMessage().contains("project/missing.tiled-project"), failure.getMessage());
    }

    // One parsing of the projects for all the files read, until the text of one changes
    @Test
    void classesSharedUntilAProjectChanges(@TempDir Path root) throws IOException {
        // The list the loader of the textures asks for
        Files.createDirectories(root.resolve("textures"));
        Files.writeString(root.resolve("textures/textures.json"), "{}");
        Path file = root.resolve("game.tiled-project");
        Files.writeString(file, project("Coin"));
        Files.writeString(root.resolve("mod.tiled-project"), project("Spike"));
        TiledTestResources files = new TiledTestResources(root, List.of(new TiledProjectLoader()));
        TiledProjects projects = new TiledProjects(List.of("game.tiled-project", "mod.tiled-project"));

        TileSet first = new TileSet("first", "first.tsj");
        TileSet second = new TileSet("second", "second.tsj");
        TiledClasses classes = projects.classes(first, files.resources);
        assertEquals(List.of("Coin", "Spike"), List.copyOf(classes.classNames()));
        assertSame(classes, projects.classes(second, files.resources));
        assertEquals(2, DataTypeTestAccess.dependencies(second).size(), "the projects stay dependencies of each file");

        // The same length, saved at once: the text tells, not the date nor the size
        Files.writeString(file, project("Door"));
        assertEquals(List.of("Door", "Spike"), List.copyOf(projects.classes(first, files.resources).classNames()));

        Files.writeString(file, "{ not JSON");
        ResourceException failure = assertThrows(ResourceException.class,
                () -> projects.classes(first, files.resources));
        assertTrue(failure.getMessage().contains("invalid JSON in game.tiled-project"), failure.getMessage());

        Files.writeString(file, project("Key"));
        assertEquals(List.of("Key", "Spike"), List.copyOf(projects.classes(first, files.resources).classNames()));
    }

    private static String project(String className) {
        return "{\"propertyTypes\": [{\"type\": \"class\", \"name\": \"" + className + "\", \"members\": []}]}";
    }

    // Like the extensions of the readers: without case
    @Test
    void projectsAndTemplatesFoundWithoutCase() {
        assertEquals("Game", new TiledProjectLoader().filterFile("project/Game.TILED-PROJECT"));
        assertEquals("door", new TiledTemplateLoader().filterFile("templates/door.TJ"));
        assertNull(new TiledTemplateLoader().filterFile("templates/door.tjs"));
    }
}
