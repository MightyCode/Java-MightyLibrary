package io.github.mightycode.mightylib.resources.svg;

import io.github.mightycode.mightylib.graphics.path.EFillRule;
import org.junit.jupiter.api.Test;

import static io.github.mightycode.mightylib.resources.svg.SVGStyleCascadeTest.read;
import static io.github.mightycode.mightylib.resources.svg.SVGStyleCascadeTest.readFile;
import static io.github.mightycode.mightylib.resources.svg.SVGStyleCascadeTest.style;
import static org.junit.jupiter.api.Assertions.*;

// Clip paths: kept in the tree, drawn without a report (SVGGeometryTest), the frame of Figma removed, a clip path of
// a clip path reported and ignored
class SVGClipPathTest {
    private static final float EPSILON = 1e-4f;

    @Test
    void figmaFrameIsRemoved() {
        SVGDocument document = readFile("<svg width='24' height='24' viewBox='0 0 24 24' fill='none'"
                + " xmlns='http://www.w3.org/2000/svg'><g id='g' clip-path='url(#clip0_1_2)'>"
                + "<path d='M2 2H22V22H2Z' fill='#1E1E1E'/></g><defs><clipPath id='clip0_1_2'>"
                + "<rect width='24' height='24' fill='white'/></clipPath></defs></svg>");
        assertNull(style(document, "g").clipPath());
        assertTrue(document.clipPaths().isEmpty());
        assertTrue(document.problems().isEmpty(), document.problems().toString());
    }

    @Test
    void clipThatCutsIsKeptWithoutReport() {
        SVGDocument document = read("<clipPath id='c' clip-rule='evenodd'><circle cx='50' cy='50' r='40'/>"
                + "<rect x='0' y='0' width='10' height='10' transform='translate(5 0)'/></clipPath>"
                + "<g id='g' clip-path='url(#c)'><rect width='100' height='100'/></g>"
                + "<rect id='r' clip-path='url(#c)' width='1' height='1'/>");
        SVGClipPath clipPath = style(document, "g").clipPath();
        assertNotNull(clipPath);
        assertSame(clipPath, style(document, "r").clipPath());
        assertSame(clipPath, document.clipPath("c"));
        assertEquals(ESVGUnits.USER_SPACE_ON_USE, clipPath.units());
        assertEquals(2, clipPath.shapes().size());
        assertEquals("circle", clipPath.shapes().get(0).element());
        assertNull(clipPath.shapes().get(0).parent());
        assertEquals(EFillRule.EVEN_ODD, clipPath.shapes().get(0).style().clipRule());
        assertEquals(5, clipPath.shapes().get(1).transform().m20(), EPSILON);
        assertEquals(1, document.clipPaths().size());
        assertTrue(document.problems().isEmpty(), document.problems().toString());
    }

    @Test
    void aClipPathOfAClipPathIsReported() {
        SVGDocument document = read("<clipPath id='inner'><rect width='5' height='5'/></clipPath>"
                + "<clipPath id='c' clip-path='url(#inner)'><rect width='10' height='10'/></clipPath>"
                + "<clipPath id='d' style='clip-path: url(#inner)'><rect width='10' height='10'/></clipPath>"
                + "<rect id='r' clip-path='url(#c)' width='20' height='20'/>"
                + "<rect id='s' clip-path='url(#d)' width='20' height='20'/>");
        assertNotNull(style(document, "r").clipPath());
        assertEquals(2, (int) document.problems().get("clip-path on a clipPath"));
    }

    @Test
    void frameUnderATransformIsKept() {
        SVGDocument document = read("<g id='g' transform='scale(2)' clip-path='url(#c)'><rect width='1' height='1'/>"
                + "</g><clipPath id='c'><rect width='100' height='100'/></clipPath>");
        assertNotNull(style(document, "g").clipPath());
    }

    @Test
    void useAndUnitsInsideAClipPath() {
        SVGDocument document = read("<defs><rect id='shape' width='1' height='1' transform='scale(3)'/></defs>"
                + "<clipPath id='c' clipPathUnits='objectBoundingBox' transform='translate(1 1)'>"
                + "<use href='#shape' x='0.5'/><g/><circle r='1' display='none'/>"
                + "<rect width='1' height='1' clip-path='url(#c)'/></clipPath>"
                + "<rect id='r' clip-path='url(#c)' width='1' height='1'/>");
        SVGClipPath clipPath = style(document, "r").clipPath();
        assertEquals(ESVGUnits.OBJECT_BOUNDING_BOX, clipPath.units());
        assertEquals(1, clipPath.transform().m20(), EPSILON);
        assertEquals(2, clipPath.shapes().size());
        SVGShape used = clipPath.shapes().get(0);
        // translate(x) of the <use>, then the transform of the shape
        assertEquals(0.5f, used.transform().m20(), EPSILON);
        assertEquals(3, used.transform().m00(), EPSILON);
        assertEquals(1, (int) document.problems().get("<g> inside a clipPath"));
        assertEquals(1, (int) document.problems().get("clip-path inside a clipPath"));
    }

    @Test
    void unknownClipPath() {
        SVGDocument document = read("<rect id='r' clip-path='url(#nothing)' width='1' height='1'/>"
                + "<rect id='s' clip-path='circle(5px)' width='1' height='1'/>");
        assertNull(style(document, "r").clipPath());
        assertEquals(1, (int) document.problems().get("clip-path of an unknown or unsupported id"));
        assertEquals(1, (int) document.problems().get("clip-path shape"));
    }
}
