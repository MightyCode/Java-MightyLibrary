package io.github.mightycode.mightylib.resources.animation;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.algorithms.OutputCapture;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

// The play of a clip: directions, turns, events of every frame entered and the end, backwards (negative speed),
// playFor, setProgress, without allocation
@ExtendWith(BareEngineExtension.class)
class AnimationPlaybackTest {
    // Three frames of 0.25, 0.5 and 1 s (exact in binary), events e0, e1, e2
    private static final float D0 = 0.25f;
    private static final float D1 = 0.5f;
    private static final float D2 = 1f;
    private static final float TURN = D0 + D1 + D2;

    @TempDir
    Path folder;

    private AnimationResources resources;
    private final List<String> heard = new ArrayList<>();
    private final IAnimationListener recorder = new IAnimationListener() {
        @Override
        public void onAnimationEvent(Animation animation, String event, int frame) {
            assertEquals("e" + frame, event, "the event of the frame entered");
            heard.add(event);
        }

        @Override
        public void onAnimationEnd(Animation animation) {
            heard.add("end");
        }
    };

    private static String three(String name, String direction, int repeat) {
        return "\"" + name + "\": {\"direction\": \"" + direction + "\", \"repeat\": " + repeat + ", \"frames\": ["
                + "{\"rect\": [0, 0, 8, 8], \"duration\": " + D0 + ", \"events\": [\"e0\"]},"
                + "{\"rect\": [8, 0, 8, 8], \"duration\": " + D1 + ", \"events\": [\"e1\"]},"
                + "{\"rect\": [16, 0, 8, 8], \"duration\": " + D2 + ", \"events\": [\"e2\"]}]}";
    }

    private static String frames(String name, String direction, int repeat, int count) {
        StringBuilder clip = new StringBuilder("\"" + name + "\": {\"direction\": \"" + direction + "\", \"repeat\": "
                + repeat + ", \"frames\": [");
        for (int i = 0; i < count; ++i)
            clip.append(i == 0 ? "" : ",").append("{\"rect\": [").append(8 * i)
                    .append(", 8, 8, 8], \"duration\": 0.5, \"events\": [\"e").append(i).append("\"]}");
        return clip.append("]}").toString();
    }

    @BeforeEach
    void setUp() throws IOException, InterruptedException {
        resources = AnimationResources.create(folder, String.join(",",
                three("forward1", "forward", 1), three("forward3", "forward", 3), three("loop", "forward", 0),
                three("reverse1", "reverse", 1), three("pingpong1", "pingpong", 1), three("pingpong3", "pingpong", 3),
                three("pingpongReverse1", "pingpong_reverse", 1), three("reverseLoop", "reverse", 0),
                three("pingpongLoop", "pingpong", 0),
                frames("oneForward", "forward", 1, 1), frames("oneReverse", "reverse", 1, 1),
                frames("onePingpong", "pingpong", 1, 1), frames("onePingpongLoop", "pingpong", 0, 1),
                frames("twoPingpong", "pingpong", 1, 2))).load();
    }

    private Animation play(String clip) {
        Animation animation = resources.animation(clip);
        animation.setListener(recorder);
        return animation;
    }

    // The events heard while the whole clip plays in one long update
    private List<String> wholePlay(String clip) {
        heard.clear();
        Animation animation = play(clip);
        animation.update(1000f);
        assertTrue(animation.isAnimationFinished(), clip + " ends");
        return new ArrayList<>(heard);
    }

    @Test
    void eachDirectionOnThreeFrames() {
        assertEquals(List.of("e0", "e1", "e2", "end"), wholePlay("forward1"));
        assertEquals(List.of("e2", "e1", "e0", "end"), wholePlay("reverse1"));
        // A ping-pong never plays the frame of an end twice in a row, and ends where it started
        assertEquals(List.of("e0", "e1", "e2", "e1", "e0", "end"), wholePlay("pingpong1"));
        assertEquals(List.of("e2", "e1", "e0", "e1", "e2", "end"), wholePlay("pingpongReverse1"));
    }

    @Test
    void eachDirectionOnOneFrame() {
        assertEquals(List.of("e0", "end"), wholePlay("oneForward"));
        assertEquals(List.of("e0", "end"), wholePlay("oneReverse"));
        assertEquals(List.of("e0", "end"), wholePlay("onePingpong"));
        assertEquals(List.of("e0", "e1", "e0", "end"), wholePlay("twoPingpong"));
    }

    @Test
    void theRepeatCountsTheTurns() {
        assertEquals(List.of("e0", "e1", "e2", "e0", "e1", "e2", "e0", "e1", "e2", "end"), wholePlay("forward3"));
        assertEquals(List.of("e0", "e1", "e2", "e1", "e0", "e1", "e2", "e1", "e0", "e1", "e2", "e1", "e0", "end"),
                wholePlay("pingpong3"));
    }

    @Test
    void theReverseStartsOnTheLastFrame() {
        Animation animation = play("reverse1");
        assertEquals(2, animation.getCurrentFrame());
        animation.update(D2);
        assertEquals(1, animation.getCurrentFrame());
    }

    @Test
    void theEndKeepsTheLastFrameOfThePlay() {
        Animation animation = play("forward1");
        animation.update(TURN - 0.125f);
        assertFalse(animation.isAnimationFinished());
        animation.update(0.125f);
        assertTrue(animation.isAnimationFinished());
        assertEquals(2, animation.getCurrentFrame());
        assertEquals(1f, animation.progress(), 1e-6f);

        Animation pingPong = play("pingpong1");
        pingPong.update(100f);
        assertEquals(0, pingPong.getCurrentFrame(), "back to the start");
    }

    // A long update crosses several turns: every frame entered sends its events, in order, the first one at each turn
    @Test
    void aLongStepSendsEveryEventInOrder() {
        Animation loop = play("loop");
        heard.clear();
        loop.update(2 * TURN);
        assertEquals(List.of("e0", "e1", "e2", "e0", "e1", "e2", "e0"), heard);
        assertFalse(loop.isAnimationFinished());
        assertEquals(0, loop.getTurn(), "a loop counts no turn");

        heard.clear();
        Animation reverse = play("reverseLoop");
        reverse.update(TURN);
        assertEquals(List.of("e2", "e1", "e0", "e2"), heard);

        heard.clear();
        Animation pingPong = play("pingpongLoop");
        pingPong.update(D0 + D1 + D2 + D1);
        assertEquals(List.of("e0", "e1", "e2", "e1", "e0"), heard);

        heard.clear();
        Animation one = play("onePingpongLoop");
        one.update(1.5f);
        assertEquals(List.of("e0", "e0", "e0", "e0"), heard);
    }

    @Test
    void theFirstFrameIsHeardAtTheFirstUpdateAndAfterARestart() {
        Animation animation = play("forward1");
        assertTrue(heard.isEmpty(), "events during update only");
        animation.update(0f);
        assertEquals(List.of("e0"), heard);
        animation.update(0f);
        assertEquals(List.of("e0"), heard, "once");

        animation.restart();
        animation.update(0f);
        assertEquals(List.of("e0", "e0"), heard);
    }

    @Test
    void theEndIsHeardOnce() {
        Animation animation = play("oneForward");
        animation.update(10f);
        animation.update(10f);
        assertEquals(List.of("e0", "end"), heard);
    }

    @Test
    void aListenerThatThrowsIsAnErrorAndThePlayGoesOn() {
        Animation animation = play("forward1");
        animation.setListener(new IAnimationListener() {
            @Override
            public void onAnimationEvent(Animation played, String event, int frame) {
                if (event.equals("e1"))
                    throw new IllegalStateException("boom");
                heard.add(event);
            }
        });

        List<LogEntry> errors = new CopyOnWriteArrayList<>();
        ILogListener listener = entry -> {
            if (entry.level() == ELogLevel.ERROR)
                errors.add(entry);
        };
        Logger.AddListener(listener);
        try {
            OutputCapture.errorsOf(() -> animation.update(TURN));
        } finally {
            Logger.RemoveListener(listener);
        }

        assertEquals(List.of("e0", "e2"), heard);
        assertEquals(1, errors.size());
        assertTrue(errors.get(0).message().contains("e1"), errors.get(0).message());
        assertTrue(animation.isAnimationFinished());
    }

    @Test
    void aSpeedThatIsNotAFiniteNumberIsRefused() {
        Animation animation = play("forward1");
        assertThrows(IllegalArgumentException.class, () -> animation.setAnimationSpeed(Float.NaN));
        assertThrows(IllegalArgumentException.class,
                () -> animation.setAnimationSpeed(Float.NEGATIVE_INFINITY));
        assertThrows(IllegalArgumentException.class,
                () -> animation.setAnimationSpeed(Float.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class, () -> animation.setTimeScale(-1f));
        assertThrows(IllegalArgumentException.class, () -> animation.playFor(0f));
        assertEquals(1f, animation.getAnimationSpeed());
        // Speed 0: a pause
        animation.setAnimationSpeed(0f);
        animation.update(10f);
        assertEquals(0, animation.getCurrentFrame());
    }

    @Test
    void playForLastsExactlyThatTime() {
        Animation animation = play("forward1");
        animation.update(D0);
        animation.playFor(2 * TURN);
        assertEquals(0, animation.getCurrentFrame(), "restarted");
        assertEquals(0.5f, animation.getTimeScale());

        animation.update(2 * TURN - 0.5f);
        assertFalse(animation.isAnimationFinished());
        animation.update(0.5f);
        assertTrue(animation.isAnimationFinished());

        // The speed multiplies apart
        animation.setAnimationSpeed(2f);
        animation.playFor(2 * TURN);
        animation.update(TURN);
        assertTrue(animation.isAnimationFinished());

        // Three turns of a ping-pong and the frame back: its play duration
        Animation pingPong = play("pingpong3");
        float playDuration = pingPong.clipPlayed().playDuration();
        assertEquals(3 * (TURN + D1) + D0, playDuration, 1e-6f);
        pingPong.playFor(1f);
        pingPong.update(0.999f);
        assertFalse(pingPong.isAnimationFinished());
        pingPong.update(0.002f);
        assertTrue(pingPong.isAnimationFinished());
    }

    @Test
    void setProgressChoosesTheFrameByTheDurations() {
        Animation animation = play("forward1");
        // 0.3 of 1.75 s = 0.525 s: in the second frame (0.25 to 0.75)
        animation.setProgress(0.3f);
        assertEquals(1, animation.getCurrentFrame());
        assertEquals(0.3f, animation.progress(), 1e-6f);
        animation.setProgress(0.5f);
        assertEquals(2, animation.getCurrentFrame());
        animation.setProgress(0f);
        assertEquals(0, animation.getCurrentFrame());
        assertFalse(animation.isAnimationFinished());
        animation.setProgress(1f);
        assertTrue(animation.isAnimationFinished());
        assertEquals(2, animation.getCurrentFrame());
        animation.setProgress(2f);
        assertEquals(1f, animation.progress(), 1e-6f, "bounded");
        assertTrue(heard.isEmpty(), "no event without the option");

        Animation reverse = play("reverse1");
        reverse.setProgress(0.1f);
        assertEquals(2, reverse.getCurrentFrame());

        Animation loop = play("loop");
        loop.setProgress(0.5f);
        assertEquals(2, loop.getCurrentFrame());

        // The turns of a clip that ends: half of three turns, 0.875 s in the second turn (the third frame)
        Animation thrice = play("forward3");
        thrice.setProgress(0.5f);
        assertEquals(1, thrice.getTurn());
        assertEquals(2, thrice.getCurrentFrame());
    }

    @Test
    void setProgressWithEventsSendsTheFramesCrossedForwardOnly() {
        Animation animation = play("forward1");
        animation.setProgress(0.5f, true);
        assertEquals(List.of("e0", "e1", "e2"), heard);

        heard.clear();
        animation.setProgress(0.1f, true);
        assertTrue(heard.isEmpty(), "never when going back");
        assertEquals(0, animation.getCurrentFrame());

        animation.setProgress(1f, true);
        assertEquals(List.of("e1", "e2", "end"), heard);
    }

    @Test
    void setFrameSendsTheEventsOfTheFrameWithTheOption() {
        Animation animation = play("forward1");
        animation.setFrame(1);
        animation.update(0f);
        assertTrue(heard.isEmpty(), "the start is replaced by the frame chosen");

        animation.setFrame(2, true);
        assertEquals(List.of("e2"), heard);
    }

    // Backwards from the middle of a frame: the time of the frame first, then the previous frame entered at its end
    @Test
    void aNegativeSpeedGoesBackFromTheCurrentPoint() {
        Animation animation = play("forward1");
        animation.update(D0 + 0.25f);
        assertEquals(1, animation.getCurrentFrame());
        heard.clear();

        animation.setAnimationSpeed(-1f);
        animation.update(0.125f);
        assertEquals(1, animation.getCurrentFrame());
        assertTrue(heard.isEmpty(), "still in the frame");
        animation.update(0.25f);
        assertEquals(0, animation.getCurrentFrame());
        assertEquals(List.of("e0"), heard, "the frame entered going back");
        assertEquals(0.125f / TURN, animation.progress(), 1e-6f, "at the end of the frame, less the time left");
        assertFalse(animation.isAnimationFinished());
    }

    @Test
    void aLoopGoesBackFromItsFirstFrameToItsLast() {
        Animation loop = play("loop");
        loop.setAnimationSpeed(-1f);
        loop.update(0.125f);
        assertEquals(2, loop.getCurrentFrame());
        loop.update(D2 + D1);
        assertEquals(List.of("e0", "e2", "e1", "e0"), heard, "the first frame, then those entered going back");
        assertEquals(0, loop.getCurrentFrame());
        assertEquals(0, loop.getTurn());
        assertFalse(loop.isAnimationFinished(), "a loop never ends");
    }

    // A clip that ends stops at the start of its first frame: the end, heard once, every turn gone back on the way
    @Test
    void aClipThatEndsStopsAtTheStartOfItsFirstFrame() {
        Animation animation = play("forward3");
        animation.update(TURN + D0 + 0.25f);
        assertEquals(1, animation.getTurn());
        heard.clear();

        animation.setAnimationSpeed(-2f);
        animation.update(50f);
        assertEquals(List.of("e0", "e2", "e1", "e0", "end"), heard);
        assertTrue(animation.isAnimationFinished());
        assertEquals(0, animation.getCurrentFrame());
        assertEquals(0, animation.getTurn());
        assertEquals(0f, animation.progress());
        animation.update(10f);
        assertEquals(5, heard.size(), "the end is heard once");
        animation.update(0f);
        assertTrue(animation.isAnimationFinished(), "a pause keeps the end");
        animation.update(10f);
        assertEquals(5, heard.size(), "the end is heard once, after a pause too");
    }

    // A ping-pong goes back over its sequence: from its last step (the first frame again) to its first one
    @Test
    void aPingPongGoesBackOverItsSequence() {
        Animation pingPong = play("pingpong1");
        pingPong.update(100f);
        heard.clear();

        pingPong.setAnimationSpeed(-1f);
        pingPong.update(100f);
        assertEquals(List.of("e1", "e2", "e1", "e0", "end"), heard);
        assertTrue(pingPong.isAnimationFinished());
        assertEquals(0, pingPong.getCurrentFrame());
    }

    // Positive again: on from the current point; a clip finished at one end goes on the other way
    @Test
    void theDirectionChangesFromTheCurrentPoint() {
        Animation animation = play("forward1");
        animation.update(D0 + D1 + 0.5f);
        animation.setAnimationSpeed(-1f);
        animation.update(0.75f);
        assertEquals(1, animation.getCurrentFrame());
        animation.setAnimationSpeed(1f);
        animation.update(0.25f);
        assertEquals(2, animation.getCurrentFrame());
        assertEquals(List.of("e0", "e1", "e2", "e1", "e2"), heard);

        animation.update(100f);
        assertTrue(animation.isAnimationFinished());
        animation.setAnimationSpeed(-1f);
        animation.update(0.5f);
        assertFalse(animation.isAnimationFinished(), "on again backwards");
        assertEquals(2, animation.getCurrentFrame());
        animation.update(100f);
        assertTrue(animation.isAnimationFinished());
        assertEquals(0f, animation.progress());
        animation.setAnimationSpeed(1f);
        animation.update(0.125f);
        assertFalse(animation.isAnimationFinished(), "on again forward");
        assertEquals(0, animation.getCurrentFrame());
    }

    @Test
    void playingAllocatesNothing() {
        int[] events = new int[1];
        Animation animation = resources.animation("pingpongLoop");
        animation.setListener((played, event, frame) -> ++events[0]);
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i) {
                animation.update(0.3f);
                animation.lateUpdate();
                animation.progress();
                animation.setProgress(0.4f, true);
            }
        }, 2000);
        assertTrue(events[0] > 0);

        Animation backwards = resources.animation("pingpong3");
        backwards.setAnimationSpeed(-1f);
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i) {
                backwards.setProgress(0.9f);
                backwards.update(0.3f);
                backwards.update(10f);
                backwards.lateUpdate();
            }
        }, 2000);
    }
}
