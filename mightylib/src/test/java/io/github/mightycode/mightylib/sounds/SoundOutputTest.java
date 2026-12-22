package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static io.github.mightycode.mightylib.sounds.SoundBench.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * The sound output that changes: the callback of the process and its flags, when a device opens the default output again,
 * and the sounds whose voices the change cut. Fakes in place of OpenAL.
 */
@ExtendWith(BareEngineExtension.class)
class SoundOutputTest {
    private static final float TICK = 1f / 64;

    @TempDir
    Path folder;

    private final List<LogEntry> warnings = new CopyOnWriteArrayList<>();
    private final ILogListener listener = entry -> {
        if (entry.level().compareTo(ELogLevel.WARNING) >= 0 && Logger.CATEGORY_SOUND.equals(entry.category()))
            warnings.add(entry);
    };

    @BeforeEach
    void listen() {
        Logger.AddListener(listener);
    }

    @AfterEach
    void stopListening() {
        Logger.RemoveListener(listener);
    }

    private static final class FakeHook implements OutputEvents.IHook {
        OutputEvents.IDispatcher dispatcher;
        int installs;

        @Override
        public void install(OutputEvents.IDispatcher dispatcher) {
            assertNull(this.dispatcher);
            this.dispatcher = dispatcher;
            ++installs;
        }

        @Override
        public void uninstall() {
            dispatcher = null;
        }
    }

    private static final class FakeOutput implements OutputFollower.IOutput {
        boolean connected = true;
        boolean canReopen = true;
        boolean refuses;
        int reopened;

        @Override
        public boolean isConnected() { return connected; }

        @Override
        public boolean canReopen() { return canReopen; }

        @Override
        public boolean reopen() {
            ++reopened;
            if (!refuses)
                connected = true;
            return !refuses;
        }
    }

    private final FakeHook hook = new FakeHook();
    private final OutputEvents events = new OutputEvents(hook);
    private final FakeOutput output = new FakeOutput();

    // ---- Events ----

    @Test
    void oneCallbackServesEveryDeviceUntilTheLast() {
        OutputEvents.Flags first = events.follow();
        OutputEvents.Flags second = events.follow();
        assertEquals(1, hook.installs);
        hook.dispatcher.changed(true);
        hook.dispatcher.changed(true);
        assertTrue(first.takeDefaultOutput());
        assertFalse(first.takeDefaultOutput(), "several events, one flag");
        assertFalse(first.takeOutputs());
        assertTrue(second.takeDefaultOutput());

        events.leave(first);
        events.leave(first);
        hook.dispatcher.changed(false);
        assertFalse(first.takeOutputs());
        assertTrue(second.takeOutputs());
        events.leave(second);
        assertNull(hook.dispatcher);
        events.follow();
        assertEquals(2, hook.installs);
    }

    // ---- Opening the output again ----

    @Test
    void anotherDefaultOutputIsOpenedOncePerTick() {
        OutputFollower follower = new OutputFollower(output, events.follow());
        follower.update(TICK);
        assertEquals(0, output.reopened);
        hook.dispatcher.changed(true);
        hook.dispatcher.changed(false);
        hook.dispatcher.changed(true);
        follower.update(TICK);
        assertEquals(1, output.reopened);
        follower.update(TICK);
        assertEquals(1, output.reopened);
        // An output that is not the one in use
        hook.dispatcher.changed(false);
        follower.update(TICK);
        assertEquals(1, output.reopened);
        assertEquals(List.of(), warnings);
    }

    @Test
    void aLostOutputIsSeenWithoutEvent() {
        OutputFollower follower = new OutputFollower(output, null);
        output.connected = false;
        follower.update(OutputFollower.CHECK_PERIOD / 2);
        assertEquals(0, output.reopened, "looked for once per period");
        follower.update(OutputFollower.CHECK_PERIOD / 2);
        assertEquals(1, output.reopened);
        assertTrue(follower.isConnected());
    }

    @Test
    void aRefusedOpeningIsReportedOnceAndTriedAtTheNextEvent() {
        OutputFollower follower = new OutputFollower(output, events.follow());
        output.connected = false;
        output.refuses = true;
        hook.dispatcher.changed(false);
        follower.update(TICK);
        assertFalse(follower.isConnected());
        assertEquals(1, output.reopened);
        follower.update(OutputFollower.CHECK_PERIOD);
        assertEquals(1, output.reopened, "no event");
        hook.dispatcher.changed(true);
        follower.update(TICK);
        assertEquals(2, output.reopened);
        assertEquals(1, warnings.size(), warnings.toString());

        output.refuses = false;
        hook.dispatcher.changed(false);
        follower.update(TICK);
        assertTrue(follower.isConnected());
        assertEquals(3, output.reopened);
    }

    @Test
    void aRefusedOpeningIsTriedAgainAtEachCheckWithoutEvent() {
        OutputFollower follower = new OutputFollower(output, null);
        output.connected = false;
        output.refuses = true;
        follower.update(OutputFollower.CHECK_PERIOD);
        follower.update(TICK);
        assertEquals(1, output.reopened);
        follower.update(OutputFollower.CHECK_PERIOD);
        assertEquals(2, output.reopened);
        assertEquals(1, warnings.size(), warnings.toString());

        output.refuses = false;
        follower.update(OutputFollower.CHECK_PERIOD);
        assertTrue(follower.isConnected());
        follower.update(OutputFollower.CHECK_PERIOD);
        assertEquals(3, output.reopened, "nothing more once the output is back");
    }

    @Test
    void withoutTheExtensionTheLossIsReportedOnce() {
        output.canReopen = false;
        OutputFollower follower = new OutputFollower(output, events.follow());
        hook.dispatcher.changed(true);
        follower.update(TICK);
        assertEquals(List.of(), warnings, "still connected");
        output.connected = false;
        follower.update(OutputFollower.CHECK_PERIOD);
        follower.update(OutputFollower.CHECK_PERIOD);
        assertFalse(follower.isConnected());
        assertEquals(0, output.reopened);
        assertEquals(1, warnings.size());
    }

    // ---- The sounds ----

    @Test
    void theSoundsWhoseVoicesAreCutGoOnAtTheirPosition() throws IOException {
        try (SoundBench bench = new SoundBench(folder, 4)) {
            ISound music = bench.service.play(settings(LONG).loop());
            ISound talk = bench.service.play(settings(LONG).pitch(2));
            ISound ending = bench.service.play(settings(SECOND));
            bench.service.playOnce(bench.data(LONG), PLAIN, 1);
            bench.tick(TICK);
            bench.tick(0.9375f);
            bench.device.cut();
            bench.tick(0.0625f);
            assertEquals(ESoundState.ENDED, ending.state(), "it was at its end");
            assertEquals(1, music.playedSeconds());
            assertEquals(2, talk.playedSeconds());
            assertFalse(music.isVirtual());
            assertFalse(talk.isVirtual());
            assertEquals(3, bench.service.getUsedVoices(), "the sound played once too");
            assertEquals(0, bench.service.getDroppedSounds());
            bench.tick(1);
            assertEquals(2, music.playedSeconds());
            assertEquals(4, talk.playedSeconds());
        }
    }

    // A loading within the tick: the voice played on meanwhile, up to its end
    @Test
    void aLongTickIsNotACut() throws Exception {
        try (SoundBench bench = new SoundBench(folder, 4)) {
            ISound sound = bench.service.play(settings(SECOND));
            bench.tick(TICK);
            bench.tick(0.5f);
            Thread.sleep(300);
            bench.device.cut();
            bench.tick(TICK);
            assertEquals(ESoundState.ENDED, sound.state());
        }
    }

    @Test
    void withoutOutputTheTimeOfTheSoundsGoesOn() throws IOException {
        try (SoundBench bench = new SoundBench(folder, 4)) {
            ISound music = bench.service.play(settings(LONG));
            ISound shot = bench.service.play(settings(SHORT));
            bench.tick(TICK);
            bench.device.cut();
            bench.device.connected = false;
            int plays = bench.device.plays;
            bench.tick(0.25f);
            bench.service.playOnce(bench.data(SHORT), PLAIN, 1);
            bench.tick(0.25f);
            assertTrue(music.isVirtual());
            assertEquals(ESoundState.ENDED, shot.state());
            assertEquals(0, bench.service.getUsedVoices());
            bench.tick(0.5f);
            assertEquals(plays, bench.device.plays);
            assertEquals(0, bench.service.getDroppedSounds());

            bench.device.connected = true;
            bench.tick(0.5f);
            assertFalse(music.isVirtual());
            assertEquals(1.5f, music.playedSeconds());
            assertEquals(1, bench.service.getUsedVoices(), "the sound played once ended meanwhile");
        }
    }
}
