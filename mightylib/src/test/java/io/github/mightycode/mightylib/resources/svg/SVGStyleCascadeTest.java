package io.github.mightycode.mightylib.resources.svg;

import io.github.mightycode.mightylib.graphics.path.EFillRule;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EStrokeCap;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EStrokeJoin;
import io.github.mightycode.mightylib.resources.ResourceException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// Computed styles: presentation attributes < <style> rules < style attribute, specificity, !important, inheritance
class SVGStyleCascadeTest {
    private static final float EPSILON = 1e-4f;
    private static final int RED = 0xFF0000FF;
    private static final int GREEN = 0x008000FF;
    private static final int BLUE = 0x0000FFFF;

    static SVGDocument read(String body) {
        return readFile("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 100 100\">" + body + "</svg>");
    }

    static SVGDocument readFile(String content) {
        try {
            return SVGReader.read(content);
        } catch (ResourceException e) {
            throw new AssertionError(e);
        }
    }

    static SVGStyle style(SVGDocument document, String id) {
        SVGNode node = document.find(id);
        assertNotNull(node, id);
        return node.style();
    }

    private static int fill(SVGDocument document, String id) {
        SVGPaint fill = style(document, id).fill();
        assertEquals(ESVGPaintType.COLOR, fill.type(), id);
        return fill.rgba();
    }

    @Test
    void attributeThenSheetThenInline() {
        SVGDocument document = read("<style>rect { fill: green }</style>"
                + "<rect id='a' fill='red' width='1' height='1'/>"
                + "<rect id='b' fill='red' style='fill: blue' width='1' height='1'/>"
                + "<circle id='c' fill='red' r='1'/>");
        assertEquals(GREEN, fill(document, "a"));
        assertEquals(BLUE, fill(document, "b"));
        assertEquals(RED, fill(document, "c"));
        assertTrue(document.problems().isEmpty(), document.problems().toString());
    }

    @Test
    void specificityThenOrder() {
        SVGDocument document = read("<style>#a { fill: red } .c { fill: green } rect { fill: blue }"
                + " .d { fill: red } .d { fill: green } rect.c.d { fill: blue }</style>"
                + "<rect id='a' class='c' width='1' height='1'/>"
                + "<rect id='b' class='c' width='1' height='1'/>"
                + "<rect id='e' class='d' width='1' height='1'/>"
                + "<rect id='f' class='c d' width='1' height='1'/>"
                + "<circle id='g' class='d c' r='1'/>");
        assertEquals(RED, fill(document, "a"));
        assertEquals(GREEN, fill(document, "b"));
        assertEquals(GREEN, fill(document, "e"));
        assertEquals(BLUE, fill(document, "f"));
        assertEquals(GREEN, fill(document, "g"));
    }

    @Test
    void importantDeclarations() {
        SVGDocument document = read("<style>rect { fill: green !important } #b { fill: red !important }"
                + " circle { fill: green ! IMPORTANT }</style>"
                + "<rect id='a' style='fill: blue' width='1' height='1'/>"
                + "<rect id='b' style='fill: blue' width='1' height='1'/>"
                + "<circle id='c' style='fill: blue !important' r='1'/>");
        assertEquals(GREEN, fill(document, "a"));
        assertEquals(RED, fill(document, "b"));
        assertEquals(BLUE, fill(document, "c"));
    }

    @Test
    void selectorListsAndUniversal() {
        SVGDocument document = read("<style>* { stroke: red } .x, #y { fill: blue }</style>"
                + "<rect id='a' class='x' width='1' height='1'/><rect id='y' width='1' height='1'/>");
        assertEquals(BLUE, fill(document, "a"));
        assertEquals(BLUE, fill(document, "y"));
        assertEquals(RED, style(document, "a").stroke().rgba());
    }

    @Test
    void unsupportedSelectorsAreReportedAndDropped() {
        SVGDocument document = read("<style>g rect { fill: red } rect:hover { fill: red } [id] { fill: red }"
                + " @media screen { rect { fill: red } } .ok, g > rect { fill: blue }</style>"
                + "<g><rect id='a' class='ok' width='1' height='1'/></g>");
        assertEquals(BLUE, fill(document, "a"));
        assertEquals(2, (int) document.problems().get("CSS selector with a combinator"));
        assertEquals(1, (int) document.problems().get("CSS pseudo-class"));
        assertEquals(1, (int) document.problems().get("CSS attribute selector"));
        assertEquals(1, (int) document.problems().get("CSS @media"));
    }

    @Test
    void inheritance() {
        SVGDocument document = read("<g id='g' fill='red' stroke='blue' stroke-width='3' opacity='0.5'"
                + " stroke-linejoin='round' stroke-linecap='square' fill-rule='evenodd' visibility='hidden'>"
                + "<rect id='a' width='1' height='1'/>"
                + "<rect id='b' opacity='inherit' visibility='visible' width='1' height='1'/></g>");
        SVGStyle a = style(document, "a");
        assertEquals(RED, a.fill().rgba());
        assertEquals(BLUE, a.stroke().rgba());
        assertEquals(3, a.strokeWidth(), EPSILON);
        assertEquals(EStrokeJoin.ROUND, a.strokeLineJoin());
        assertEquals(EStrokeCap.SQUARE, a.strokeLineCap());
        assertEquals(EFillRule.EVEN_ODD, a.fillRule());
        assertFalse(a.visible());
        // Opacity is not inherited, but the keyword takes it
        assertEquals(1, a.opacity(), EPSILON);
        assertEquals(0.5f, style(document, "g").opacity(), EPSILON);
        assertEquals(0.5f, style(document, "b").opacity(), EPSILON);
        assertTrue(style(document, "b").visible());
    }

    @Test
    void currentColorStaysDynamic() {
        SVGDocument document = read("<g color='green'><rect id='a' fill='currentColor' width='1' height='1'/>"
                + "<rect id='b' color='currentColor' stroke='currentColor' width='1' height='1'/></g>"
                + "<rect id='c' fill='currentColor' width='1' height='1'/>");
        SVGStyle a = style(document, "a");
        assertEquals(ESVGPaintType.CURRENT_COLOR, a.fill().type());
        assertEquals(GREEN, a.color());
        assertEquals(GREEN, style(document, "b").color());
        assertEquals(ESVGPaintType.CURRENT_COLOR, style(document, "b").stroke().type());
        assertEquals(0x000000FF, style(document, "c").color());
    }

    @Test
    void invalidValueKeepsTheLowerDeclaration() {
        SVGDocument document = read("<rect id='a' fill='red' style='fill: nonsense; stroke-width: -2' "
                + "stroke-width='4' width='1' height='1'/><rect id='b' opacity='x' width='1' height='1'/>");
        assertEquals(RED, fill(document, "a"));
        assertEquals(4, style(document, "a").strokeWidth(), EPSILON);
        assertEquals(1, style(document, "b").opacity(), EPSILON);
        assertEquals(1, (int) document.problems().get("invalid value of fill"));
        assertEquals(1, (int) document.problems().get("invalid value of stroke-width"));
        assertEquals(1, (int) document.problems().get("invalid value of opacity"));
    }

    @Test
    void displayNoneKeepsTheNode() {
        SVGDocument document = read("<g id='g' display='none'><rect id='a' width='1' height='1'/></g>");
        assertFalse(document.find("g").displayed());
        assertNotNull(document.find("a"));
        assertTrue(document.find("a").displayed());
    }

    @Test
    void lengthsOfTheStyle() {
        SVGDocument document = read("<g font-size='20'><rect id='a' stroke-width='0.5em' width='1' height='1'"
                + " stroke-dasharray='1, 2 3' stroke-dashoffset='1em' stroke-miterlimit='8'/></g>"
                + "<rect id='b' style='stroke-width: 10%; stroke-dasharray: 0 0; opacity: 50%' width='1' height='1'/>"
                + "<g font-size='200%'><rect id='c' stroke-width='1em' width='1' height='1'/></g>");
        SVGStyle a = style(document, "a");
        assertEquals(10, a.strokeWidth(), EPSILON);
        assertArrayEquals(new float[]{1, 2, 3, 1, 2, 3}, a.dashArray(), EPSILON);
        assertEquals(20, a.strokeDashOffset(), EPSILON);
        assertEquals(8, a.strokeMiterLimit(), EPSILON);
        SVGStyle b = style(document, "b");
        // Percentage of the normalized diagonal of the viewBox (100 x 100)
        assertEquals(10, b.strokeWidth(), EPSILON);
        assertFalse(b.dashed());
        assertEquals(0.5f, b.opacity(), EPSILON);
        assertEquals(32, style(document, "c").strokeWidth(), EPSILON);
    }

    @Test
    void paintOrderAndVectorEffect() {
        SVGDocument document = read("<rect id='a' paint-order='stroke' vector-effect='non-scaling-stroke'"
                + " width='1' height='1'/><rect id='b' paint-order='markers fill' width='1' height='1'/>"
                + "<rect id='c' paint-order='markers stroke fill' width='1' height='1'/>");
        assertTrue(style(document, "a").strokeBeforeFill());
        assertTrue(style(document, "a").nonScalingStroke());
        assertFalse(style(document, "b").strokeBeforeFill());
        assertTrue(style(document, "c").strokeBeforeFill());
    }

    @Test
    void transformsAndParents() {
        SVGDocument document = read("<g id='g' transform='translate(10 20)'><rect id='a' transform='scale(2)'"
                + " width='1' height='1'/></g>");
        SVGNode a = document.find("a");
        assertEquals(2, a.transform().m00(), EPSILON);
        assertSame(document.find("g"), a.parent());
        assertSame(document.root(), a.parent().parent());
        assertNull(document.root().parent());
        assertEquals(10, document.find("g").transform().m20(), EPSILON);
        assertEquals("rect", a.element());
        assertEquals("svg", document.root().element());
    }

    @Test
    void inheritedPropertiesKnowWhereTheyAreDeclared() {
        SVGDocument document = read("<style>.c { stroke: red }</style><g id='g' fill='red' visibility='hidden'>"
                + "<rect id='a' width='1' height='1'/>"
                + "<rect id='b' fill='blue' style='fill-opacity: 0.5' class='c' width='1' height='1'/>"
                + "<rect id='c' fill='inherit' visibility='initial' width='1' height='1'/>"
                + "<rect id='d' fill='nonsense' stroke-dashoffset='2' width='1' height='1'/></g>");
        SVGStyle a = style(document, "a");
        assertFalse(a.declares(ESVGAnimatedAttribute.FILL));
        assertFalse(a.declares(ESVGAnimatedAttribute.VISIBILITY));
        assertTrue(style(document, "g").declares(ESVGAnimatedAttribute.FILL));
        SVGStyle b = style(document, "b");
        assertTrue(b.declares(ESVGAnimatedAttribute.FILL));
        assertTrue(b.declares(ESVGAnimatedAttribute.FILL_OPACITY));
        assertTrue(b.declares(ESVGAnimatedAttribute.STROKE));
        assertFalse(b.declares(ESVGAnimatedAttribute.STROKE_OPACITY));
        SVGStyle c = style(document, "c");
        // inherit takes the parent, initial is a value of its own
        assertFalse(c.declares(ESVGAnimatedAttribute.FILL));
        assertTrue(c.declares(ESVGAnimatedAttribute.VISIBILITY));
        SVGStyle d = style(document, "d");
        // An invalid value is no declaration
        assertFalse(d.declares(ESVGAnimatedAttribute.FILL));
        assertTrue(d.declares(ESVGAnimatedAttribute.STROKE_DASHOFFSET));
        // Not inherited: always the node's own
        assertTrue(a.declares(ESVGAnimatedAttribute.OPACITY));
        assertTrue(a.declares(ESVGAnimatedAttribute.DISPLAY));
    }
}
