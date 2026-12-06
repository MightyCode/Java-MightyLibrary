package io.github.mightycode.mightylib.resources.svg;

import org.junit.jupiter.api.Test;

import static io.github.mightycode.mightylib.resources.svg.SVGStyleCascadeTest.read;
import static io.github.mightycode.mightylib.resources.svg.SVGStyleCascadeTest.style;
import static org.junit.jupiter.api.Assertions.*;

// Linear and radial gradients: defaults, units, href chains, stops, paints made of them
class SVGGradientsTest {
    private static final float EPSILON = 1e-4f;

    @Test
    void linearDefaults() {
        SVGDocument document = read("<linearGradient id='g'><stop offset='0' stop-color='red'/>"
                + "<stop offset='100%' stop-color='blue' stop-opacity='0.5'/></linearGradient>"
                + "<rect id='r' fill='url(#g)' width='1' height='1'/>");
        SVGGradient gradient = document.gradient("g");
        assertEquals(ESVGGradientType.LINEAR, gradient.type());
        assertEquals(ESVGUnits.OBJECT_BOUNDING_BOX, gradient.units());
        assertEquals(ESVGSpread.PAD, gradient.spread());
        assertEquals(0, gradient.x1(), EPSILON);
        assertEquals(1, gradient.x2(), EPSILON);
        assertEquals(0, gradient.y2(), EPSILON);
        assertEquals(2, gradient.stopCount());
        assertEquals(0xFF0000FF, gradient.stopColor(0));
        assertEquals(1, gradient.stopOffset(1), EPSILON);
        assertEquals(0.5f, gradient.stopOpacity(1), EPSILON);
        SVGPaint fill = style(document, "r").fill();
        assertEquals(ESVGPaintType.GRADIENT, fill.type());
        assertSame(gradient, fill.gradient());
        assertEquals(ESVGPaintType.NONE, fill.fallback().type());
        assertTrue(document.problems().isEmpty(), document.problems().toString());
    }

    @Test
    void userSpaceAndTransform() {
        SVGDocument document = read("<linearGradient id='g' gradientUnits='userSpaceOnUse' x1='10' y1='50%'"
                + " x2='1in' gradientTransform='rotate(90)' spreadMethod='reflect'>"
                + "<stop offset='0'/><stop offset='1'/></linearGradient>");
        SVGGradient gradient = document.gradient("g");
        assertEquals(ESVGUnits.USER_SPACE_ON_USE, gradient.units());
        assertEquals(10, gradient.x1(), EPSILON);
        assertEquals(50, gradient.y1(), EPSILON);
        assertEquals(96, gradient.x2(), EPSILON);
        assertEquals(ESVGSpread.REFLECT, gradient.spread());
        assertEquals(1, gradient.transform().m01(), EPSILON);
    }

    @Test
    void radialFocusDefaultsToTheCenter() {
        SVGDocument document = read("<radialGradient id='a' cx='0.25' r='40%'><stop offset='0'/><stop offset='1'/>"
                + "</radialGradient><radialGradient id='b' fx='0.1' fr='5%'><stop offset='0'/><stop offset='1'/>"
                + "</radialGradient>");
        SVGGradient a = document.gradient("a");
        assertEquals(ESVGGradientType.RADIAL, a.type());
        assertEquals(0.25f, a.cx(), EPSILON);
        assertEquals(0.5f, a.cy(), EPSILON);
        assertEquals(0.4f, a.r(), EPSILON);
        assertEquals(0.25f, a.fx(), EPSILON);
        assertEquals(0.5f, a.fy(), EPSILON);
        assertEquals(0, a.fr(), EPSILON);
        SVGGradient b = document.gradient("b");
        assertEquals(0.1f, b.fx(), EPSILON);
        assertEquals(0.05f, b.fr(), EPSILON);
    }

    @Test
    void hrefChainInheritsAttributesAndStops() {
        SVGDocument document = read("<linearGradient id='base' gradientUnits='userSpaceOnUse' x2='30'>"
                + "<stop offset='0' stop-color='red'/><stop offset='1' stop-color='blue'/></linearGradient>"
                + "<linearGradient id='middle' href='#base' x1='5'/>"
                + "<linearGradient id='top' xlink:href='#middle' x2='40' xmlns:xlink='http://www.w3.org/1999/xlink'/>"
                + "<radialGradient id='radial' href='#base' r='7'/>");
        SVGGradient top = document.gradient("top");
        assertEquals(ESVGUnits.USER_SPACE_ON_USE, top.units());
        assertEquals(5, top.x1(), EPSILON);
        assertEquals(40, top.x2(), EPSILON);
        assertEquals(2, top.stopCount());
        assertEquals(0x0000FFFF, top.stopColor(1));
        SVGGradient radial = document.gradient("radial");
        assertEquals(ESVGGradientType.RADIAL, radial.type());
        assertEquals(7, radial.r(), EPSILON);
        assertEquals(2, radial.stopCount());
        // Every gradient with an id, in the order of the file
        assertEquals(4, document.gradients().size());
        assertSame(document.gradient("base"), document.gradients().get(0));
    }

    @Test
    void hrefCycleIsReported() {
        SVGDocument document = read("<linearGradient id='a' href='#b'/><linearGradient id='b' href='#a'/>");
        assertNotNull(document.gradient("a"));
        assertEquals(2, (int) document.problems().get("gradient href cycle"));
    }

    @Test
    void stopsSortedAndStyled() {
        SVGDocument document = read("<style>.s { stop-color: green }</style>"
                + "<linearGradient id='g' color='blue'><stop offset='0.5'/><stop offset='0.2' class='s'/>"
                + "<stop offset='150%' style='stop-color: currentColor; stop-opacity: 0.25'/>"
                + "<stop offset='x' stop-color='rgba(255, 0, 0, 0.5)'/></linearGradient>");
        SVGGradient gradient = document.gradient("g");
        assertEquals(0.5f, gradient.stopOffset(0), EPSILON);
        assertEquals(0.5f, gradient.stopOffset(1), EPSILON);
        assertEquals(0x008000FF, gradient.stopColor(1));
        assertEquals(1, gradient.stopOffset(2), EPSILON);
        // currentColor of a stop: the color of the stop where it is written
        assertEquals(0x0000FFFF, gradient.stopColor(2));
        assertEquals(0.25f, gradient.stopOpacity(2), EPSILON);
        // An invalid offset counts as 0, then at least the previous one
        assertEquals(1, gradient.stopOffset(3), EPSILON);
        assertEquals(0xFF000080, gradient.stopColor(3));
        assertEquals(1, (int) document.problems().get("invalid value of offset"));
    }

    @Test
    void stopsInheritTheStopColorOfTheirGradient() {
        SVGDocument document = read("<linearGradient id='g' stop-color='red' stop-opacity='0.5'>"
                + "<stop offset='0' stop-color='inherit' stop-opacity='inherit'/>"
                + "<stop offset='1' style='stop-color: inherit'/></linearGradient>"
                + "<linearGradient id='h' color='lime' stop-color='currentColor'>"
                + "<stop offset='0' stop-color='inherit'/><stop offset='1'/></linearGradient>");
        SVGGradient gradient = document.gradient("g");
        assertEquals(0xFF0000FF, gradient.stopColor(0));
        assertEquals(0.5f, gradient.stopOpacity(0), EPSILON);
        assertEquals(0xFF0000FF, gradient.stopColor(1));
        // Not inherited without the keyword
        assertEquals(1, gradient.stopOpacity(1), EPSILON);
        // currentColor of the gradient: its own color
        SVGGradient other = document.gradient("h");
        assertEquals(0x00FF00FF, other.stopColor(0));
        assertEquals(0x000000FF, other.stopColor(1));
    }

    @Test
    void paintsOfFewStopsAndFallbacks() {
        SVGDocument document = read("<linearGradient id='none'/>"
                + "<linearGradient id='one'><stop stop-color='red' stop-opacity='0.5'/></linearGradient>"
                + "<rect id='a' fill='url(#none)' width='1' height='1'/>"
                + "<rect id='b' fill='url(#one)' width='1' height='1'/>"
                + "<rect id='c' fill='url(#missing) green' width='1' height='1'/>"
                + "<rect id='d' fill='url(#missing)' width='1' height='1'/>"
                + "<rect id='e' style='fill: url(\"#one\")' width='1' height='1'/>");
        assertEquals(ESVGPaintType.NONE, style(document, "a").fill().type());
        SVGPaint one = style(document, "b").fill();
        assertEquals(ESVGPaintType.COLOR, one.type());
        assertEquals(0xFF000080, one.rgba());
        assertEquals(0x008000FF, style(document, "c").fill().rgba());
        assertEquals(ESVGPaintType.NONE, style(document, "d").fill().type());
        assertEquals(ESVGPaintType.COLOR, style(document, "e").fill().type());
        assertEquals(2, (int) document.problems().get("paint of an unknown or unsupported id"));
    }

    @Test
    void fallbackKeptWithTheGradient() {
        SVGDocument document = read("<linearGradient id='g'><stop offset='0'/><stop offset='1'/></linearGradient>"
                + "<rect id='r' stroke='url(#g) currentColor' width='1' height='1'/>");
        SVGPaint stroke = style(document, "r").stroke();
        assertEquals(ESVGPaintType.GRADIENT, stroke.type());
        assertEquals(ESVGPaintType.CURRENT_COLOR, stroke.fallback().type());
    }
}
