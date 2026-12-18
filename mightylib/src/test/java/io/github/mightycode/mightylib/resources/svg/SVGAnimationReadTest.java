package io.github.mightycode.mightylib.resources.svg;

import io.github.mightycode.mightylib.graphics.path.VectorPath;
import io.github.mightycode.mightylib.resources.ResourceException;
import org.junit.jupiter.api.Test;

import java.util.List;

import static io.github.mightycode.mightylib.resources.svg.SVGStyleCascadeTest.read;
import static org.junit.jupiter.api.Assertions.*;

// The animations of a file (SMIL) read into the model: elements, attributes, targets, timing, values, reports
class SVGAnimationReadTest {
    private static final float EPSILON = 1e-5f;

    private static SVGAnimation only(SVGDocument document) {
        assertEquals(1, document.animations().size(), document.problemSummary());
        return document.animations().get(0);
    }

    private static int problem(SVGDocument document, String problem) {
        Integer count = document.problems().get(problem);
        return count == null ? 0 : count;
    }

    @Test
    void animateReadsItsAttributeTargetAndTiming() {
        SVGDocument document = read("<rect id='r' width='10' height='10'><animate id='a' attributeName='opacity'"
                + " values='1;0.2;1' dur='1.5s' repeatCount='indefinite' fill='freeze'/></rect>");
        SVGAnimation animation = only(document);
        assertEquals(ESVGAnimationType.ANIMATE, animation.type());
        assertEquals("a", animation.id());
        assertEquals(ESVGAnimatedAttribute.OPACITY, animation.attribute());
        assertEquals(List.of(document.find("r")), animation.targets());
        assertEquals(List.of(animation), document.find("r").animations());
        assertEquals(0, animation.index());
        assertEquals(3, animation.valueCount());
        assertEquals(0.2f, animation.value(1, 0), EPSILON);
        assertEquals(ESVGValueMode.VALUES, animation.valueMode());
        assertEquals(ESVGCalcMode.LINEAR, animation.calcMode());
        SVGTiming timing = animation.timing();
        assertEquals(1, timing.begins().size());
        assertEquals(ESVGTimeBase.OFFSET, timing.begins().get(0).base());
        assertEquals(0, timing.begins().get(0).offset(), EPSILON);
        assertTrue(timing.ends().isEmpty());
        assertEquals(1.5f, timing.duration(), EPSILON);
        assertEquals(Float.POSITIVE_INFINITY, timing.repeatCount());
        assertTrue(Float.isNaN(timing.repeatDuration()));
        assertEquals(ESVGRestart.ALWAYS, timing.restart());
        assertTrue(timing.freeze());
        assertEquals("", document.problemSummary());
        // The pose of the file is the tree's
        assertEquals(1, document.find("r").opacity(), EPSILON);
    }

    @Test
    void eachAttributeIsReadInItsType() {
        SVGDocument document = read("<rect id='r' width='10' height='10' color='#00ff00'>"
                + "<animate attributeName='fill' values='red;#0000ff80;currentColor' dur='1s'/>"
                + "<animate attributeName='stroke' from='none' to='blue' dur='1s'/>"
                + "<animate attributeName='fill-opacity' from='0' to='50%' dur='1s'/>"
                + "<animate attributeName='stroke-opacity' to='0.5' dur='1s'/>"
                + "<animate attributeName='stroke-dashoffset' from='0' to='1in' dur='1s'/>"
                + "<set attributeName='visibility' to='hidden' begin='1s'/>"
                + "<set attributeName='display' to='none' begin='2s'/>"
                + "<animate attributeName='display' values='inline;none' dur='1s' calcMode='linear'/></rect>");
        List<SVGAnimation> animations = document.animations();
        assertEquals(8, animations.size(), document.problemSummary());
        SVGAnimation fill = animations.get(0);
        assertEquals(ESVGAnimatedAttribute.FILL, fill.attribute());
        assertEquals(1, fill.value(0, 0), EPSILON);
        assertEquals(0, fill.value(0, 1), EPSILON);
        assertEquals(128 / 255f, fill.value(1, 3), EPSILON);
        // currentColor: the color of the target
        assertEquals(1, fill.value(2, 1), EPSILON);
        SVGAnimation stroke = animations.get(1);
        assertTrue(Float.isNaN(stroke.value(0, 0)));
        // none can't be interpolated: the animation is discrete
        assertEquals(ESVGCalcMode.DISCRETE, stroke.calcMode());
        assertEquals(0.5f, animations.get(2).value(1, 0), EPSILON);
        SVGAnimation to = animations.get(3);
        assertEquals(ESVGValueMode.TO, to.valueMode());
        assertEquals(1, to.valueCount());
        assertEquals(96, animations.get(4).value(1, 0), EPSILON);
        SVGAnimation visibility = animations.get(5);
        assertEquals(ESVGAnimationType.SET, visibility.type());
        assertEquals(0, visibility.value(0, 0), EPSILON);
        assertEquals(ESVGCalcMode.DISCRETE, visibility.calcMode());
        // Without dur, a set holds its value: indefinite
        assertEquals(Float.POSITIVE_INFINITY, visibility.timing().duration());
        assertEquals(0, animations.get(6).value(0, 0), EPSILON);
        SVGAnimation display = animations.get(7);
        assertEquals(1, display.value(0, 0), EPSILON);
        // Never interpolated
        assertEquals(ESVGCalcMode.DISCRETE, display.calcMode());
    }

    @Test
    void fromToByGiveTheirValues() {
        SVGDocument document = read("<rect width='1' height='1'>"
                + "<animate attributeName='opacity' from='0.2' by='0.5' dur='1s'/>"
                + "<animate attributeName='opacity' by='0.5' dur='1s'/>"
                + "<animate attributeName='opacity' from='0.1' to='0.3' values='0;1' dur='1s'/></rect>");
        List<SVGAnimation> animations = document.animations();
        SVGAnimation fromBy = animations.get(0);
        assertEquals(ESVGValueMode.VALUES, fromBy.valueMode());
        assertEquals(0.7f, fromBy.value(1, 0), EPSILON);
        assertFalse(fromBy.additive());
        SVGAnimation by = animations.get(1);
        assertEquals(ESVGValueMode.BY, by.valueMode());
        assertEquals(0, by.value(0, 0), EPSILON);
        assertEquals(0.5f, by.value(1, 0), EPSILON);
        // A by animation is additive
        assertTrue(by.additive());
        // values wins over from and to
        assertEquals(1, animations.get(2).value(1, 0), EPSILON);
        // A to animation is never additive (it starts from the value below)
        SVGAnimation to = only(read("<rect width='1' height='1'><animate attributeName='opacity' to='1'"
                + " additive='sum' dur='1s'/></rect>"));
        assertEquals(ESVGValueMode.TO, to.valueMode());
        assertFalse(to.additive());
    }

    @Test
    void animateTransformReadsEachType() {
        SVGDocument document = read("<g id='g'>"
                + "<animateTransform attributeName='transform' type='rotate' from='0 5 5' to='360 5 5' dur='2s'"
                + " additive='sum' accumulate='sum'/>"
                + "<animateTransform attributeName='transform' type='scale' values='1;2 3' dur='1s'/>"
                + "<animateTransform attributeName='transform' values='1;2 3' dur='1s'/>"
                + "<animateTransform attributeName='transform' type='skewX' to='30' dur='1s'/>"
                + "<animateTransform attributeName='transform' type='rotate' values='0 1' dur='1s'/>"
                + "<animateTransform attributeName='transform' type='matrix' values='1 0 0 1 0 0' dur='1s'/>"
                + "<animateTransform attributeName='gradientTransform' type='rotate' to='90' dur='1s'/></g>");
        List<SVGAnimation> animations = document.animations();
        assertEquals(4, animations.size(), document.problemSummary());
        SVGAnimation rotate = animations.get(0);
        assertEquals(ESVGAnimationType.TRANSFORM, rotate.type());
        assertEquals(ESVGAnimatedAttribute.TRANSFORM, rotate.attribute());
        assertEquals(ESVGTransformType.ROTATE, rotate.transformType());
        assertEquals(360, rotate.value(1, 0), EPSILON);
        assertEquals(5, rotate.value(1, 2), EPSILON);
        assertTrue(rotate.additive());
        assertTrue(rotate.accumulate());
        SVGAnimation scale = animations.get(1);
        // scale(1) is scale(1, 1)
        assertEquals(1, scale.value(0, 1), EPSILON);
        assertEquals(3, scale.value(1, 1), EPSILON);
        // translate by default, ty = 0
        assertEquals(ESVGTransformType.TRANSLATE, animations.get(2).transformType());
        assertEquals(0, animations.get(2).value(0, 1), EPSILON);
        assertEquals(ESVGTransformType.SKEW_X, animations.get(3).transformType());
        // rotate with 2 numbers, the matrix type: invalid; gradientTransform: not an attribute of a group
        assertEquals(2, problem(document, "invalid animation value"));
        assertEquals(1, problem(document, "animated attribute gradientTransform"));
    }

    @Test
    void animateMotionReadsItsPathRotateAndKeyPoints() {
        SVGDocument document = read("<path id='p' d='M0 0 L10 0 L10 10'/><rect id='r' width='1' height='1'>"
                + "<animateMotion dur='2s' rotate='auto'><mpath href='#p'/></animateMotion>"
                + "<animateMotion dur='2s' path='M0 0 H20' rotate='auto-reverse' keyPoints='0;1;0.5'"
                + " keyTimes='0;0.5;1' calcMode='linear'/>"
                + "<animateMotion dur='2s' values='0,0; 10 5' rotate='45'/>"
                + "<animateMotion dur='2s' from='0 0' to='5 5'/>"
                + "<animateMotion dur='2s' path='M0 0 Z nonsense'/>"
                + "<animateMotion dur='2s'><mpath href='#unknown'/></animateMotion></rect>");
        List<SVGAnimation> animations = document.animations();
        assertEquals(4, animations.size(), document.problemSummary());
        SVGAnimation mpath = animations.get(0);
        assertEquals(ESVGAnimationType.MOTION, mpath.type());
        assertEquals(ESVGAnimatedAttribute.MOTION, mpath.attribute());
        assertEquals(3, mpath.motionPath().commandCount());
        assertEquals(ESVGMotionRotate.AUTO, mpath.motionRotate());
        // paced by default
        assertEquals(ESVGCalcMode.PACED, mpath.calcMode());
        assertEquals(0, mpath.valueCount());
        SVGAnimation keyed = animations.get(1);
        assertEquals(ESVGMotionRotate.AUTO_REVERSE, keyed.motionRotate());
        assertEquals(3, keyed.keyPointCount());
        assertEquals(0.5f, keyed.keyPoint(2), EPSILON);
        assertEquals(3, keyed.keyTimeCount());
        SVGAnimation values = animations.get(2);
        assertNull(values.motionPath());
        assertEquals(2, values.valueCount());
        assertEquals(5, values.value(1, 1), EPSILON);
        assertEquals(ESVGMotionRotate.ANGLE, values.motionRotate());
        assertEquals(45, values.motionAngle(), EPSILON);
        assertEquals(2, animations.get(3).valueCount());
        assertEquals(2, problem(document, "invalid animation value"));
    }

    @Test
    void targetIsTheHrefOrTheParent() {
        SVGDocument document = read("<rect id='r' width='1' height='1'/><g id='g'/>"
                + "<animate href='#r' attributeName='opacity' to='0' dur='1s'/>"
                + "<animate xlink:href='#g' xmlns:xlink='http://www.w3.org/1999/xlink' attributeName='opacity'"
                + " to='0' dur='1s'/>"
                + "<animate href='#nothing' attributeName='opacity' to='0' dur='1s'/>"
                + "<linearGradient id='lg'><stop offset='0'/><animate attributeName='x1' to='1' dur='1s'/>"
                + "</linearGradient>"
                + "<clipPath id='c'><rect id='cr' width='1' height='1'>"
                + "<animate attributeName='opacity' to='0' dur='1s'/></rect></clipPath>");
        List<SVGAnimation> animations = document.animations();
        assertEquals(3, animations.size(), document.problemSummary());
        assertSame(document.find("r"), animations.get(0).targets().get(0));
        assertSame(document.find("g"), animations.get(1).targets().get(0));
        assertEquals(1, problem(document, "animation of an unknown id"));
        // An animation of a gradient has no node: its gradients
        assertTrue(animations.get(2).targets().isEmpty());
        assertEquals(List.of(document.gradient("lg")), animations.get(2).gradients());
        assertEquals(1, problem(document, "animation of an element not drawn"));
        assertEquals(0, problem(document, "<animate> inside a clipPath"));
    }

    @Test
    void lengthsOfBasicShapesAreReadInUserUnits() {
        SVGDocument document = SVGStyleCascadeTest.readFile("<svg xmlns='http://www.w3.org/2000/svg'"
                + " viewBox='0 0 200 100'><circle id='c' cx='5' cy='5' r='2'>"
                + "<animate attributeName='r' values='2;1in;50%' dur='1s'/>"
                + "<animate attributeName='cy' to='4' dur='1s'/>"
                + "<animate attributeName='width' to='4' dur='1s'/>"
                + "<animate dur='1s' to='1'/></circle>"
                + "<rect id='r' width='10' height='10'><animate attributeName='rx' values='auto;3' dur='1s'/>"
                + "<animate attributeName='x' by='5' dur='1s'/><animate attributeName='r' to='4' dur='1s'/></rect>"
                + "<line x2='5'><animate attributeName='x2' from='5' to='10%' dur='1s'/></line>"
                + "<g><animate attributeName='cx' to='4' dur='1s'/></g></svg>");
        List<SVGAnimation> animations = document.animations();
        assertEquals(5, animations.size(), document.problemSummary());
        SVGAnimation r = animations.get(0);
        assertEquals(ESVGAnimatedAttribute.R, r.attribute());
        assertEquals(List.of(document.find("c")), r.targets());
        assertEquals(96, r.value(1, 0), EPSILON);
        // A percentage of the normalized diagonal of the viewBox
        assertEquals((float) (0.5 * Math.sqrt((200 * 200 + 100 * 100) / 2.0)), r.value(2, 0), 1e-3f);
        assertEquals(ESVGAnimatedAttribute.CY, animations.get(1).attribute());
        assertEquals(ESVGValueMode.TO, animations.get(1).valueMode());
        // auto can't be interpolated: discrete
        SVGAnimation rx = animations.get(2);
        assertTrue(Float.isNaN(rx.value(0, 0)));
        assertEquals(ESVGCalcMode.DISCRETE, rx.calcMode());
        assertEquals(ESVGValueMode.BY, animations.get(3).valueMode());
        assertTrue(animations.get(3).additive());
        // A percentage of the width of the viewBox
        assertEquals(20, animations.get(4).value(1, 0), EPSILON);
        // A length the element does not have: width of a circle, r of a rectangle, cx of a group
        assertEquals(1, problem(document, "animated attribute width"));
        assertEquals(1, problem(document, "animated attribute r"));
        assertEquals(1, problem(document, "animated attribute cx"));
        assertEquals(1, problem(document, "animation without attributeName"));
        assertEquals(3, document.pathCount());
    }

    @Test
    void strokeWidthAndDashesAreRead() {
        SVGDocument document = read("<g id='g'><animate attributeName='stroke-width' values='1;4' dur='1s'/>"
                + "<animate attributeName='stroke-width' to='-1' dur='1s'/>"
                + "<animate attributeName='stroke-dasharray' values='4 2; 1,2,3; none; 0 0' dur='1s'/>"
                + "<animate attributeName='stroke-dasharray' from='1 2' to='3 4' dur='1s' calcMode='paced'/>"
                + "<animate attributeName='stroke-dasharray' to='5' dur='1s' additive='sum' accumulate='sum'/>"
                + "<animate attributeName='stroke-dasharray' by='5' dur='1s'/>"
                + "<animate attributeName='stroke-dasharray' values='1 -2' dur='1s'/></g>");
        List<SVGAnimation> animations = document.animations();
        assertEquals(4, animations.size(), document.problemSummary());
        assertEquals(ESVGAnimatedAttribute.STROKE_WIDTH, animations.get(0).attribute());
        assertEquals(4, animations.get(0).value(1, 0), EPSILON);
        SVGAnimation dashes = animations.get(1);
        assertEquals(ESVGAnimatedAttribute.STROKE_DASHARRAY, dashes.attribute());
        assertEquals(4, dashes.valueCount());
        assertEquals(2, dashes.valueLength(0));
        // An odd list written twice; none and lengths all 0: no dashes
        assertEquals(6, dashes.valueLength(1));
        assertEquals(1, dashes.value(1, 3), EPSILON);
        assertEquals(3, dashes.value(1, 5), EPSILON);
        assertEquals(0, dashes.valueLength(2));
        assertEquals(0, dashes.valueLength(3));
        // Lists of different lengths: discrete
        assertEquals(ESVGCalcMode.DISCRETE, dashes.calcMode());
        // The same length: interpolated; paced has no distance, linear
        assertEquals(ESVGCalcMode.LINEAR, animations.get(2).calcMode());
        assertEquals(1, problem(document, "paced animation of dashes, made linear"));
        // Never added to the value below
        SVGAnimation to = animations.get(3);
        assertEquals(ESVGValueMode.TO, to.valueMode());
        assertEquals(2, to.valueLength(0));
        assertFalse(to.additive());
        assertFalse(to.accumulate());
        // A negative width, by, a negative dash
        assertEquals(3, problem(document, "invalid animation value"));
    }

    @Test
    void pathsAndPointsAreReadAsPaths() {
        SVGDocument document = read("<path id='p' d='M0 0 L1 1'>"
                + "<animate attributeName='d' values='M0 0 L1 1; m0 0 l2 2; M0 0 H 3' dur='1s'/>"
                + "<animate attributeName='d' values='M0 0 L1 1; M0 0 Q1 1 2 2' dur='1s' calcMode='spline'"
                + " keySplines='0 0 1 1'/>"
                + "<animate attributeName='d' to='M0 0 L2 2' dur='1s' calcMode='paced'/>"
                + "<animate attributeName='d' to='M0 0 L 2' dur='1s'/>"
                + "<animate attributeName='points' to='0,0 1,1' dur='1s'/></path>"
                + "<polygon id='g' points='0,0 4,0 4,4'>"
                + "<animate attributeName='points' values='0,0 4,0 4,4; 0,0 8,0 8,8' dur='1s'/>"
                + "<animate attributeName='d' to='M0 0 L2 2' dur='1s'/></polygon>");
        List<SVGAnimation> animations = document.animations();
        assertEquals(4, animations.size(), document.problemSummary());
        SVGAnimation d = animations.get(0);
        assertEquals(ESVGAnimatedAttribute.PATH, d.attribute());
        assertEquals(3, d.valueCount());
        assertEquals(0, d.valueLength(0));
        // Relative and H are already absolute lines: the same commands, interpolated
        assertEquals(2, d.pathValue(1).coordinate(3), EPSILON);
        assertEquals(VectorPath.LINE_TO, d.pathValue(2).command(1));
        assertEquals(ESVGCalcMode.LINEAR, d.calcMode());
        // Other commands: discrete, whatever the file asks
        assertEquals(ESVGCalcMode.DISCRETE, animations.get(1).calcMode());
        assertEquals(ESVGCalcMode.LINEAR, animations.get(2).calcMode());
        assertEquals(ESVGValueMode.TO, animations.get(2).valueMode());
        assertEquals(1, problem(document, "paced animation of a path, made linear"));
        // The points of a polygon: closed paths
        SVGAnimation points = animations.get(3);
        assertEquals(List.of(document.find("g")), points.targets());
        assertEquals(VectorPath.CLOSE, points.pathValue(1).command(3));
        assertEquals(8, points.pathValue(1).coordinate(5), EPSILON);
        // Path data with an error; points of a path, d of a polygon
        assertEquals(1, problem(document, "invalid animation value"));
        assertEquals(1, problem(document, "animated attribute points"));
        assertEquals(1, problem(document, "animated attribute d"));
    }

    @Test
    void gradientsAndStopsAreAnimatedThroughHref() {
        SVGDocument document = read("<linearGradient id='base'>"
                + "<stop offset='0' stop-color='red'/>"
                + "<stop offset='1' stop-color='blue' color='#00ff00'>"
                + "<animate attributeName='stop-color' values='blue;currentColor' dur='1s'/>"
                + "<animate attributeName='stop-opacity' to='50%' dur='1s'/>"
                + "<animate attributeName='offset' to='80%' dur='1s'/>"
                + "<animate attributeName='x1' to='1' dur='1s'/></stop>"
                + "<animate attributeName='x2' values='100%;0.5' dur='1s'/>"
                + "<animateTransform attributeName='gradientTransform' type='rotate' from='0 .5 .5' to='360 .5 .5'"
                + " dur='2s'/>"
                + "<animate attributeName='cx' to='1' dur='1s'/>"
                + "<animate attributeName='stop-color' to='red' dur='1s'/></linearGradient>"
                + "<linearGradient id='user' href='#base' gradientUnits='userSpaceOnUse' x2='10'/>"
                + "<linearGradient id='turned' href='#base' gradientTransform='scale(2)'/>"
                + "<radialGradient id='radial' href='#base'><animate attributeName='r' to='25%' dur='1s'/>"
                + "<animate attributeName='fx' to='0.2' dur='1s'/></radialGradient>"
                + "<linearGradient id='own' href='#base'><stop offset='0'/><stop offset='1'/></linearGradient>"
                + "<linearGradient><stop offset='0'><animate attributeName='stop-opacity' to='0' dur='1s'/></stop>"
                + "</linearGradient>");
        List<SVGAnimation> animations = document.animations();
        assertEquals(8, animations.size(), document.problemSummary());
        SVGGradient base = document.gradient("base");
        SVGAnimation color = animations.get(0);
        assertEquals(ESVGAnimatedAttribute.STOP_COLOR, color.attribute());
        assertEquals(1, color.stop());
        // The gradients that take their stops from it, not the one with its own stops
        assertEquals(List.of(base, document.gradient("user"), document.gradient("turned"),
                document.gradient("radial")), color.gradients());
        assertEquals(1, color.value(0, 2), EPSILON);
        assertEquals(1, color.value(1, 1), EPSILON);
        assertEquals(0.5f, animations.get(1).value(0, 0), EPSILON);
        assertEquals(ESVGAnimatedAttribute.STOP_OFFSET, animations.get(2).attribute());
        assertEquals(0.8f, animations.get(2).value(0, 0), EPSILON);
        // x2 in fractions of the box; not the gradient that writes its own x2, nor the radial one
        SVGAnimation x2 = animations.get(3);
        assertEquals(-1, x2.stop());
        assertEquals(1, x2.value(0, 0), EPSILON);
        assertEquals(List.of(base, document.gradient("turned"), document.gradient("own")), x2.gradients());
        // gradientTransform: not the gradient that writes its own
        SVGAnimation turn = animations.get(4);
        assertEquals(ESVGAnimatedAttribute.GRADIENT_TRANSFORM, turn.attribute());
        assertEquals(ESVGTransformType.ROTATE, turn.transformType());
        assertEquals(List.of(base, document.gradient("user"), document.gradient("radial"), document.gradient("own")),
                turn.gradients());
        // cx of a linear gradient: only the radial gradient that takes it through href has one
        assertEquals(List.of(document.gradient("radial")), animations.get(5).gradients());
        assertEquals(0.25f, animations.get(6).value(0, 0), EPSILON);
        assertEquals(List.of(document.gradient("radial")), animations.get(6).gradients());
        assertEquals(ESVGAnimatedAttribute.FX, animations.get(7).attribute());
        // x1 of a stop, stop-color of a gradient; a gradient without id: nothing drawn
        assertEquals(1, problem(document, "animated attribute x1"));
        assertEquals(1, problem(document, "animated attribute stop-color"));
        assertEquals(1, problem(document, "animation of an element not drawn"));
    }

    @Test
    void invalidValuesKeyTimesAndKeySplinesLeaveTheAnimationOut() {
        SVGDocument document = read("<rect width='1' height='1'>"
                + "<animate attributeName='opacity' values='0;x;1' dur='1s'/>"
                + "<animate attributeName='opacity' values='0;1' keyTimes='0;0.5;1' dur='1s'/>"
                + "<animate attributeName='opacity' values='0;1' keyTimes='0.1;1' dur='1s'/>"
                + "<animate attributeName='opacity' values='0;1;0' keyTimes='0;0.8;0.5' dur='1s'/>"
                + "<animate attributeName='opacity' values='0;1' keyTimes='0;0.5' dur='1s'/>"
                + "<animate attributeName='opacity' values='0;1' calcMode='spline' dur='1s'/>"
                + "<animate attributeName='opacity' values='0;1' calcMode='spline' keySplines='0 0 2 1' dur='1s'/>"
                + "<animate attributeName='opacity' values='0;1;0' calcMode='spline' keySplines='0 0 1 1'"
                + " dur='1s'/>"
                + "<animate attributeName='fill' values='red;url(#g)' dur='1s'/>"
                + "<animate attributeName='opacity' dur='1s'/>"
                + "<animate attributeName='opacity' from='0' dur='1s'/>"
                + "<set attributeName='opacity' from='0'/>"
                // Valid: discrete keyTimes need not end at 1, paced ignores them, a last ; is allowed
                + "<animate attributeName='opacity' values='0;1' keyTimes='0;0.5' calcMode='discrete' dur='1s'/>"
                + "<animate attributeName='opacity' values='0;1' keyTimes='nonsense' calcMode='paced' dur='1s'/>"
                + "<animate attributeName='opacity' values='0;1;0;' keyTimes='0;.25;1;' calcMode='spline'"
                + " keySplines='0 0 1 1; .42 0 .58 1;' dur='1s'/></rect>");
        List<SVGAnimation> animations = document.animations();
        assertEquals(3, animations.size(), document.problemSummary());
        assertEquals(9, problem(document, "invalid animation value"));
        assertEquals(3, problem(document, "animation without values"));
        assertEquals(ESVGCalcMode.DISCRETE, animations.get(0).calcMode());
        assertEquals(0, animations.get(1).keyTimeCount());
        SVGAnimation spline = animations.get(2);
        assertEquals(3, spline.valueCount());
        assertEquals(2, spline.keySplineCount());
        assertEquals(0.58f, spline.keySpline(1, 2), EPSILON);
        assertEquals(0.25f, spline.keyTime(1), EPSILON);
    }

    @Test
    void beginsAndEndsAreParsed() {
        SVGDocument document = read("<rect width='1' height='1'>"
                + "<animate id='a' attributeName='opacity' to='0' dur='1s' begin='0.5s; 2' end='a.begin+1.5s'/>"
                + "<animate id='b' attributeName='opacity' to='0' dur='500ms' begin='a.end - 250ms; later.begin'"
                + " restart='whenNotActive' repeatDur='0:01:02.5'/>"
                + "<animate id='later' attributeName='opacity' to='0' dur='1min' begin='indefinite' restart='never'/>"
                + "<animate attributeName='opacity' to='0' dur='1s' begin='click; r.mouseover+1s; a.repeat(2)'/>"
                + "<animate attributeName='opacity' to='0' dur='1s' begin='wallclock(2026-01-01T00:00:00Z)'"
                + " min='1s' max='2s'/>"
                + "<animate attributeName='opacity' to='0' dur='nonsense' begin='-1s; missing.end' fill='forever'/>"
                + "</rect>");
        List<SVGAnimation> animations = document.animations();
        assertEquals(6, animations.size(), document.problemSummary());
        SVGAnimation a = animations.get(0);
        assertEquals(2, a.timing().begins().size());
        assertEquals(2, a.timing().begins().get(1).offset(), EPSILON);
        SVGTimeCondition end = a.timing().ends().get(0);
        assertEquals(ESVGTimeBase.BEGIN_OF, end.base());
        assertEquals("a", end.id());
        assertSame(a, end.reference());
        assertEquals(1.5f, end.offset(), EPSILON);
        SVGAnimation b = animations.get(1);
        SVGTimeCondition afterA = b.timing().begins().get(0);
        assertEquals(ESVGTimeBase.END_OF, afterA.base());
        assertEquals(-0.25f, afterA.offset(), EPSILON);
        // Forward references are linked
        assertSame(animations.get(2), b.timing().begins().get(1).reference());
        assertEquals(0.5f, b.timing().duration(), EPSILON);
        assertEquals(62.5f, b.timing().repeatDuration(), EPSILON);
        assertEquals(ESVGRestart.WHEN_NOT_ACTIVE, b.timing().restart());
        SVGAnimation later = animations.get(2);
        assertEquals(ESVGTimeBase.INDEFINITE, later.timing().begins().get(0).base());
        assertEquals(60, later.timing().duration(), EPSILON);
        assertEquals(ESVGRestart.NEVER, later.timing().restart());
        // Events are begun by the game
        for (SVGTimeCondition condition : animations.get(3).timing().begins())
            assertEquals(ESVGTimeBase.INDEFINITE, condition.base());
        assertEquals(3, problem(document, "event begin, made indefinite"));
        assertEquals(1, problem(document, "wallclock begin, made indefinite"));
        assertEquals(1, problem(document, "animation attribute min"));
        assertEquals(1, problem(document, "animation attribute max"));
        SVGAnimation fallback = animations.get(5);
        assertEquals(-1, fallback.timing().begins().get(0).offset(), EPSILON);
        assertNull(fallback.timing().begins().get(1).reference());
        assertEquals(Float.POSITIVE_INFINITY, fallback.timing().duration());
        assertFalse(fallback.timing().freeze());
        assertEquals(1, problem(document, "time of an unknown animation"));
        assertEquals(1, problem(document, "invalid value of dur"));
        assertEquals(1, problem(document, "invalid value of fill"));
        assertEquals("begin 0.5s;2s; end a.begin+1.5s; dur 1s", a.timing().toString());
    }

    @Test
    void clockValues() {
        assertEquals(2, SVGAnimationReader.clock("2"), EPSILON);
        assertEquals(1.5f, SVGAnimationReader.clock("1.5s"), EPSILON);
        assertEquals(0.25f, SVGAnimationReader.clock("250ms"), EPSILON);
        assertEquals(90, SVGAnimationReader.clock("1.5min"), EPSILON);
        assertEquals(7200, SVGAnimationReader.clock("2h"), EPSILON);
        assertEquals(3723.5f, SVGAnimationReader.clock("01:02:03.5"), 1e-3f);
        assertEquals(123, SVGAnimationReader.clock("02:03"), EPSILON);
        assertEquals(0.5f, SVGAnimationReader.clock(".5s"), EPSILON);
        for (String invalid : new String[]{"", "s", "1.5 s", "-1s", "1:2:3:4", "a:01", "1e3", "01:+2"})
            assertTrue(Float.isNaN(SVGAnimationReader.clock(invalid)), invalid);
        assertEquals(-2, SVGAnimationReader.offset("-2s"), EPSILON);
        assertEquals(2, SVGAnimationReader.offset("+ 2s"), EPSILON);
    }

    @Test
    void useCopiesTheAnimationsOfItsTarget() {
        SVGDocument document = read("<defs><g id='icon'><rect id='part' width='1' height='1'>"
                + "<animate attributeName='opacity' to='0' dur='1s'/></rect></g></defs>"
                + "<rect id='shown' width='1' height='1'><animate id='s' attributeName='opacity' to='0' dur='1s'/>"
                + "</rect><use id='u1' href='#icon'/><use id='u2' href='#icon'/><use id='u3' href='#shown'/>");
        List<SVGAnimation> animations = document.animations();
        assertEquals(2, animations.size());
        SVGAnimation inDefs = animations.get(0);
        // Only copies: the element is in <defs>
        assertEquals(2, inDefs.targets().size());
        for (SVGNode target : inDefs.targets()) {
            assertTrue(target.isCopy());
            assertEquals(List.of(inDefs), target.animations());
        }
        SVGAnimation shown = animations.get(1);
        assertEquals(2, shown.targets().size());
        assertSame(document.find("shown"), shown.targets().get(0));
        SVGNode copy = shown.targets().get(1);
        assertSame(document.find("shown"), copy.original());
        assertSame(shown, copy.animations().get(0));
        assertEquals(1, shown.index());
    }

    @Test
    void animationsCountInTheBounds() {
        StringBuilder body = new StringBuilder("<rect width='1' height='1'>");
        for (int i = 0; i < SVGReader.MAX_NODES; i++)
            body.append("<set attributeName='opacity' to='0'/>");
        body.append("</rect>");
        String content = "<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 10 10'>" + body + "</svg>";
        ResourceException exception = assertThrows(ResourceException.class, () -> SVGReader.read(content));
        assertTrue(exception.getMessage().contains("nodes"), exception.getMessage());

        StringBuilder values = new StringBuilder("0");
        for (int i = 0; i < SVGReader.MAX_COORDINATES / 2 + 1; i++)
            values.append(";1 2");
        String motion = "<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 10 10'><rect width='1' height='1'>"
                + "<animateMotion dur='1s' values='" + values.substring(2) + "'/></rect></svg>";
        exception = assertThrows(ResourceException.class, () -> SVGReader.read(motion));
        assertTrue(exception.getMessage().contains("coordinates"), exception.getMessage());
    }
}
