package io.github.mightycode.mightylib.resources.svg;

import io.github.mightycode.mightylib.resources.ResourceException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static io.github.mightycode.mightylib.resources.svg.SVGStyleCascadeTest.readFile;
import static io.github.mightycode.mightylib.resources.svg.SVGStyleCascadeTest.style;
import static org.junit.jupiter.api.Assertions.*;

// The reader reads nothing outside of the file, and a file written to exhaust the memory fails
class SVGSecurityTest {
    @Test
    void externalEntityIsNotRead(@TempDir Path folder) throws IOException {
        Path secret = folder.resolve("secret.css");
        Files.write(secret, "rect { fill: blue }".getBytes(StandardCharsets.UTF_8));
        String content = "<?xml version='1.0'?><!DOCTYPE svg [<!ENTITY xxe SYSTEM '" + secret.toUri() + "'>]>"
                + "<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 10 10'><style>&xxe;</style>"
                + "<rect id='r' width='1' height='1'/></svg>";
        SVGDocument document;
        try {
            document = SVGReader.read(content);
        } catch (ResourceException e) {
            // Refusing the file is as safe as ignoring the entity
            return;
        }
        assertEquals(0x000000FF, style(document, "r").fill().rgba());
    }

    @Test
    void externalDtdIsNotFetched() {
        // Old exports name the DTD of SVG 1.1 by its URL: read without fetching it
        SVGDocument document = readFile("<?xml version='1.0' standalone='no'?>"
                + "<!DOCTYPE svg PUBLIC '-//W3C//DTD SVG 1.1//EN' 'http://localhost:1/svg11.dtd'>"
                + "<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 10 10'><rect id='r' width='1' height='1'/></svg>");
        assertNotNull(document.find("r"));
    }

    @Test
    void internalDtdOfIllustratorIsRead() {
        SVGDocument document = readFile("<?xml version='1.0' encoding='utf-8'?>"
                + "<!DOCTYPE svg PUBLIC '-//W3C//DTD SVG 1.1//EN' 'http://www.w3.org/Graphics/SVG/1.1/DTD/svg11.dtd' ["
                + "<!ENTITY ns_svg 'http://www.w3.org/2000/svg'><!ENTITY st0 'fill:#FF0000;'>]>"
                + "<svg version='1.1' xmlns='&ns_svg;' viewBox='0 0 10 10'>"
                + "<rect id='r' style='&st0;' width='1' height='1'/></svg>");
        assertEquals(0xFF0000FF, style(document, "r").fill().rgba());
    }

    @Test
    void entityExpansionIsBounded() {
        StringBuilder dtd = new StringBuilder("<!ENTITY e0 'lollollollollollollollollollol'>");
        for (int i = 1; i <= 10; i++) {
            dtd.append("<!ENTITY e").append(i).append(" '");
            for (int j = 0; j < 10; j++)
                dtd.append("&e").append(i - 1).append(';');
            dtd.append("'>");
        }
        String content = "<?xml version='1.0'?><!DOCTYPE svg [" + dtd + "]>"
                + "<svg xmlns='http://www.w3.org/2000/svg'><desc>&e10;</desc></svg>";
        assertThrows(ResourceException.class, () -> SVGReader.read(content));
    }

    @Test
    void malformedFilesFail() {
        assertThrows(ResourceException.class, () -> SVGReader.read("<svg xmlns='http://www.w3.org/2000/svg'><g></svg>"));
        assertThrows(ResourceException.class, () -> SVGReader.read("not xml"));
        assertThrows(ResourceException.class, () -> SVGReader.read(""));
        ResourceException root = assertThrows(ResourceException.class,
                () -> SVGReader.read("<html xmlns='http://www.w3.org/1999/xhtml'/>"));
        assertTrue(root.getMessage().contains("<html>"), root.getMessage());
    }

    @Test
    void boundsOfAFile() {
        StringBuilder deep = new StringBuilder("<svg xmlns='http://www.w3.org/2000/svg'>");
        for (int i = 0; i < SVGReader.MAX_DEPTH + 1; i++)
            deep.append("<g>");
        for (int i = 0; i < SVGReader.MAX_DEPTH + 1; i++)
            deep.append("</g>");
        deep.append("</svg>");
        assertThrows(ResourceException.class, () -> SVGReader.read(deep.toString()));

        StringBuilder large = new StringBuilder(SVGReader.MAX_CHARACTERS + 64);
        large.append("<svg xmlns='http://www.w3.org/2000/svg'><!--");
        while (large.length() <= SVGReader.MAX_CHARACTERS)
            large.append("0123456789abcdef");
        large.append("--></svg>");
        ResourceException size = assertThrows(ResourceException.class, () -> SVGReader.read(large.toString()));
        assertTrue(size.getMessage().contains("larger"), size.getMessage());

        StringBuilder coordinates = new StringBuilder("<svg xmlns='http://www.w3.org/2000/svg'><defs><path id='p' d='M0 0");
        for (int i = 0; i < 1000; i++)
            coordinates.append(" L1 1");
        coordinates.append("'/></defs>");
        // 2 002 coordinates per copy, 2 100 copies
        for (int i = 0; i < 2100; i++)
            coordinates.append("<use href='#p'/>");
        coordinates.append("</svg>");
        ResourceException many = assertThrows(ResourceException.class, () -> SVGReader.read(coordinates.toString()));
        assertTrue(many.getMessage().contains("coordinates"), many.getMessage());
    }
}
