package io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal;

import io.github.mightycode.mightylib.resources.svg.SVGDocument;
import io.github.mightycode.mightylib.resources.svg.SVGGradient;
import io.github.mightycode.mightylib.resources.svg.SVGTestAccess;
import org.junit.jupiter.api.Test;

import static io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGradientMath.PARAM_FLOATS;
import static io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGradientMath.RAMP_BYTES;
import static io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGradientMath.RAMP_TEXELS;
import static io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGradientMath.TYPE_LAST_STOP;
import static org.junit.jupiter.api.Assertions.*;

class SVGGradientMathTest {
    private static final float EPSILON = 1e-4f;

    private static SVGGradient gradient(String definition) {
        return SVGTestAccess.readBody("<defs>" + definition + "</defs>").gradient("g");
    }

    private static byte[] ramp(SVGGradient gradient) {
        byte[] ramp = new byte[RAMP_BYTES];
        SVGGradientMath.Ramp(gradient, ramp, 0);
        return ramp;
    }

    private static int texel(byte[] ramp, int index) {
        int at = index * 4;
        return ((ramp[at] & 0xFF) << 24) | ((ramp[at + 1] & 0xFF) << 16) | ((ramp[at + 2] & 0xFF) << 8)
                | (ramp[at + 3] & 0xFF);
    }

    // Parameters on the box 0, 0 to 100, 100
    private static float[] params(SVGGradient gradient) {
        return params(gradient, 0, 0, 100, 100);
    }

    private static float[] params(SVGGradient gradient, float minX, float minY, float maxX, float maxY) {
        float[] params = new float[PARAM_FLOATS + 3];
        assertTrue(SVGGradientMath.Params(gradient, minX, minY, maxX, maxY, params, 3));
        float[] shifted = new float[PARAM_FLOATS];
        System.arraycopy(params, 3, shifted, 0, PARAM_FLOATS);
        return shifted;
    }

    private static float t(float[] params, float x, float y) {
        return SVGGradientMath.T(params, 0, x, y);
    }

    @Test
    void rampInterpolatesTheStopsInSRGB() {
        byte[] ramp = ramp(gradient("<linearGradient id='g'><stop offset='0' stop-color='#ff0000'/>"
                + "<stop offset='1' stop-color='#0000ff'/></linearGradient>"));
        assertEquals(0xFF0000FF, texel(ramp, 0));
        assertEquals(0x0000FFFF, texel(ramp, RAMP_TEXELS - 1));
        // t = 128 / 255: the sRGB values themselves interpolated, never converted to linear
        assertEquals(0x7F0080FF, texel(ramp, 128));
    }

    @Test
    void rampFadesTowardATransparentStopWithoutGrey() {
        byte[] ramp = ramp(gradient("<linearGradient id='g'><stop offset='0' stop-color='#ff0000'/>"
                + "<stop offset='1' stop-color='#000000' stop-opacity='0'/></linearGradient>"));
        // Premultiplied interpolation: the red stays red while its alpha fades
        assertEquals(0xFF00007F, texel(ramp, 128));
        assertEquals(0xFF0000FF, texel(ramp, 0));
        assertEquals(0, texel(ramp, RAMP_TEXELS - 1) & 0xFF);
    }

    @Test
    void rampOfStopOpacityAndOfStopsAtTheSameOffset() {
        byte[] ramp = ramp(gradient("<linearGradient id='g'>"
                + "<stop offset='0.2' stop-color='#00ff00' stop-opacity='0.5'/>"
                + "<stop offset='0.5' stop-color='#00ff00' stop-opacity='0.5'/>"
                + "<stop offset='0.5' stop-color='#0000ff'/></linearGradient>"));
        // The first stop extended to 0, its opacity kept
        assertEquals(0x00FF0080, texel(ramp, 0));
        // A hard step at 0.5: the later stop wins from it on
        assertEquals(0x00FF0080, texel(ramp, 127));
        assertEquals(0x0000FFFF, texel(ramp, 128));
        assertEquals(0x0000FFFF, texel(ramp, RAMP_TEXELS - 1));
    }

    @Test
    void averageOfTheRampIsTheAverageColor() {
        String[] gradients = {
                "<linearGradient id='g'><stop offset='0' stop-color='#ff0000'/>"
                        + "<stop offset='1' stop-color='#0000ff' stop-opacity='0'/></linearGradient>",
                "<radialGradient id='g'><stop offset='0.25' stop-color='#ffffff'/>"
                        + "<stop offset='0.75' stop-color='#204060' stop-opacity='0.5'/></radialGradient>",
                "<linearGradient id='g'><stop offset='0' stop-color='#ffcc00'/>"
                        + "<stop offset='0.3' stop-color='#33aa22'/><stop offset='1' stop-color='#000080'/>"
                        + "</linearGradient>"};
        for (String definition : gradients) {
            SVGGradient gradient = gradient(definition);
            byte[] ramp = ramp(gradient);
            // The trapezoid integral of the premultiplied colors over the texels
            double[] sum = new double[4];
            for (int i = 0; i < RAMP_TEXELS; ++i) {
                double weight = i == 0 || i == RAMP_TEXELS - 1 ? 0.5 : 1;
                double alpha = (ramp[i * 4 + 3] & 0xFF) / 255.0;
                for (int c = 0; c < 3; ++c)
                    sum[c] += weight * alpha * (ramp[i * 4 + c] & 0xFF) / 255.0;
                sum[3] += weight * alpha;
            }
            int average = SVGGeometryBuilder.AverageColor(gradient);
            for (int c = 0; c < 3; ++c)
                assertEquals(((average >>> (24 - c * 8)) & 0xFF) / 255.0, sum[c] / sum[3], 2.5 / 255, definition);
            assertEquals((average & 0xFF) / 255.0, sum[3] / (RAMP_TEXELS - 1), 2.5 / 255, definition);
        }
    }

    @Test
    void linearTIsTheProjectionOnTheVector() {
        float[] params = params(gradient("<linearGradient id='g' gradientUnits='userSpaceOnUse' x1='10' y1='5' "
                + "x2='30' y2='5'><stop offset='0'/><stop offset='1'/></linearGradient>"));
        assertEquals(0f, t(params, 10, 50), EPSILON);
        assertEquals(0.5f, t(params, 20, -7), EPSILON);
        assertEquals(1f, t(params, 30, 5), EPSILON);
        assertEquals(1.5f, t(params, 40, 5), EPSILON);
        assertEquals(-0.5f, t(params, 0, 5), EPSILON);

        float[] diagonal = params(gradient("<linearGradient id='g' gradientUnits='userSpaceOnUse' x1='0' y1='0' "
                + "x2='10' y2='10'><stop offset='0'/><stop offset='1'/></linearGradient>"));
        assertEquals(0.5f, t(diagonal, 10, 0), EPSILON);
        assertEquals(0.5f, t(diagonal, 5, 5), EPSILON);
    }

    @Test
    void radialWithItsFocalPointAtTheCenter() {
        float[] params = params(gradient("<radialGradient id='g' gradientUnits='userSpaceOnUse' cx='50' cy='50' "
                + "r='10'><stop offset='0'/><stop offset='1'/></radialGradient>"));
        assertEquals(0f, t(params, 50, 50), EPSILON);
        assertEquals(0.5f, t(params, 55, 50), EPSILON);
        assertEquals(1f, t(params, 50, 40), EPSILON);
        assertEquals(2f, t(params, 50 + 12, 50 + 16), EPSILON);
    }

    @Test
    void radialWithAFocalRadius() {
        float[] params = params(gradient("<radialGradient id='g' gradientUnits='userSpaceOnUse' cx='0' cy='0' "
                + "r='10' fr='2'><stop offset='0'/><stop offset='1'/></radialGradient>"));
        assertEquals(0f, t(params, 2, 0), EPSILON);
        assertEquals(0.5f, t(params, 0, 6), EPSILON);
        assertEquals(1f, t(params, -10, 0), EPSILON);
        // Inside the focal circle: the circles of negative t, while their radius stays positive
        assertEquals(-0.125f, t(params, 1, 0), EPSILON);
    }

    @Test
    void radialWithAFocalPointOffTheCenter() {
        float[] params = params(gradient("<radialGradient id='g' gradientUnits='userSpaceOnUse' cx='0' cy='0' "
                + "r='10' fx='5' fy='0'><stop offset='0'/><stop offset='1'/></radialGradient>"));
        assertEquals(0f, t(params, 5, 0), EPSILON);
        assertEquals(1f, t(params, 10, 0), EPSILON);
        assertEquals(1f, t(params, -10, 0), EPSILON);
        assertEquals(1f, t(params, 0, 10), EPSILON);
        // Halfway between the focus and the end circle, on both sides
        assertEquals(0.5f, t(params, 7.5f, 0), EPSILON);
        assertEquals(0.5f, t(params, -2.5f, 0), EPSILON);
    }

    @Test
    void radialWithAFocalPointOutsideTheCircleIsACone() {
        float[] params = params(gradient("<radialGradient id='g' gradientUnits='userSpaceOnUse' cx='0' cy='0' "
                + "r='2' fx='10' fy='0'><stop offset='0'/><stop offset='1'/></radialGradient>"));
        // The largest t whose circle goes through the point: past the end circle
        assertEquals(1.25f, t(params, 0, 0), EPSILON);
        assertEquals(1f, t(params, 2, 0), EPSILON);
        // Behind the focus and beside the cone: nothing painted
        assertTrue(Float.isNaN(t(params, 20, 0)));
        assertTrue(Float.isNaN(t(params, 5, 8)));
        assertTrue(Float.isNaN(SVGGradientMath.RampPosition(params, 0, 20, 0)));
    }

    @Test
    void spreadMethods() {
        assertEquals(1f, SVGGradientMath.Spread(1.25f, 0), EPSILON);
        assertEquals(0.75f, SVGGradientMath.Spread(1.25f, 1), EPSILON);
        assertEquals(0.25f, SVGGradientMath.Spread(1.25f, 2), EPSILON);
        assertEquals(0f, SVGGradientMath.Spread(-0.25f, 0), EPSILON);
        assertEquals(0.25f, SVGGradientMath.Spread(-0.25f, 1), EPSILON);
        assertEquals(0.75f, SVGGradientMath.Spread(-0.25f, 2), EPSILON);
        assertEquals(0.5f, SVGGradientMath.Spread(2.5f, 1), EPSILON);
        assertEquals(0.5f, SVGGradientMath.Spread(-1.5f, 1), EPSILON);

        float[] reflect = params(gradient("<linearGradient id='g' gradientUnits='userSpaceOnUse' x1='0' x2='10' "
                + "spreadMethod='reflect'><stop offset='0'/><stop offset='1'/></linearGradient>"));
        assertEquals(0.75f, SVGGradientMath.RampPosition(reflect, 0, 12.5f, 0), EPSILON);
        float[] repeat = params(gradient("<linearGradient id='g' gradientUnits='userSpaceOnUse' x1='0' x2='10' "
                + "spreadMethod='repeat'><stop offset='0'/><stop offset='1'/></linearGradient>"));
        assertEquals(0.25f, SVGGradientMath.RampPosition(repeat, 0, 12.5f, 0), EPSILON);
    }

    @Test
    void objectBoundingBoxWithAGradientTransform() {
        SVGGradient plain = gradient("<linearGradient id='g'><stop offset='0'/><stop offset='1'/></linearGradient>");
        // A box of 20 by 40: x1 = 0 at its left side, x2 = 100% at its right side
        float[] params = params(plain, 10, 20, 30, 60);
        assertEquals(0f, t(params, 10, 50), EPSILON);
        assertEquals(0.5f, t(params, 20, 30), EPSILON);
        assertEquals(1f, t(params, 30, 21), EPSILON);

        // Turned by 90 degrees in the units of the box: along its height
        float[] turned = params(gradient("<linearGradient id='g' gradientTransform='rotate(90)'>"
                + "<stop offset='0'/><stop offset='1'/></linearGradient>"), 10, 20, 30, 60);
        assertEquals(0f, t(turned, 20, 20), EPSILON);
        assertEquals(0.5f, t(turned, 13, 40), EPSILON);
        assertEquals(1f, t(turned, 20, 60), EPSILON);

        // A radial one stretched with its box: an ellipse
        float[] ellipse = params(gradient("<radialGradient id='g'><stop offset='0'/><stop offset='1'/>"
                + "</radialGradient>"), 0, 0, 20, 40);
        assertEquals(1f, t(ellipse, 20, 20), EPSILON);
        assertEquals(1f, t(ellipse, 10, 0), EPSILON);
        assertEquals(0.5f, t(ellipse, 10, 30), EPSILON);
    }

    @Test
    void userSpaceWithAnAnisotropicGradientTransform() {
        float[] params = params(gradient("<radialGradient id='g' gradientUnits='userSpaceOnUse' cx='0' cy='0' r='1' "
                + "gradientTransform='translate(50 50) scale(10 20)'><stop offset='0'/><stop offset='1'/>"
                + "</radialGradient>"));
        assertEquals(0f, t(params, 50, 50), EPSILON);
        assertEquals(1f, t(params, 60, 50), EPSILON);
        assertEquals(1f, t(params, 50, 70), EPSILON);
        assertEquals(0.5f, t(params, 50, 40), EPSILON);
    }

    @Test
    void degenerateGradientsPaintTheirLastStop() {
        String stops = "<stop offset='0' stop-color='#ff0000'/><stop offset='1' stop-color='#0000ff'/>";
        String[] definitions = {
                "<linearGradient id='g' gradientUnits='userSpaceOnUse' x1='5' y1='5' x2='5' y2='5'>" + stops
                        + "</linearGradient>",
                "<radialGradient id='g' r='0'>" + stops + "</radialGradient>",
                "<linearGradient id='g' gradientTransform='scale(0)'>" + stops + "</linearGradient>"};
        for (String definition : definitions) {
            SVGGradient gradient = gradient(definition);
            float[] params = params(gradient);
            assertEquals(TYPE_LAST_STOP, params[6], definition);
            assertEquals(1f, SVGGradientMath.RampPosition(params, 0, 17, -3), definition);
            float[] color = new float[4];
            SVGGradientMath.SampleRamp(ramp(gradient), 0, 1f, color);
            assertArrayEquals(new float[]{0, 0, 1, 1}, color, EPSILON, definition);
        }
    }

    @Test
    void boundingBoxOfNoSizeIgnoresTheObjectBoundingBoxPaintOnly() {
        SVGGradient box = gradient("<linearGradient id='g'><stop offset='0'/><stop offset='1'/></linearGradient>");
        float[] params = new float[PARAM_FLOATS];
        assertFalse(SVGGradientMath.Params(box, 0, 0, 10, 0, params, 0));
        assertFalse(SVGGradientMath.Params(box, 5, 0, 5, 10, params, 0));
        SVGGradient user = gradient("<linearGradient id='g' gradientUnits='userSpaceOnUse' x2='10'>"
                + "<stop offset='0'/><stop offset='1'/></linearGradient>");
        assertTrue(SVGGradientMath.Params(user, 0, 0, 10, 0, params, 0));
    }

    @Test
    void sampleRampFiltersBetweenTexels() {
        byte[] ramp = ramp(gradient("<linearGradient id='g'><stop offset='0' stop-color='#000000'/>"
                + "<stop offset='1' stop-color='#ffffff'/></linearGradient>"));
        float[] color = new float[4];
        SVGGradientMath.SampleRamp(ramp, 0, 0.5f, color);
        assertEquals(0.5f, color[0], 1f / 255);
        assertEquals(1f, color[3], EPSILON);
        SVGGradientMath.SampleRamp(ramp, 0, 0f, color);
        assertEquals(0f, color[1], EPSILON);
        SVGGradientMath.SampleRamp(ramp, 0, 1f, color);
        assertEquals(1f, color[2], EPSILON);
    }

    // The pose of an animated gradient at a time gives the ramp and the parameters of the gradient written with the
    // values of that time (a color rounded to a byte in the file: one step of a channel at most)
    @Test
    void anAnimatedPoseIsTheGradientWrittenWithItsValues() {
        for (String kind : new String[]{"linear", "radial"}) {
            boolean linear = kind.equals("linear");
            String animatedLengths = linear ? "x2='1'" : "cx='0.5' cy='0.5' r='0.5' fx='0.2'";
            String writtenLengths = linear ? "x2='0.75'" : "cx='0.5' cy='0.5' r='0.375' fx='0.3'";
            String lengthAnimations = linear ? "<animate attributeName='x2' to='0.5' dur='2s'/>"
                    : "<animate attributeName='r' to='0.25' dur='2s'/><animate attributeName='fx' by='0.2' dur='2s'/>";
            SVGDocument document = SVGTestAccess.readBody("<defs><" + kind + "Gradient id='g' " + animatedLengths + ">"
                    + "<stop offset='0' stop-color='#ff0000'>"
                    + "<animate attributeName='stop-color' to='#0000ff' dur='2s'/></stop>"
                    + "<stop offset='1' stop-color='#00ff00'>"
                    + "<animate attributeName='stop-opacity' to='0' dur='2s'/>"
                    + "<animate attributeName='offset' to='0.5' dur='2s'/></stop>" + lengthAnimations
                    + "<animateTransform attributeName='gradientTransform' type='rotate' from='0 0.5 0.5'"
                    + " to='90 0.5 0.5' dur='2s'/></" + kind + "Gradient></defs>");
            assertEquals("", document.problemSummary());
            SVGGradient written = gradient("<" + kind + "Gradient id='g' " + writtenLengths
                    + " gradientTransform='rotate(45 0.5 0.5)'><stop offset='0' stop-color='#800080'/>"
                    + "<stop offset='0.75' stop-color='#00ff00' stop-opacity='0.5'/></" + kind + "Gradient>");
            SVGTimeline timeline = SVGTimeline.of(document);
            SVGTimelineState play = timeline.newState();
            play.seek(1);
            play.evaluate(1);
            SVGGradient animated = document.gradient("g");
            int at = timeline.gradientPoseStart(timeline.gradientSlotOf(animated));

            byte[] ramp = new byte[RAMP_BYTES];
            SVGGradientMath.Ramp(animated.stopCount(), play.gradientPose(), at, ramp, 0);
            byte[] expectedRamp = ramp(written);
            for (int i = 0; i < RAMP_BYTES; ++i)
                assertEquals(expectedRamp[i] & 0xFF, ramp[i] & 0xFF, 1, kind + ": byte " + i + " of the ramp");

            float[] params = new float[PARAM_FLOATS];
            assertTrue(SVGGradientMath.Params(animated, play.gradientPose(), at, 10, 20, 110, 70, params, 0,
                    new SVGGradientMath.Scratch()));
            assertArrayEquals(params(written, 10, 20, 110, 70), params, 1e-5f, kind);
        }
    }
}
