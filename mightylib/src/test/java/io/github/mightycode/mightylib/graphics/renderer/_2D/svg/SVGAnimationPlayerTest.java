package io.github.mightycode.mightylib.graphics.renderer._2D.svg;

import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGAnimationRegistry;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGeometry;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGeometryBuilder;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGTimeline;
import io.github.mightycode.mightylib.main.utils.IClock;
import io.github.mightycode.mightylib.resources.svg.SVGAnimation;
import io.github.mightycode.mightylib.resources.svg.SVGTestAccess;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

// The player of the animations of a renderer, without GL and with a clock of the test: autoplay at the first draw,
// pause, seek, speed, begin by id, events in order, a listener that throws
class SVGAnimationPlayerTest {
    private static final float EPSILON = 1e-4f;

    // A clock moved by the test
    private static final class ManualClock implements IClock {
        double now;
        float since;

        @Override
        public float delta() {
            return 0;
        }

        @Override
        public double now() {
            return now;
        }

        @Override
        public float scale() {
            return 1;
        }

        @Override
        public boolean isPaused() {
            return false;
        }

        @Override
        public boolean isFrozen() {
            return false;
        }

        @Override
        public float sinceAdvance() {
            return since;
        }
    }

    private final ManualClock clock = new ManualClock();
    private final SVGAnimationRegistry registry = new SVGAnimationRegistry();
    private final SVGAnimationPlayer player = new SVGAnimationPlayer(registry, () -> clock);
    private final SVGElementStates states = new SVGElementStates();
    private final List<LogEntry> logs = new CopyOnWriteArrayList<>();
    private final ILogListener logListener = entry -> {
        if (entry.level() == ELogLevel.WARNING || entry.level() == ELogLevel.ERROR)
            logs.add(entry);
    };
    private SVGGeometry geometry;

    @BeforeEach
    void listen() {
        Logger.AddListener(logListener);
    }

    @AfterEach
    void stopListening() {
        Logger.RemoveListener(logListener);
    }

    private void load(String body) {
        geometry = new SVGGeometryBuilder().build(SVGTestAccess.readBody(body), 0, "test");
        player.setTimeline(SVGTimeline.of(geometry.document()));
    }

    // A draw of the renderer: the pose of now, composed
    private void draw() {
        states.setAnimation(player.timelineState());
        player.frame(states, "test");
        states.update(geometry, null);
    }

    private float alpha() {
        return states.factor(0, 3);
    }

    private static final String FADE = "<rect width='1' height='1'><animate id='a' attributeName='opacity'"
            + " from='0' to='1' dur='2s' fill='freeze'/></rect>";

    @Test
    void timeStartsAtTheFirstDrawAndFollowsTheClock() {
        load(FADE);
        clock.now = 10;
        assertEquals(0, player.time(), EPSILON);
        assertTrue(player.isRunning());
        draw();
        assertEquals(0, alpha(), EPSILON);
        clock.now = 10.5;
        draw();
        assertEquals(0.25f, alpha(), EPSILON);
        // Between two ticks: the frame time
        clock.since = 0.5f;
        draw();
        assertEquals(0.5f, alpha(), EPSILON);
        assertEquals(1, player.time(), EPSILON);
        assertEquals(1, registry.playerCount());
    }

    @Test
    void pauseSeekAndSpeed() {
        load(FADE);
        draw();
        clock.now = 0.5;
        player.pause();
        clock.now = 5;
        draw();
        assertTrue(player.isPaused());
        assertFalse(player.isRunning());
        assertEquals(0.5f, player.time(), EPSILON);
        assertEquals(0.25f, alpha(), EPSILON);
        player.seek(1.5f);
        draw();
        assertEquals(0.75f, alpha(), EPSILON);
        player.play();
        player.setSpeed(2);
        clock.now = 5.25;
        draw();
        assertEquals(2, player.time(), EPSILON);
        assertEquals(1, alpha(), EPSILON);
        // Backwards: refused, speed kept
        player.setSpeed(-1);
        assertEquals(2, player.getSpeed(), EPSILON);
        assertEquals(1, logs.size());
        // Seek back: the pose of that time
        player.seek(0.2f);
        draw();
        assertEquals(0.1f, alpha(), EPSILON);
        player.restart();
        draw();
        assertEquals(0, alpha(), EPSILON);
    }

    @Test
    void withoutAutoplayThePoseOfTheFileUntilPlay() {
        load(FADE);
        player.setAutoplay(false);
        assertFalse(player.isRunning());
        clock.now = 3;
        draw();
        // The file: opacity 1
        assertEquals(1, alpha(), EPSILON);
        player.play();
        clock.now = 4;
        draw();
        assertEquals(0.5f, alpha(), EPSILON);
    }

    @Test
    void beginById() {
        load("<rect width='1' height='1'><animate id='go' attributeName='opacity' from='0' to='1' dur='1s'"
                + " begin='indefinite'/></rect>");
        draw();
        assertEquals(1, alpha(), EPSILON);
        clock.now = 2;
        player.begin("go");
        clock.now = 2.5;
        draw();
        assertEquals(0.5f, alpha(), EPSILON);
        player.end("go");
        draw();
        assertEquals(1, alpha(), EPSILON);
        player.begin("nothing");
        player.begin("nothing");
        assertEquals(1, logs.size(), logs.toString());
    }

    @Test
    void eventsInTheOrderOfTheirTimesAndAListenerThatThrows() {
        load("<rect width='1' height='1'><animate id='a' attributeName='opacity' from='0' to='1' dur='1s'"
                + " repeatCount='3'/><animate id='b' attributeName='opacity' to='0' begin='a.begin+1.5s'"
                + " dur='0.25s'/></rect>");
        List<String> events = new ArrayList<>();
        player.setListener(new ISVGAnimationListener() {
            @Override
            public void onBegin(SVGAnimation animation) {
                events.add("begin " + animation.id());
                if (animation.id().equals("b"))
                    throw new IllegalStateException("a listener that fails");
            }

            @Override
            public void onRepeat(SVGAnimation animation, int iteration) {
                events.add("repeat " + animation.id() + " " + iteration);
            }

            @Override
            public void onEnd(SVGAnimation animation) {
                events.add("end " + animation.id());
            }
        });
        draw();
        // A draw that passes several events tells them all, in order
        clock.now = 2.5;
        draw();
        clock.now = 4;
        draw();
        assertEquals(List.of("begin a", "repeat a 1", "begin b", "end b", "repeat a 2", "end a"), events);
        assertEquals(1, logs.size());
        assertEquals(ELogLevel.ERROR, logs.get(0).level());
        assertFalse(player.isRunning());
    }

    @Test
    void aFileWithoutAnimationsHasNothingToPlay() {
        load("<rect width='1' height='1'/>");
        assertFalse(player.hasAnimations());
        assertFalse(player.isRunning());
        assertNull(player.timelineState());
        assertEquals(0, registry.playerCount());
    }

    @Test
    void theRegistryHoldsEveryPlayerAtADebugTime() {
        load(FADE);
        draw();
        clock.now = 0.5;
        assertEquals(1, registry.holdAll(1.5f));
        draw();
        assertTrue(player.isPaused());
        assertEquals(0.75f, alpha(), EPSILON);
        clock.now = 9;
        draw();
        assertEquals(0.75f, alpha(), EPSILON);
        // A player made while the time is held follows it
        SVGAnimationPlayer other = new SVGAnimationPlayer(registry, () -> clock);
        other.setTimeline(SVGTimeline.of(geometry.document()));
        assertEquals(1.5f, other.time(), EPSILON);
        assertEquals(2, registry.resumeAll());
        assertFalse(player.isPaused());
        registry.beginFrame();
        registry.beginFrame();
        assertEquals(0, registry.lastFrameEvaluated());
        clock.now = 9.5;
        draw();
        registry.beginFrame();
        assertEquals(1, registry.lastFrameEvaluated());
    }

    // A listener that restarts the play at its end: applied once the time stops advancing, one loop per draw, no
    // endless loop
    @Test
    void aListenerThatRestartsAtTheEnd() {
        load("<rect width='1' height='1'><animate id='a' attributeName='opacity' from='0' to='1' dur='1s'/></rect>");
        List<String> events = new ArrayList<>();
        player.setListener(new ISVGAnimationListener() {
            @Override
            public void onBegin(SVGAnimation animation) {
                events.add("begin");
            }

            @Override
            public void onEnd(SVGAnimation animation) {
                events.add("end");
                player.restart();
                // A seek and an end asked meanwhile wait as well
                player.end("a");
            }
        });
        draw();
        clock.now = 1.5;
        draw();
        assertEquals(List.of("begin", "end", "begin", "end", "begin"), events.subList(0, 5));
        assertTrue(events.size() < 40, "bounded: " + events.size());
        assertEquals(0, player.time(), 1e-6f);
        clock.now = 2;
        draw();
    }

    // begin(id) before the document is read: kept until its timeline comes, at the time it was asked
    @Test
    void aBeginBeforeTheDocumentIsRead() {
        SVGTimeline[] read = {null};
        SVGAnimationPlayer waiting = new SVGAnimationPlayer(registry, () -> clock, () -> read[0]);
        waiting.begin("go");
        assertFalse(waiting.hasAnimations());
        assertTrue(logs.isEmpty(), "no WARNING while it loads: " + logs);
        geometry = new SVGGeometryBuilder().build(SVGTestAccess.readBody("<rect width='1' height='1'><animate"
                + " id='go' attributeName='opacity' from='0' to='1' dur='1s' begin='indefinite'/></rect>"), 0, "test");
        read[0] = SVGTimeline.of(geometry.document());
        assertTrue(waiting.hasAnimations());
        states.setAnimation(waiting.timelineState());
        waiting.frame(states, "test");
        clock.now = 0.5;
        states.setAnimation(waiting.timelineState());
        waiting.frame(states, "test");
        states.update(geometry, null);
        assertEquals(0.5f, alpha(), EPSILON);
        assertTrue(logs.isEmpty(), logs.toString());
    }

    // Once everything ended or froze, a draw evaluates nothing
    @Test
    void nothingIsEvaluatedOnceEverythingEnded() {
        load(FADE);
        draw();
        clock.now = 3;
        draw();
        assertEquals(1, alpha(), EPSILON);
        registry.beginFrame();
        clock.now = 4;
        draw();
        clock.now = 5;
        draw();
        registry.beginFrame();
        assertEquals(0, registry.lastFrameEvaluated());
        assertFalse(player.isRunning());
        // A seek evaluates again
        player.seek(1);
        draw();
        registry.beginFrame();
        assertEquals(1, registry.lastFrameEvaluated());
        assertEquals(0.5f, alpha(), EPSILON);
    }
}
