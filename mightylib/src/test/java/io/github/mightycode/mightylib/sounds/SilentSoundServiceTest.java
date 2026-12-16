package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.TestFiles;
import org.joml.Vector3f;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;

import static org.junit.jupiter.api.Assertions.*;

// The sound without device: sources, their life, the gain tree
class SilentSoundServiceTest {
    // The time of one tick, given to the services
    private static final float TICK = 1f / 60f;

    private static final JSONObject GAIN_TREE = readGainTree();

    private static JSONObject readGainTree() {
        try {
            return new JSONObject(Files.readString(TestFiles.path("sounds/sounds.gaintree")));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static SoundSourceCreationInfo info(String name, boolean owned) {
        SoundSourceCreationInfo info = new SoundSourceCreationInfo();
        info.name = name;
        info.owned = owned;
        info.gain = 0.5f;
        info.gainNode = "noise";
        info.position = new Vector3f(1, 2, 3);
        return info;
    }

    @Test
    void aSourceWaitsForTheUpdateThenKeepsItsSettings() {
        SilentSoundService service = new SilentSoundService(GAIN_TREE);
        ISoundSource source = service.createSoundSource(info("music", true));
        assertFalse(source.isReady());
        assertEquals("waiting", source.state());
        assertEquals(new Vector3f(), source.getPosition());

        service.lateUpdate(TICK);
        assertTrue(source.isReady());
        assertEquals("playing", source.state());
        assertEquals(new Vector3f(1, 2, 3), source.getPosition());
        // 0.5 * noise 0.7 * global 0.7
        assertEquals(0.5f * 0.7f * 0.7f, source.getFinalGain(), 1e-6);

        source.pause();
        assertTrue(source.inPause());
        source.stop();
        assertTrue(source.isStopped());
    }

    @Test
    void anOwnedSourceLivesUntilReleasedTheOthersEndAtOnce() {
        SilentSoundService service = new SilentSoundService(null);
        ISoundSource owned = service.createSoundSource(info("music", true));
        ISoundSource shot = service.createSoundSource(info("shot", false));

        service.lateUpdate(TICK);
        assertEquals(2, service.getSources().size());
        service.lateUpdate(TICK);
        assertEquals(1, service.getSources().size());
        assertSame(owned, service.getSources().get(0));
        assertTrue(shot.isPlaying());

        owned.release();
        assertEquals("released", owned.state());
        service.lateUpdate(TICK);
        assertTrue(service.getSources().isEmpty());
    }

    @Test
    void clearAwaitedSongForgetsTheWaitingSources() {
        SilentSoundService service = new SilentSoundService(null);
        ISoundSource playing = service.createSoundSource(info("music", true));
        service.lateUpdate(TICK);
        SoundSourceCreationInfo delayed = info("later", true);
        delayed.delay = 10;
        service.createSoundSource(delayed);

        service.clearAwaitedSong();
        assertEquals(1, service.getSources().size());
        assertSame(playing, service.getSources().get(0));
    }

    @Test
    void changeGainUpdatesTheSourcesAndRefusesAnUnknownNode() {
        SilentSoundService service = new SilentSoundService(GAIN_TREE);
        ISoundSource source = service.createSoundSource(info("music", true));
        service.lateUpdate(TICK);

        assertFalse(service.changeGain("absent", 0.5f));
        assertFalse(service.changeGain("noise", 0.7f));
        assertTrue(service.changeGain("global", 2f));
        assertEquals(1f, service.getNodeGain("global"));
        assertEquals(0.5f * 0.7f, source.getFinalGain(), 1e-6);
        assertEquals(1f, service.getNodeGain("absent"));
        assertEquals(3, service.getGainNodes().size());
    }

    @Test
    void buffersAreNamesOnlyAndUnloadDeletesTheSources() {
        SilentSoundService service = new SilentSoundService(null);
        int first = service.createBuffer(null);
        assertTrue(first > 0);
        assertNotEquals(first, service.createBuffer(null));
        service.deleteBuffer(first);

        service.createSoundSource(info("music", true));
        service.unload();
        assertTrue(service.getSources().isEmpty());
        assertTrue(service.getGainNodes().isEmpty());
    }

    private static SoundSourceCreationInfo under(String node) {
        SoundSourceCreationInfo info = info(node + "-sound", true);
        info.gainNode = node;
        return info;
    }

    // The sources under a node that follows the time of the game pause with it; the music goes on
    @Test
    void theSourcesOfTheNodesThatFollowTheGamePauseWithIt() {
        SilentSoundService service = new SilentSoundService(GAIN_TREE);
        assertTrue(service.setNodeFollowsGameTime("noise", true));
        assertFalse(service.setNodeFollowsGameTime("unknown", true));
        assertTrue(service.nodeFollowsGameTime("noise"));
        assertFalse(service.nodeFollowsGameTime("music"));
        assertFalse(service.nodeFollowsGameTime("global"));

        ISoundSource noise = service.createSoundSource(under("noise"));
        ISoundSource music = service.createSoundSource(under("music"));
        ISoundSource stopped = service.createSoundSource(under("noise"));
        service.lateUpdate(TICK);
        stopped.pause();

        service.followGameTime(true);
        assertTrue(noise.inPause());
        assertTrue(music.isPlaying());
        // Already seen: nothing changes at the next ticks of the pause
        service.followGameTime(true);
        assertTrue(noise.inPause());

        // A sound started during the pause plays
        ISoundSource started = service.createSoundSource(under("noise"));
        service.lateUpdate(TICK);
        assertTrue(started.isPlaying());

        service.followGameTime(false);
        assertTrue(noise.isPlaying());
        assertTrue(stopped.inPause(), "only the sources the pause stopped play on");
    }

    // The node of a parent: its descendants follow
    @Test
    void aNodeLeadsItsDescendants() {
        SilentSoundService service = new SilentSoundService(GAIN_TREE);
        service.setNodeFollowsGameTime("global", true);
        assertTrue(service.nodeFollowsGameTime("music"));
        ISoundSource music = service.createSoundSource(under("music"));
        service.lateUpdate(TICK);
        service.followGameTime(true);
        assertTrue(music.inPause());

        service.setNodeFollowsGameTime("global", false);
        assertFalse(service.nodeFollowsGameTime("music"));
        service.followGameTime(false);
        assertTrue(music.isPlaying(), "paused by the pause, played on by its end");
    }

    // A source deleted during the pause is not played on
    @Test
    void aSourceReleasedInThePauseStaysStopped() {
        SilentSoundService service = new SilentSoundService(GAIN_TREE);
        service.setNodeFollowsGameTime("noise", true);
        ISoundSource noise = service.createSoundSource(under("noise"));
        service.lateUpdate(TICK);
        service.followGameTime(true);
        noise.release();
        service.lateUpdate(TICK);
        service.followGameTime(false);
        assertFalse(noise.isPlaying());
    }

    // A sound waiting for its delay when the game pauses starts after the pause, not during it; one waiting under a
    // node that does not follow the game, or started during the pause, keeps its delay
    @Test
    void theDelayOfAWaitingSourceStopsWithThePause() {
        SilentSoundService service = new SilentSoundService(GAIN_TREE);
        service.setNodeFollowsGameTime("noise", true);
        SoundSourceCreationInfo noiseInfo = under("noise");
        noiseInfo.delay = 0.5f;
        SoundSourceCreationInfo musicInfo = under("music");
        musicInfo.delay = 0.5f;
        ISoundSource noise = service.createSoundSource(noiseInfo);
        ISoundSource music = service.createSoundSource(musicInfo);
        service.lateUpdate(TICK);

        service.followGameTime(true);
        SoundSourceCreationInfo startedInfo = under("noise");
        startedInfo.delay = 0.5f;
        ISoundSource started = service.createSoundSource(startedInfo);
        service.lateUpdate(1f);
        assertEquals("waiting", noise.state(), "held by the pause");
        assertTrue(music.isPlaying());
        assertTrue(started.isPlaying(), "a sound started during the pause plays");

        service.followGameTime(false);
        service.lateUpdate(0.5f);
        assertTrue(noise.isPlaying());
    }
}
