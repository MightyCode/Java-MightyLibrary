package io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// <animateMotion> in the timeline: along a path (paced, by commands, key points), between values, its rotation,
// applied after the transformation of the node
class SVGMotionTest {
    private static final float EPSILON = 1e-3f;
    private static final int M00 = SVGTimeline.POSE_TRANSFORM;
    private static final int M01 = SVGTimeline.POSE_TRANSFORM + 1;
    private static final int X = SVGTimeline.POSE_TRANSFORM + 4;
    private static final int Y = SVGTimeline.POSE_TRANSFORM + 5;

    private static SVGTimelineTest.Play play(String motion) {
        return new SVGTimelineTest.Play("<path id='p' d='M0 0 L10 0 L10 10' fill='none'/>"
                + "<rect id='r' width='2' height='2'>" + motion + "</rect>");
    }

    @Test
    void pacedAlongAPath() {
        SVGTimelineTest.Play play = play("<animateMotion path='M0 0 L100 0' dur='1s'/>");
        assertEquals(50, play.at(0.5f, "r", X), EPSILON);
        assertEquals(0, play.pose("r", Y), EPSILON);
        assertEquals(100, play.at(0.999f, "r", X), 0.2f);
        // Removed after its end
        assertEquals(0, play.at(2, "r", X), EPSILON);
    }

    @Test
    void rotateFollowsThePath() {
        SVGTimelineTest.Play play = play("<animateMotion dur='1s' rotate='auto'><mpath href='#p'/></animateMotion>");
        assertEquals(10, play.at(0.75f, "r", X), EPSILON);
        assertEquals(5, play.pose("r", Y), EPSILON);
        // Going down: turned by 90 degrees
        assertEquals(0, play.pose("r", M00), EPSILON);
        assertEquals(1, play.pose("r", M01), EPSILON);
        assertEquals(1, play.at(0.25f, "r", M00), EPSILON);
        SVGTimelineTest.Play reverse = play("<animateMotion dur='1s' rotate='auto-reverse'><mpath href='#p'/>"
                + "</animateMotion>");
        assertEquals(-1, reverse.at(0.25f, "r", M00), EPSILON);
        SVGTimelineTest.Play fixed = play("<animateMotion dur='1s' rotate='90' path='M0 0 L10 0'/>");
        assertEquals(1, fixed.at(0.5f, "r", M01), EPSILON);
    }

    @Test
    void linearTakesTheSameTimeByCommand() {
        // Commands of lengths 10 and 30: half the time for each
        SVGTimelineTest.Play linear = play("<animateMotion path='M0 0 L10 0 L40 0' calcMode='linear' dur='1s'/>");
        assertEquals(5, linear.at(0.25f, "r", X), EPSILON);
        assertEquals(25, linear.at(0.75f, "r", X), EPSILON);
        SVGTimelineTest.Play paced = play("<animateMotion path='M0 0 L10 0 L40 0' dur='1s'/>");
        assertEquals(10, paced.at(0.25f, "r", X), EPSILON);
        SVGTimelineTest.Play keyed = play("<animateMotion path='M0 0 L10 0 L40 0' calcMode='linear'"
                + " keyTimes='0;0.8;1' dur='1s'/>");
        assertEquals(5, keyed.at(0.4f, "r", X), EPSILON);
        SVGTimelineTest.Play discrete = play("<animateMotion path='M0 0 L10 0 L40 0' calcMode='discrete' dur='3s'/>");
        assertEquals(10, discrete.at(1.5f, "r", X), EPSILON);
    }

    @Test
    void keyPointsPlaceTheTimes() {
        SVGTimelineTest.Play play = play("<animateMotion path='M0 0 L100 0' keyPoints='0;1;0.5' keyTimes='0;0.5;1'"
                + " calcMode='linear' dur='1s'/>");
        assertEquals(50, play.at(0.25f, "r", X), EPSILON);
        assertEquals(75, play.at(0.75f, "r", X), EPSILON);
    }

    @Test
    void betweenValuesAndAfterTheTransformOfTheNode() {
        SVGTimelineTest.Play play = new SVGTimelineTest.Play("<rect id='r' width='2' height='2' transform='scale(2)'>"
                + "<animateMotion values='0,0; 30,40' dur='1s' rotate='auto'/></rect>");
        play.state.seek(0.5f);
        play.state.evaluate(0.5f);
        // translate(15, 20) · rotate(direction) · scale(2): the motion is not scaled
        assertEquals(15, play.pose("r", X), EPSILON);
        assertEquals(20, play.pose("r", Y), EPSILON);
        assertEquals(2 * 0.6f, play.pose("r", M00), EPSILON);
        assertEquals(2 * 0.8f, play.pose("r", M01), EPSILON);
        SVGTimelineTest.Play from = new SVGTimelineTest.Play("<rect id='r' width='2' height='2'>"
                + "<animateMotion from='10 0' to='20 0' dur='1s'/></rect>");
        assertEquals(15, from.at(0.5f, "r", X), EPSILON);
    }

    @Test
    void accumulateAndAdditiveMotions() {
        SVGTimelineTest.Play play = play("<animateMotion path='M0 0 L10 0' dur='1s' repeatCount='3'"
                + " accumulate='sum'/>");
        assertEquals(25, play.at(2.5f, "r", X), EPSILON);
        SVGTimelineTest.Play sum = play("<animateMotion path='M0 0 L10 0' dur='1s'/>"
                + "<animateMotion values='0,0; 0,10' dur='1s' additive='sum'/>");
        sum.state.seek(0.5f);
        sum.state.evaluate(0.5f);
        assertEquals(5, sum.pose("r", X), EPSILON);
        assertEquals(5, sum.pose("r", Y), EPSILON);
    }

    @Test
    void motionWidensTheBox() {
        SVGTimelineTest.Play play = play("<animateMotion path='M0 0 L100 50' dur='1s'/>");
        float[] out = new float[4];
        play.timeline.widen(play.timeline.slotOf(play.document.find("r")), new float[]{0, 0, 2, 2}, out);
        assertTrue(out[0] <= 0 && out[1] <= 0 && out[2] >= 102 && out[3] >= 52, java.util.Arrays.toString(out));
        assertEquals(1, play.timeline.scaleBound(0), EPSILON);
    }

    // keyPoints without a path: fractions of the polyline of the values
    @Test
    void keyPointsOnValuesFollowTheirPolyline() {
        SVGTimelineTest.Play discrete = play("<animateMotion values='0,0;10,0;20,0' keyPoints='0;1' keyTimes='0;0.5'"
                + " calcMode='discrete' dur='1s'/>");
        assertEquals(0, discrete.at(0.25f, "r", X), EPSILON);
        assertEquals(20, discrete.at(0.75f, "r", X), EPSILON);
        SVGTimelineTest.Play linear = play("<animateMotion values='0,0;10,0;20,0' keyPoints='0;0.5;1'"
                + " keyTimes='0;0.8;1' calcMode='linear' dur='1s'/>");
        assertEquals(5, linear.at(0.4f, "r", X), EPSILON);
        assertEquals(15, linear.at(0.9f, "r", X), EPSILON);
    }
}
