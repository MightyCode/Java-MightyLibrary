package io.github.mightycode.mightylib.scenes.screen;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.*;

// A game can write the block of the inputs of the engine: its source, copied to the package of a game, compiles
class ControlsBlockApiTest {
    private static final String PACKAGE = ControlsBlock.class.getPackage().getName();

    @Test
    void theBlockOfTheInputsIsWrittenOverThePublicClasses(@TempDir Path folder) throws IOException {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        assertNotNull(compiler, "a JDK runs the tests");
        String source = Files.readString(Paths.get("src", "main", "java")
                .resolve(PACKAGE.replace('.', '/')).resolve("ControlsBlock.java"));
        assertFalse(source.contains(".internal."), "a package that is not for the games");
        Path copy = folder.resolve("ControlsBlock.java");
        Files.writeString(copy, source.replace("package " + PACKAGE + ";",
                "package game;\n\nimport " + PACKAGE + ".*;"));

        ByteArrayOutputStream errors = new ByteArrayOutputStream();
        int status = compiler.run(null, null, errors, "-proc:none", "-nowarn", "-d", folder.toString(),
                "-cp", System.getProperty("java.class.path"), copy.toString());
        assertEquals(0, status, errors.toString(StandardCharsets.UTF_8));
    }
}
