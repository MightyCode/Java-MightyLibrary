package io.github.mightycode.mightylib.resources.svg;

import io.github.mightycode.mightylib.TestFiles;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Map;

import static io.github.mightycode.mightylib.resources.svg.SVGStyleCascadeTest.readFile;
import static org.junit.jupiter.api.Assertions.*;

// Real exports of the editors (drawn by the user of the engine): read with only the expected left-outs
class SVGExportsTest {
    private static final float EPSILON = 1e-3f;

    private static SVGDocument export(String editor) throws IOException {
        byte[] bytes = Files.readAllBytes(TestFiles.path("svg/exports/example-" + editor + ".svg"));
        return readFile(new String(bytes, StandardCharsets.UTF_8));
    }

    private static int fill(SVGNode node) {
        assertEquals(ESVGPaintType.COLOR, node.style().fill().type(), node.toString());
        return node.style().fill().rgba();
    }

    @Test
    void figma() throws IOException {
        SVGDocument document = export("figma");
        assertTrue(document.problems().isEmpty(), document.problems().toString());
        assertEquals(256, document.width(), EPSILON);
        assertEquals(13, document.nodeCount());
        assertEquals(11, document.pathCount());
        // The frame of Figma (a clip path that cuts nothing) is removed
        SVGGroup frame = (SVGGroup) document.root().children().get(0);
        assertNull(frame.style().clipPath());
        assertTrue(document.clipPaths().isEmpty());
        // fill="none" of the root, each shape its own color
        assertTrue(document.root().style().fill().isNone());
        assertEquals(0xDFF3FFFF, fill(frame.children().get(0)));
        SVGShape cheek = (SVGShape) frame.children().get(10);
        assertEquals("ellipse", cheek.element());
        assertEquals(0.6f, cheek.style().fillOpacity(), EPSILON);
        SVGShape smile = (SVGShape) frame.children().get(7);
        assertTrue(smile.style().fill().isNone());
        assertEquals(0xD96F00FF, smile.style().stroke().rgba());
    }

    @Test
    void illustrator() throws IOException {
        SVGDocument document = export("illustrator");
        assertTrue(document.problems().isEmpty(), document.problems().toString());
        assertEquals(256, document.width(), EPSILON);
        assertEquals(12, document.nodeCount());
        assertSame(document.root(), document.find("Layer_1"));
        // Colors of the classes of its style sheet
        assertEquals(0xCFEAFFFF, fill(((SVGGroup) document.find("Fond")).children().get(0)));
        assertEquals(0xC8442FFF, fill(document.find("Toit")));
        assertEquals("polygon", document.find("Toit").element());
        SVGStyle window = document.find("Fenetre_x5F_gauche").style();
        assertEquals(0x8FD3FFFF, window.fill().rgba());
        assertEquals(0xFFFFFFFF, window.stroke().rgba());
        assertEquals(3, window.strokeWidth(), EPSILON);
        assertEquals(10, window.strokeMiterLimit(), EPSILON);
        assertEquals(7, ((SVGGroup) document.find("Maison")).children().size());
    }

    @Test
    void inkscape() throws IOException {
        SVGDocument document = export("inkscape");
        // Its mesh gradient (and the script Inkscape adds to draw it in browsers) is not supported
        assertEquals(Map.of("element <meshgradient>", 1, "element <script>", 1,
                "paint of an unknown or unsupported id", 1), document.problems());
        // 210 x 297 mm at 96 dpi
        assertEquals(210 * 96 / 25.4f, document.width(), EPSILON);
        assertEquals(297 * 96 / 25.4f, document.height(), EPSILON);
        assertEquals(297, document.viewBoxHeight(), EPSILON);
        assertEquals(8, document.nodeCount());
        assertEquals(6, document.pathCount());
        assertNotNull(document.find("layer1"));
        assertEquals(0x000000FF, fill(document.find("rect1-8")));
        assertEquals(0.290228f, document.find("rect1-8").style().strokeWidth(), 1e-6f);
        // The shape painted by the mesh gradient: nothing, as it has no fallback
        assertTrue(document.find("rect1").style().fill().isNone());
        assertEquals(0xFFFF00FF, fill(document.find("path7")));
        assertEquals(0x008D63FF, fill(document.find("rect7")));
    }
}
