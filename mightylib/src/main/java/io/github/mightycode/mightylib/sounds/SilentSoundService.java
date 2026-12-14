package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.utils.math.KeyTreeNode;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The sound without device (no OpenAL call): the sources exist and keep their settings and state, nothing is heard; the
 * gain tree is the real one. A sound that is not owned ends at once (deleted the tick after it played). Used when no
 * device can be opened, or with -Dmightylib.sound=silent.
 */
public final class SilentSoundService implements ISoundService {
    private final List<SilentSoundSource> sources = new ArrayList<>();
    private final SilentSoundListener listener = new SilentSoundListener();
    private final GainTree gainTree;
    private final GameTimeSounds gameTime;
    // Buffers are names only: never 0 (no buffer)
    private int lastBuffer;

    // The content of the gain tree file, null for no gain node
    public SilentSoundService(JSONObject gainTree) {
        this.gainTree = new GainTree(gainTree);
        gameTime = new GameTimeSounds(this.gainTree);
    }

    @Override
    public SilentSoundSource createSoundSource(SoundSourceCreationInfo creationInfo) {
        SoundSourceCreationInfo info = creationInfo.copy();
        info.startTimer();
        SilentSoundSource source = new SilentSoundSource(info);
        sources.add(source);
        return source;
    }

    /**
     * The sources of the nodes that follow the time of the game follow its pause, then the waiting sources move by the
     * real duration of the last tick of the engine of the current thread.
     */
    @Override
    public void lateUpdate() {
        followGameTime(Engine.current().time().game().isPaused());
        lateUpdate(GameTime.RealDeltaTime());
    }

    /** The waiting sources move by this time, in seconds: a source starts once its delay is passed. */
    public void lateUpdate(float seconds) {
        // The ended ones first: a sound that is not owned is seen playing during one tick
        for (int i = sources.size() - 1; i >= 0; --i) {
            SilentSoundSource source = sources.get(i);
            if (source.isReleased() || (!source.isOwned() && source.hadPlayed()))
                sources.remove(i);
        }

        for (SilentSoundSource source : sources) {
            if (source.waiting == null || gameTime.holds(source))
                continue;

            source.waiting.updateTimer(seconds);
            if (source.waiting.isTimerFinished())
                source.start(gainTree.gain(source.getGainNodeName()));
        }
    }

    /** Nothing: no sound is heard. */
    @Override
    public void playOnce(SoundData sound, String gainNode, float volume) {
        // Silent: nothing to play
    }

    @Override
    public SilentSoundListener getListener() {
        return listener;
    }

    @Override
    public List<SilentSoundSource> getSources() {
        return Collections.unmodifiableList(sources);
    }

    @Override
    public List<KeyTreeNode<String, Float>> getGainNodes() {
        return gainTree.nodes();
    }

    @Override
    public float getNodeGain(String name) {
        return gainTree.gain(name);
    }

    @Override
    public boolean changeGain(String name, float value) {
        if (!gainTree.change(name, value))
            return false;

        for (SilentSoundSource source : sources)
            source.setGain(source.getSelfGain(), gainTree.gain(source.getGainNodeName()));

        return true;
    }


    @Override
    public boolean setNodeFollowsGameTime(String name, boolean follows) {
        return gameTime.set(name, follows);
    }

    @Override
    public boolean nodeFollowsGameTime(String name) {
        return gameTime.follows(name);
    }

    // The pause of the time of the game at this tick: the sources of the nodes that follow it pause or play on
    void followGameTime(boolean gamePaused) {
        gameTime.update(gamePaused, sources);
    }

    @Override
    public void printGainTree() {
        gainTree.print();
    }

    // The waiting sources are never created
    @Override
    public void clearAwaitedSong() {
        sources.removeIf(source -> source.waiting != null);
    }

    @Override
    public int createBuffer(SoundLoadInfo info) {
        return ++lastBuffer;
    }

    @Override
    public void deleteBuffer(int bufferId) {
        // Nothing holds it
    }

    @Override
    public void unload() {
        sources.clear();
        gameTime.clear();
    }
}
