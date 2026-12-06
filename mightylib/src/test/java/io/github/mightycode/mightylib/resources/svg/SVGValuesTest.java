package io.github.mightycode.mightylib.resources.svg;

import org.joml.Matrix3x2f;
import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// Numbers, lengths, colors and transformations of SVG attributes; an invalid value is reported as such, never thrown
class SVGValuesTest {
    private static final float EPSILON = 1e-4f;

    @Test
    void numbersFollowTheCompactGrammar() {
        assertArrayEquals(new float[]{1.5f, 0.5f}, SVGValues.numberList("1.5.5"), EPSILON);
        assertArrayEquals(new float[]{-1, -2}, SVGValues.numberList("-1-2"), EPSILON);
        assertArrayEquals(new float[]{1, 2, 3}, SVGValues.numberList(" 1,2 3 "), EPSILON);
        assertArrayEquals(new float[]{1, 0.5f}, SVGValues.numberList("1..5"), EPSILON);
        assertArrayEquals(new float[0], SVGValues.numberList("  "), EPSILON);
        assertEquals(100, SVGValues.number("1e2"), EPSILON);
        assertEquals(100, SVGValues.number("1E+2"), EPSILON);
        assertEquals(0.01f, SVGValues.number("1e-2"), EPSILON);
        assertEquals(5, SVGValues.number(".5e1"), EPSILON);
        assertEquals(-0.25f, SVGValues.number(" -.25 "), EPSILON);
        assertEquals(0.1f, SVGValues.number("0.1"));
        assertEquals(123456.789f, SVGValues.number("123456.789"));
        assertEquals(3.4028235e38f, SVGValues.number("3.4028235e38"));
        assertEquals(1.23456789f, SVGValues.number("1.23456789012345678901234"));
        assertEquals(12345678901234567890f, SVGValues.number("12345678901234567890"));
    }

    @Test
    void invalidNumbersAreNaNOrNull() {
        assertTrue(Float.isNaN(SVGValues.number("10e")));
        assertTrue(Float.isNaN(SVGValues.number("")));
        assertTrue(Float.isNaN(SVGValues.number(".")));
        assertTrue(Float.isNaN(SVGValues.number("1 2")));
        assertTrue(Float.isNaN(SVGValues.number(null)));
        assertNull(SVGValues.numberList("1,,2"));
        assertNull(SVGValues.numberList("1,"));
        assertNull(SVGValues.numberList("1 a"));
    }

    @Test
    void lengthsInUserUnits() {
        assertEquals(10, user("10px"), EPSILON);
        assertEquals(10, user("10"), EPSILON);
        assertEquals(96, user("1in"), EPSILON);
        assertEquals(96, user("72pt"), EPSILON);
        assertEquals(96, user("6pc"), EPSILON);
        assertEquals(96, user("25.4mm"), EPSILON);
        assertEquals(96, user("2.54cm"), EPSILON);
        assertEquals(96, user("1IN"), EPSILON);
        assertEquals(32, user("2em"), EPSILON);
        assertEquals(16, user("2ex"), EPSILON);

        SVGLength half = SVGLength.parse("50%");
        assertNotNull(half);
        assertEquals(100, half.toUser(SVGLength.AXIS_X, 200, 100, 16), EPSILON);
        assertEquals(50, half.toUser(SVGLength.AXIS_Y, 200, 100, 16), EPSILON);
        assertEquals(0.5f * (float) Math.sqrt((300 * 300 + 400 * 400) / 2.0),
                half.toUser(SVGLength.AXIS_OTHER, 300, 400, 16), EPSILON);
        assertEquals(0.5f, half.toFraction(), EPSILON);
        assertEquals(0.25f, SVGLength.parse("0.25").toFraction(), EPSILON);

        List<SVGLength> dashes = SVGValues.lengthList("5, 2px 10%");
        assertNotNull(dashes);
        assertEquals(3, dashes.size());
        assertTrue(dashes.get(2).isPercent());
    }

    @Test
    void invalidLengthsAreNull() {
        assertNull(SVGLength.parse("10 px"));
        assertNull(SVGLength.parse("10xx"));
        assertNull(SVGLength.parse("10p"));
        assertNull(SVGLength.parse("px"));
        assertNull(SVGLength.parse(""));
        assertNull(SVGValues.lengthList("1, 2,"));
    }

    private static float user(String text) {
        SVGLength length = SVGLength.parse(text);
        assertNotNull(length, text);
        return length.toUser(SVGLength.AXIS_X, 100, 100, 16);
    }

    @Test
    void colors() {
        assertEquals(0xFF0000FFL, SVGColors.parse("#f00"));
        assertEquals(0xFF000088L, SVGColors.parse("#F008"));
        assertEquals(0x00FF0080L, SVGColors.parse("#00ff0080"));
        assertEquals(0x123456FFL, SVGColors.parse(" #123456 "));
        assertEquals(0xFF0000FFL, SVGColors.parse("red"));
        assertEquals(0xFF0000FFL, SVGColors.parse("RED"));
        assertEquals(0x663399FFL, SVGColors.parse("RebeccaPurple"));
        assertEquals(0xFF0000FFL, SVGColors.parse("rgb(255,0,0)"));
        assertEquals(0xFF0000FFL, SVGColors.parse("rgb(100%, 0%, 0%)"));
        assertEquals(0xFF000080L, SVGColors.parse("rgb(255 0 0 / 50%)"));
        assertEquals(0x0000FF80L, SVGColors.parse("rgba(0, 0, 255, 0.5)"));
        assertEquals(0xFF0000FFL, SVGColors.parse("rgb(300, -5, 0)"));
        assertEquals(0x00FF00FFL, SVGColors.parse("hsl(120, 100%, 50%)"));
        assertEquals(0xFF000040L, SVGColors.parse("HSLA(0deg 100% 50% / 0.25)"));
        assertEquals(0x0000FFFFL, SVGColors.parse("hsl(-120, 100%, 50%)"));
        assertEquals(0x808080FFL, SVGColors.parse("hsl(0.5turn, 0%, 50.2%)"));
        assertEquals(0, SVGColors.parse("transparent"));
        assertEquals(SVGColors.CURRENT_COLOR, SVGColors.parse("currentColor"));
        assertEquals(SVGColors.CURRENT_COLOR, SVGColors.parse("currentcolor"));
        // The 147 names of CSS 3, rebeccapurple and transparent
        assertEquals(149, SVGColors.NAMES.size());
    }

    @Test
    void invalidColors() {
        String[] invalid = {"#ff", "#ggg", "#12345", "rgb(1,2)", "rgb(1,2,3", "rgb(1,2,3) x", "hsl(1,2,3)",
                "notacolor", "", "   ", null};
        for (String text : invalid)
            assertEquals(SVGColors.INVALID, SVGColors.parse(text), String.valueOf(text));
    }

    @Test
    void transformations() {
        assertPoint(11, 21, "translate(10,20)", 1, 1);
        assertPoint(11, 1, "translate(10)", 1, 1);
        assertPoint(2, 2, "scale(2)", 1, 1);
        assertPoint(2, 3, "scale(2 3)", 1, 1);
        assertPoint(0, 1, "rotate(90)", 1, 0);
        assertPoint(10, 20, "rotate(90, 10, 10)", 20, 10);
        // The last one applied first
        assertPoint(12, 2, "translate(10) scale(2)", 1, 1);
        assertPoint(22, 2, "scale(2) translate(10)", 1, 1);
        assertPoint(9, 12, "matrix(1 2 3 4 5 6)", 1, 1);
        assertPoint(1, 1, "skewX(45)", 0, 1);
        assertPoint(1, 1, "skewY(45)", 1, 0);
        assertPoint(3, 4, "translate(1,2),scale(2)", 1, 1);
        assertPoint(3, 4, "translate(1 2)scale(2)", 1, 1);
        assertPoint(3, 4, " translate ( 1 , 2 ) , scale( 2 ) ", 1, 1);
        assertPoint(1, 1, "", 1, 1);
    }

    @Test
    void invalidTransformations() {
        String[] invalid = {"translate()", "rotate(1,2)", "foo(1)", "translate(1", "translate(1),", "scaleX(2)",
                "matrix(1 2 3 4 5)", "translate(1 2 3)", "skewX(1 2)", "translate 1",
                "Translate(1)", "skewx(10)", "SCALE(2)", null};
        for (String text : invalid)
            assertNull(SVGValues.transform(text), String.valueOf(text));
    }

    private static void assertPoint(float x, float y, String transform, float px, float py) {
        Matrix3x2f matrix = SVGValues.transform(transform);
        assertNotNull(matrix, transform);
        Vector2f point = matrix.transformPosition(new Vector2f(px, py));
        assertEquals(x, point.x, EPSILON, transform);
        assertEquals(y, point.y, EPSILON, transform);
    }
}
