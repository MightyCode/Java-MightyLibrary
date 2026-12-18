package io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal;

import io.github.mightycode.mightylib.resources.svg.ESVGAnimatedAttribute;
import io.github.mightycode.mightylib.resources.svg.SVGDocument;
import io.github.mightycode.mightylib.resources.svg.SVGTestAccess;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The SMIL timing and animation functions of SVGTimeline/SVGTimelineState, at key times, against the examples of the
// SMIL Animation specification
class SVGTimelineTest {
    private static final float EPSILON = 1e-4f;

    // A document, its timeline and a play of it
    static final class Play {
        final SVGDocument document;
        final SVGTimeline timeline;
        final SVGTimelineState state;

        Play(String body) {
            document = SVGTestAccess.readBody(body);
            assertEquals("", document.problemSummary());
            timeline = SVGTimeline.of(document);
            state = timeline.newState();
        }

        // The pose of the node with this id at a time, from the start
        float at(float time, String id, int field) {
            state.seek(time);
            state.evaluate(time);
            return pose(id, field);
        }

        float pose(String id, int field) {
            int slot = timeline.slotOf(document.find(id));
            assertTrue(slot >= 0, id);
            return state.pose()[slot * SVGTimeline.POSE_STRIDE + field];
        }

        boolean animatedNow(String id, ESVGAnimatedAttribute attribute) {
            return state.animatedNow(timeline.slotOf(document.find(id)), attribute);
        }
    }

    private static final String RECT = "<rect id='r' width='10' height='10' ";

    private static float opacity(Play play, float time) {
        return play.at(time, "r", SVGTimeline.POSE_OPACITY);
    }

    @Test
    void fromToIsLinearThenRemovedOrFrozen() {
        Play play = new Play(RECT + "opacity='0.8'><animate attributeName='opacity' from='0' to='1' dur='2s'/></rect>");
        assertEquals(0, opacity(play, 0), EPSILON);
        assertEquals(0.25f, opacity(play, 0.5f), EPSILON);
        assertEquals(0.5f, opacity(play, 1), EPSILON);
        // Removed after its end: the file
        assertEquals(0.8f, opacity(play, 2.5f), EPSILON);
        assertFalse(play.animatedNow("r", ESVGAnimatedAttribute.OPACITY));
        Play frozen = new Play(RECT + "><animate attributeName='opacity' from='0' to='0.6' dur='2s' fill='freeze'/>"
                + "</rect>");
        assertEquals(0.6f, opacity(frozen, 10), EPSILON);
        assertTrue(frozen.animatedNow("r", ESVGAnimatedAttribute.OPACITY));
        // Before its begin: the file
        Play later = new Play(RECT + "><animate attributeName='opacity' from='0' to='1' begin='1s' dur='1s'/></rect>");
        assertEquals(1, opacity(later, 0.5f), EPSILON);
        assertEquals(0.5f, opacity(later, 1.5f), EPSILON);
    }

    @Test
    void byAddsToTheValueBelowAndToStartsFromIt() {
        Play by = new Play(RECT + "opacity='0.2'><animate attributeName='opacity' by='0.5' dur='1s'/></rect>");
        assertEquals(0.45f, opacity(by, 0.5f), EPSILON);
        Play to = new Play(RECT + "opacity='0.2'><animate attributeName='opacity' to='1' dur='1s'/></rect>");
        assertEquals(0.6f, opacity(to, 0.5f), EPSILON);
        // A to animation over another one starts from its value
        Play over = new Play(RECT + "><animate attributeName='opacity' from='0' to='0' dur='10s'/>"
                + "<animate attributeName='opacity' to='1' dur='1s'/></rect>");
        assertEquals(0.25f, opacity(over, 0.25f), EPSILON);
    }

    @Test
    void valuesWithKeyTimesDiscreteAndPaced() {
        Play keyed = new Play(RECT + "><animate attributeName='opacity' values='0;1;0.5' keyTimes='0;0.25;1'"
                + " dur='4s'/></rect>");
        assertEquals(0.5f, opacity(keyed, 0.5f), EPSILON);
        assertEquals(1, opacity(keyed, 1), EPSILON);
        assertEquals(0.75f, opacity(keyed, 2.5f), EPSILON);
        Play even = new Play(RECT + "><animate attributeName='opacity' values='0;1;0' dur='4s'/></rect>");
        assertEquals(0.5f, opacity(even, 3), EPSILON);

        Play discrete = new Play(RECT + "><animate attributeName='opacity' values='0;0.5;1' calcMode='discrete'"
                + " dur='3s'/></rect>");
        assertEquals(0, opacity(discrete, 0.5f), EPSILON);
        assertEquals(0.5f, opacity(discrete, 1.5f), EPSILON);
        assertEquals(1, opacity(discrete, 2.9f), EPSILON);
        Play discreteKeyed = new Play(RECT + "><animate attributeName='opacity' values='0;0.5;1' calcMode='discrete'"
                + " keyTimes='0;0.8;0.9' dur='10s'/></rect>");
        assertEquals(0, opacity(discreteKeyed, 7.9f), EPSILON);
        assertEquals(0.5f, opacity(discreteKeyed, 8.5f), EPSILON);
        assertEquals(1, opacity(discreteKeyed, 9.5f), EPSILON);

        // Paced: distances 30 and 10, the first value reached at 3/4 of the time
        Play paced = new Play(RECT + "><animateTransform attributeName='transform' type='translate'"
                + " values='0,0; 30,0; 40,0' calcMode='paced' dur='4s'/></rect>");
        assertEquals(20, paced.at(2, "r", SVGTimeline.POSE_TRANSFORM + 4), EPSILON);
        assertEquals(30, paced.at(3, "r", SVGTimeline.POSE_TRANSFORM + 4), EPSILON);
        assertEquals(35, paced.at(3.5f, "r", SVGTimeline.POSE_TRANSFORM + 4), EPSILON);
    }

    @Test
    void splineEasesEachInterval() {
        Play play = new Play(RECT + "><animate attributeName='opacity' values='0;1' calcMode='spline'"
                + " keySplines='0.42 0 0.58 1' dur='1s'/></rect>");
        assertEquals(0.5f, opacity(play, 0.5f), 1e-3f);
        float quarter = opacity(play, 0.25f);
        assertEquals(Reference(0.42, 0, 0.58, 1, 0.25), quarter, 1e-4f);
        assertTrue(quarter < 0.25f);
        // A linear spline is linear
        Play linear = new Play(RECT + "><animate attributeName='opacity' values='0;1' calcMode='spline'"
                + " keySplines='0 0 1 1' dur='1s'/></rect>");
        assertEquals(0.3f, opacity(linear, 0.3f), 1e-4f);
        assertEquals(0.0f, SVGAnimationMath.Spline(0.42f, 0, 0.58f, 1, 0), 0);
        assertEquals(1.0f, SVGAnimationMath.Spline(0.42f, 0, 0.58f, 1, 1), 0);
    }

    // y of the curve at x, by a plain bisection on its parameter
    private static float Reference(double x1, double y1, double x2, double y2, double x) {
        double low = 0, high = 1;
        for (int i = 0; i < 200; i++) {
            double t = (low + high) / 2, u = 1 - t;
            double value = 3 * u * u * t * x1 + 3 * u * t * t * x2 + t * t * t;
            if (value < x)
                low = t;
            else
                high = t;
        }
        double t = (low + high) / 2, u = 1 - t;
        return (float) (3 * u * u * t * y1 + 3 * u * t * t * y2 + t * t * t);
    }

    @Test
    void repetitionsAndFreeze() {
        // repeatCount 1.5: the active duration is 3 s, frozen in the middle of the second repetition
        Play fractional = new Play(RECT + "><animate attributeName='opacity' from='0' to='1' dur='2s'"
                + " repeatCount='1.5' fill='freeze'/></rect>");
        assertEquals(0.25f, opacity(fractional, 2.5f), EPSILON);
        assertEquals(0.5f, opacity(fractional, 5), EPSILON);
        Play repeatDur = new Play(RECT + "><animate attributeName='opacity' from='0' to='1' dur='1s'"
                + " repeatDur='2.5s' fill='freeze'/></rect>");
        assertEquals(0.5f, opacity(repeatDur, 10), EPSILON);
        // Frozen at the end of a whole repetition: the last value
        Play whole = new Play(RECT + "><animate attributeName='opacity' from='0' to='0.7' dur='1s'"
                + " repeatCount='2' fill='freeze'/></rect>");
        assertEquals(0.7f, opacity(whole, 5), EPSILON);
        Play forever = new Play(RECT + "><animate attributeName='opacity' from='0' to='1' dur='1s'"
                + " repeatCount='indefinite'/></rect>");
        assertEquals(0.25f, opacity(forever, 1000.25f), 1e-3f);
        // An end attribute cuts the repetitions
        Play cut = new Play(RECT + "><animate attributeName='opacity' from='0' to='1' dur='1s'"
                + " repeatCount='indefinite' end='2.5s' fill='freeze'/></rect>");
        assertEquals(0.5f, opacity(cut, 4), EPSILON);
    }

    @Test
    void syncBasesChainAndLoop() {
        Play chain = new Play(RECT + "opacity='0.9'><animate id='a' attributeName='opacity' from='0' to='0' dur='1s'/>"
                + "<animate id='b' attributeName='opacity' from='0.5' to='0.5' begin='a.end+1s' dur='1s'/></rect>");
        assertEquals(0.9f, opacity(chain, 1.5f), EPSILON);
        assertEquals(0.5f, opacity(chain, 2.5f), EPSILON);
        assertEquals(0.9f, opacity(chain, 3.5f), EPSILON);

        // The classic loop of the spinners: a then b, again
        Play loop = new Play(RECT + "><animate id='a' attributeName='opacity' from='0.1' to='0.1' begin='0;b.end'"
                + " dur='1s'/><animate id='b' attributeName='opacity' from='0.2' to='0.2' begin='a.end' dur='1s'/>"
                + "</rect>");
        assertEquals(0, loop.timeline.brokenCycles());
        assertEquals(0.1f, opacity(loop, 4.5f), EPSILON);
        assertEquals(0.2f, opacity(loop, 5.5f), EPSILON);
        assertEquals(0.1f, opacity(loop, 300.5f), EPSILON);

        // A begin before the begin of another one
        Play before = new Play(RECT + "><animate id='a' attributeName='opacity' from='0.1' to='0.1' begin='2s'"
                + " dur='1s'/><animate attributeName='opacity' from='0.3' to='0.3' begin='a.begin-1s' dur='0.5s'/>"
                + "</rect>");
        assertEquals(0.3f, opacity(before, 1.25f), EPSILON);
        assertEquals(0.1f, opacity(before, 2.5f), EPSILON);
    }

    @Test
    void cyclesThatCanNotAdvanceAreBroken() {
        Play play = new Play(RECT + "opacity='0.9'><animate id='a' attributeName='opacity' from='0' to='0'"
                + " begin='0;a.end' end='a.begin' dur='1s'/></rect>");
        assertTrue(play.timeline.brokenCycles() > 0);
        // Played once, without looping at the same instant
        assertEquals(0, opacity(play, 0.5f), EPSILON);
        assertFalse(play.state.stalled());
        assertEquals(0.9f, opacity(play, 1.5f), EPSILON);
    }

    @Test
    void restartRules() {
        String values = " attributeName='opacity' from='0' to='1' dur='1s' begin='0;0.5' ";
        Play always = new Play(RECT + "><animate" + values + "/></rect>");
        assertEquals(0.25f, opacity(always, 0.75f), EPSILON);
        Play whenNotActive = new Play(RECT + "><animate" + values + "restart='whenNotActive'/></rect>");
        assertEquals(0.75f, opacity(whenNotActive, 0.75f), EPSILON);
        Play never = new Play(RECT + "opacity='0.9'><animate attributeName='opacity' from='0' to='1' dur='1s'"
                + " begin='0;2' restart='never'/></rect>");
        assertEquals(0.9f, opacity(never, 2.5f), EPSILON);
        Play again = new Play(RECT + "><animate attributeName='opacity' from='0' to='1' dur='1s' begin='0;2'/></rect>");
        assertEquals(0.5f, opacity(again, 2.5f), EPSILON);
    }

    @Test
    void indefiniteBeginsWhenTheGameBeginsIt() {
        Play play = new Play(RECT + "opacity='0.9'><animate id='go' attributeName='opacity' from='0' to='1' dur='1s'"
                + " begin='indefinite'/></rect>");
        play.state.seek(5);
        assertFalse(play.state.isActive(0));
        play.state.evaluate(5);
        assertEquals(0.9f, play.pose("r", SVGTimeline.POSE_OPACITY), EPSILON);
        int[] go = play.timeline.animationsOf("go");
        assertEquals(1, go.length);
        play.state.begin(go[0], 5);
        play.state.advance(5.5f);
        play.state.evaluate(5.5f);
        assertEquals(0.5f, play.pose("r", SVGTimeline.POSE_OPACITY), EPSILON);
        // endElement: removed (no freeze)
        play.state.end(go[0], 5.75f);
        play.state.advance(5.8f);
        play.state.evaluate(5.8f);
        assertEquals(0.9f, play.pose("r", SVGTimeline.POSE_OPACITY), EPSILON);
        assertFalse(play.state.isRunning());
    }

    @Test
    void additiveAndAccumulatedRotation() {
        Play play = new Play("<g id='g' transform='translate(10 0)'><animateTransform attributeName='transform'"
                + " type='rotate' from='0' to='90' dur='1s' repeatCount='3' additive='sum' accumulate='sum'/>"
                + "<rect width='1' height='1'/></g>");
        play.state.seek(1.5f);
        play.state.evaluate(1.5f);
        // translate(10, 0) · rotate(45 + 90)
        double angle = Math.toRadians(135);
        assertEquals((float) Math.cos(angle), play.pose("g", SVGTimeline.POSE_TRANSFORM), EPSILON);
        assertEquals((float) Math.sin(angle), play.pose("g", SVGTimeline.POSE_TRANSFORM + 1), EPSILON);
        assertEquals(10, play.pose("g", SVGTimeline.POSE_TRANSFORM + 4), EPSILON);
        // Replace: the transformation of the file is gone
        Play replace = new Play("<g id='g' transform='translate(10 0)'><animateTransform attributeName='transform'"
                + " type='scale' from='1' to='3' dur='1s'/><rect width='1' height='1'/></g>");
        assertEquals(2, replace.at(0.5f, "g", SVGTimeline.POSE_TRANSFORM), EPSILON);
        assertEquals(0, replace.pose("g", SVGTimeline.POSE_TRANSFORM + 4), EPSILON);
        assertEquals(3, replace.timeline.scaleBound(replace.timeline.slotOf(replace.document.find("g"))), EPSILON);
    }

    @Test
    void sandwichIsSortedByBeginThenDocument() {
        Play play = new Play(RECT + "><set attributeName='opacity' to='0.3' begin='1s'/>"
                + "<set attributeName='opacity' to='0.7' begin='0s'/></rect>");
        // Both active: the later begin on top
        assertEquals(0.3f, opacity(play, 2), EPSILON);
        Play same = new Play(RECT + "><set attributeName='opacity' to='0.3'/>"
                + "<set attributeName='opacity' to='0.7'/></rect>");
        assertEquals(0.7f, opacity(same, 2), EPSILON);
        Play sum = new Play(RECT + "opacity='0.1'><set attributeName='opacity' to='0.3'/>"
                + "<animate attributeName='opacity' from='0.2' to='0.2' additive='sum' dur='1s'/></rect>");
        assertEquals(0.5f, opacity(sum, 0.5f), EPSILON);
    }

    @Test
    void eventsAreToldInTheOrderOfTheirTimes() {
        Play play = new Play(RECT + "><animate id='a' attributeName='opacity' from='0' to='1' dur='1s'"
                + " repeatCount='3'/><animate attributeName='opacity' from='0' to='1' begin='a.begin+1.5s'"
                + " dur='0.25s'/></rect>");
        List<String> events = new ArrayList<>();
        play.state.setEvents(new SVGTimelineState.IEvents() {
            @Override
            public void begin(int animation, float time) {
                events.add("begin " + animation + " " + time);
            }

            @Override
            public void repeat(int animation, int iteration, float time) {
                events.add("repeat " + animation + " " + iteration + " " + time);
            }

            @Override
            public void end(int animation, float time) {
                events.add("end " + animation + " " + time);
            }
        });
        play.state.advance(0);
        play.state.advance(2.5f);
        assertEquals(List.of("begin 0 0.0", "repeat 0 1 1.0", "begin 1 1.5", "end 1 1.75", "repeat 0 2 2.0"),
                events);
        events.clear();
        play.state.advance(4);
        assertEquals(List.of("end 0 3.0"), events);
        // A seek tells nothing
        events.clear();
        play.state.seek(2);
        assertTrue(events.isEmpty());
    }

    @Test
    void beginsBeforeTheStart() {
        Play play = new Play(RECT + "opacity='0.9'><animate attributeName='opacity' from='0' to='1' begin='-2s'"
                + " dur='1s'/></rect>");
        assertEquals(0.9f, opacity(play, 0), EPSILON);
        Play started = new Play(RECT + "><animate attributeName='opacity' from='0' to='1' begin='-0.5s' dur='1s'/>"
                + "</rect>");
        assertEquals(0.5f, opacity(started, 0), EPSILON);
        // Seeking back gives the same values
        assertEquals(0.5f, opacity(started, 0), EPSILON);
    }

    @Test
    void colorsAndDiscreteAttributes() {
        Play play = new Play(RECT + "fill='red'><animate attributeName='fill' from='red' to='blue' dur='1s'/>"
                + "<set attributeName='visibility' to='hidden' begin='0.5s'/>"
                + "<animate attributeName='display' values='inline;none' dur='2s'/></rect>");
        play.state.seek(0.5f);
        play.state.evaluate(0.5f);
        assertEquals(0.5f, play.pose("r", SVGTimeline.POSE_FILL), EPSILON);
        assertEquals(0, play.pose("r", SVGTimeline.POSE_FILL + 1), EPSILON);
        assertEquals(0.5f, play.pose("r", SVGTimeline.POSE_FILL + 2), EPSILON);
        assertEquals(1, play.pose("r", SVGTimeline.POSE_FILL + 3), EPSILON);
        assertEquals(0, play.pose("r", SVGTimeline.POSE_VISIBILITY), EPSILON);
        assertEquals(1, play.pose("r", SVGTimeline.POSE_DISPLAY), EPSILON);
        assertEquals(0, play.at(1.5f, "r", SVGTimeline.POSE_DISPLAY), EPSILON);
        // A paint none jumps at the middle
        Play none = new Play(RECT + "><animate attributeName='stroke' from='none' to='blue' dur='1s'/></rect>");
        assertTrue(Float.isNaN(none.at(0.25f, "r", SVGTimeline.POSE_STROKE)));
        assertEquals(1, none.at(0.75f, "r", SVGTimeline.POSE_STROKE + 2), EPSILON);
    }

    @Test
    void envelopesHoldEveryPose() {
        Play play = new Play("<g id='g'><animateTransform attributeName='transform' type='translate'"
                + " values='0 0; 20 -5' dur='1s'/><animateTransform attributeName='transform' type='scale'"
                + " values='1;2' additive='sum' dur='1s'/><rect width='10' height='10'/></g>");
        int slot = play.timeline.slotOf(play.document.find("g"));
        assertEquals(2, play.timeline.scaleBound(slot), EPSILON);
        float[] out = new float[4];
        play.timeline.widen(slot, new float[]{0, 0, 10, 10}, out);
        // translate(20, -5) · scale(2): up to (40, 15); the file pose too
        assertTrue(out[0] <= 0 && out[1] <= -5 && out[2] >= 40 && out[3] >= 15, java.util.Arrays.toString(out));
        // Every sampled pose is inside
        for (float t = 0; t < 1; t += 0.05f) {
            play.state.seek(t);
            play.state.evaluate(t);
            float[] pose = play.state.pose();
            int at = slot * SVGTimeline.POSE_STRIDE;
            for (int corner = 0; corner < 4; corner++) {
                float x = (corner & 1) * 10, y = (corner >> 1) * 10;
                float px = pose[at] * x + pose[at + 2] * y + pose[at + 4];
                float py = pose[at + 1] * x + pose[at + 3] * y + pose[at + 5];
                assertTrue(px >= out[0] - EPSILON && px <= out[2] + EPSILON && py >= out[1] - EPSILON
                        && py <= out[3] + EPSILON, t + " " + px + "," + py);
            }
        }
        // A rotation sweeps its circle
        Play rotate = new Play("<g id='g'><animateTransform attributeName='transform' type='rotate'"
                + " values='0 5 5; 360 5 5' dur='1s'/><rect width='10' height='10'/></g>");
        rotate.timeline.widen(0, new float[]{0, 0, 10, 10}, out);
        float radius = (float) Math.hypot(5, 5);
        assertEquals(5 - radius, out[0], EPSILON);
        assertEquals(5 + radius, out[3], EPSILON);
        assertEquals(1, rotate.timeline.scaleBound(0), EPSILON);
    }

    @Test
    void emptyTimeline() {
        SVGTimeline timeline = SVGTimeline.of(SVGTestAccess.readBody("<rect width='1' height='1'/>"));
        assertTrue(timeline.isEmpty());
        assertSame(timeline, SVGTimeline.of(null));
        SVGTimelineState state = timeline.newState();
        state.seek(1);
        state.evaluate(1);
        assertFalse(state.isRunning());
        assertEquals(0, state.evaluatedCount());
    }

    // A seek counts the repetitions it passes: the next advance tells only those after it
    @Test
    void aSeekTellsNoRepetitionOfThePast() {
        Play play = new Play(RECT + "><animate attributeName='opacity' from='0' to='1' dur='1s'"
                + " repeatCount='indefinite'/></rect>");
        List<String> events = new ArrayList<>();
        play.state.setEvents(new SVGTimelineState.IEvents() {
            @Override
            public void begin(int animation, float time) {
                events.add("begin " + time);
            }

            @Override
            public void repeat(int animation, int iteration, float time) {
                events.add("repeat " + iteration);
            }

            @Override
            public void end(int animation, float time) {
                events.add("end " + time);
            }
        });
        play.state.seek(100.5f);
        play.state.advance(101.2f);
        assertEquals(List.of("repeat 101"), events);
    }

    // A first interval that ends at 0 is not made (it would freeze before the start)
    @Test
    void aFirstIntervalEndingAtZeroIsNotMade() {
        Play play = new Play(RECT + "opacity='0.9'><animate attributeName='opacity' from='0' to='0.2' begin='-2s'"
                + " dur='2s' fill='freeze'/></rect>");
        assertEquals(0.9f, opacity(play, 0), EPSILON);
        assertEquals(0.9f, opacity(play, 1), EPSILON);
    }

    // A begin of the game that the restart refuses is dropped, not kept for later
    @Test
    void beginsTheRestartRefusesAreDropped() {
        Play play = new Play(RECT + "opacity='0.9'><animate id='once' attributeName='opacity' from='0' to='1'"
                + " dur='1s' begin='indefinite' restart='never'/></rect>");
        play.state.seek(1);
        play.state.begin(0, 1);
        play.state.begin(0, 1);
        play.state.advance(2.5f);
        assertFalse(play.state.isActive(0));
        play.state.begin(0, 3);
        play.state.advance(3.5f);
        assertFalse(play.state.isActive(0));
        assertFalse(play.state.isRunning());
        play.state.evaluate(3.5f);
        assertEquals(0.9f, play.pose("r", SVGTimeline.POSE_OPACITY), EPSILON);
    }
}
