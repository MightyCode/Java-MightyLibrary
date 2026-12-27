package io.github.mightycode.mightylib.resources.svg;

import io.github.mightycode.mightylib.TestFiles;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static io.github.mightycode.mightylib.resources.svg.SVGStyleCascadeTest.readFile;
import static org.junit.jupiter.api.Assertions.*;

// Real exports of the editors, read with only the expected left-outs: drawings of the author of the project
// (example-*), icons of the Tango Desktop Project (Inkscape) and of Fluent Emoji (Figma)
class SVGExportsTest {
    private static final float EPSILON = 1e-3f;

    private static SVGDocument export(String editor) throws IOException {
        return file("example-" + editor);
    }

    private static SVGDocument file(String name) throws IOException {
        byte[] bytes = Files.readAllBytes(TestFiles.path("svg/exports/" + name + ".svg"));
        return readFile(new String(bytes, StandardCharsets.UTF_8));
    }

    private static SVGGradient gradient(SVGNode node) {
        assertEquals(ESVGPaintType.GRADIENT, node.style().fill().type(), node.toString());
        return node.style().fill().gradient();
    }

    // The ids of the groups under the root: the layers of Inkscape
    private static List<String> layers(SVGDocument document) {
        List<String> ids = new ArrayList<>();
        for (SVGNode child : document.root().children()) {
            assertInstanceOf(SVGGroup.class, child, child.toString());
            ids.add(child.id());
        }
        return ids;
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

    @Test
    void tangoDocumentNew() throws IOException {
        SVGDocument document = file("tango-document-new");
        assertTrue(document.problems().isEmpty(), document.problems().toString());
        // width and height without a view box
        assertFalse(document.hasViewBox());
        assertEquals(48, document.width(), EPSILON);
        assertEquals(48, document.height(), EPSILON);
        assertEquals(19, document.nodeCount());
        assertEquals(12, document.pathCount());
        // Three layers: shadow, base, the star of "new" (the handle of the demo)
        assertEquals(List.of("layer6", "layer1", "layer4"), layers(document));
        SVGGroup star = (SVGGroup) document.find("layer4");
        assertTrue(star.displayed());
        assertSame(star, document.find("path12511").parent());
        assertEquals(ESVGGradientType.RADIAL, gradient(document.find("path12511")).type());
        // The shadow scaled by its group
        assertEquals(2.165152e-2f, document.find("g5022").transform().m00(), 1e-8f);
        assertEquals(ESVGGradientType.LINEAR, gradient(document.find("rect4173")).type());
    }

    @Test
    void tangoDialogError() throws IOException {
        SVGDocument document = file("tango-dialog-error");
        assertTrue(document.problems().isEmpty(), document.problems().toString());
        assertEquals(48, document.width(), EPSILON);
        assertEquals(11, document.nodeCount());
        assertEquals(5, document.pathCount());
        assertEquals(List.of("layer2", "layer1", "layer3", "layer4"), layers(document));
        assertEquals(ESVGGradientType.RADIAL, gradient(document.find("path6548")).type());
        assertEquals(ESVGGradientType.LINEAR, gradient(document.find("path3955")).type());
    }

    @Test
    void tangoFaceSmile() throws IOException {
        SVGDocument document = file("tango-face-smile");
        assertTrue(document.problems().isEmpty(), document.problems().toString());
        assertEquals(48, document.width(), EPSILON);
        assertEquals(12, document.nodeCount());
        assertEquals(9, document.pathCount());
        assertEquals(List.of("layer1"), layers(document));
        // The circles of Inkscape (sodipodi:type="arc") are read from their path data
        assertEquals("path", document.find("path4563").element());
        assertEquals(ESVGGradientType.RADIAL, gradient(document.find("path4563")).type());
        // A gradient of an older Illustrator file pasted in Inkscape, scaled by its gradientTransform
        SVGGradient smile = gradient(document.find("path8606"));
        assertEquals("aigrd2", smile.id());
        assertEquals(ESVGGradientType.RADIAL, smile.type());
        assertEquals(1.25f, smile.transform().m00(), EPSILON);
    }

    @Test
    void fluentGemStone() throws IOException {
        SVGDocument document = file("fluent-gem-stone");
        assertTrue(document.problems().isEmpty(), document.problems().toString());
        assertEquals(32, document.width(), EPSILON);
        assertEquals(32, document.viewBoxWidth(), EPSILON);
        assertEquals(15, document.nodeCount());
        assertEquals(14, document.pathCount());
        // fill="none" of the root, each path a color then its gradients on top (ids of the paints of Figma)
        assertTrue(document.root().style().fill().isNone());
        assertEquals(0x72ADF1FF, fill(document.root().children().get(0)));
        SVGGradient paint = gradient(document.root().children().get(1));
        assertEquals("paint0_linear_18_17750", paint.id());
        assertEquals(ESVGGradientType.LINEAR, paint.type());
        assertEquals(ESVGUnits.USER_SPACE_ON_USE, paint.units());
    }

    @Test
    void fluentRedApple() throws IOException {
        SVGDocument document = file("fluent-red-apple");
        // Its two blurs (filtered groups of the leaf) are left out, the shapes drawn without them
        assertEquals(Map.of("element <filter>", 2, "property filter", 2), document.problems());
        assertEquals(32, document.width(), EPSILON);
        assertEquals(11, document.nodeCount());
        assertEquals(8, document.pathCount());
        SVGGroup blurred = (SVGGroup) document.root().children().get(1);
        assertEquals(1, blurred.children().size());
        assertEquals(ESVGGradientType.LINEAR, gradient(document.root().children().get(0)).type());
        assertNotNull(document.gradient("paint3_radial_18_28992"));
        assertEquals(ESVGGradientType.RADIAL, document.gradient("paint3_radial_18_28992").type());
    }
}
