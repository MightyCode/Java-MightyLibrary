package io.github.mightycode.mightylib.main.internal;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

// The version read in the files of a classpath made by the test (a folder each, as target/classes)
class BuildVersionsTest {
    @TempDir
    Path root;

    // Null: a folder without the file
    private BuildVersions.Found read(String... contents) throws IOException {
        return readFile(BuildVersions.GAME_FILE, contents);
    }

    private BuildVersions.Found readFile(String name, String... contents) throws IOException {
        URL[] folders = new URL[contents.length];
        for (int i = 0; i < contents.length; ++i) {
            Path folder = root.resolve("classes" + i);
            Path file = folder.resolve(name);
            Files.createDirectories(file.getParent());
            if (contents[i] != null)
                Files.writeString(file, contents[i]);
            folders[i] = folder.toUri().toURL();
        }
        try (URLClassLoader loader = new URLClassLoader(folders, null)) {
            return BuildVersions.Read(loader, name);
        }
    }

    @Test
    void theVersionWrittenByTheBuild() throws IOException {
        BuildVersions.Found found = read("version=1.6.0-SNAPSHOT \r\n");
        assertEquals("1.6.0-SNAPSHOT", found.version());
        assertNull(found.problem());
    }

    @Test
    void aGameWithoutFileIsNotAProblem() throws IOException {
        BuildVersions.Found found = read((String) null);
        assertNull(found.version());
        assertNull(found.problem());
    }

    @ParameterizedTest
    @ValueSource(strings = {"version=@project.version@", "version=${project.version}"})
    void aFileThatIsNotFilteredIsReported(String content) throws IOException {
        BuildVersions.Found found = read(content);
        assertNull(found.version());
        assertTrue(found.problem().contains("Reload the Maven projects"), found.problem());
        assertTrue(found.problem().contains(BuildVersions.GAME_FILE), found.problem());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "version=", "version=  ", "name=1.0"})
    void aFileWithoutVersionIsReported(String content) throws IOException {
        BuildVersions.Found found = read(content);
        assertNull(found.version());
        assertTrue(found.problem().contains("has no \"version\""), found.problem());
    }

    @Test
    void anUnreadableFileIsReported() throws IOException {
        // An escape that is not one: refused by the reader of the properties
        BuildVersions.Found found = read("version=\\u00zz");
        assertNull(found.version());
        assertTrue(found.problem().contains("can't be read"), found.problem());
    }

    @Test
    void theFirstOfTwoVersionsIsUsedAndReported() throws IOException {
        BuildVersions.Found found = read("version=1.0", "version=2.0");
        assertEquals("1.0", found.version());
        assertTrue(found.problem().contains("classes0") && found.problem().contains("classes1"), found.problem());
        assertTrue(found.problem().contains("setProjectVersion"), found.problem());
    }

    // Not chosen by the configuration of the game
    @Test
    void theProblemsOfTheFileOfTheEngineSpeakOfTheEngine() throws IOException {
        BuildVersions.Found two = readFile(BuildVersions.ENGINE_FILE, "version=1.0", "version=2.0");
        assertEquals("1.0", two.version());
        assertTrue(two.problem().contains("Several versions of the engine"), two.problem());
        assertFalse(two.problem().contains("setProjectVersion"), two.problem());

        BuildVersions.Found notFiltered = readFile(BuildVersions.ENGINE_FILE, "version=@project.version@");
        assertTrue(notFiltered.problem().contains("was not replaced"), notFiltered.problem());
        assertFalse(notFiltered.problem().contains("game-parent"), notFiltered.problem());
    }

    @Test
    void aByteOrderMarkIsNotAPartOfTheKey() throws IOException {
        BuildVersions.Found found = read("\uFEFFversion=1.0");
        assertEquals("1.0", found.version());
        assertNull(found.problem());
    }

    @Test
    void theSameVersionTwiceIsNotAProblem() throws IOException {
        BuildVersions.Found found = read("version=1.0", "version=1.0");
        assertEquals("1.0", found.version());
        assertNull(found.problem());
    }

    // Filtered by the pom of the library
    @Test
    void theEngineHasItsVersion() {
        assertNull(BuildVersions.Engine().problem());
        assertTrue(BuildVersions.Engine().version().matches("\\d+\\.\\d+.*"), BuildVersions.Engine().version());
    }
}
