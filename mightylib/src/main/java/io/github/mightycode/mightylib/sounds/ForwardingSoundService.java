package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.graphics.debug.DebugDraw2D;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.utils.math.KeyTreeNode;

import java.util.List;
import java.util.Objects;

/**
 * A sound service around another one, to see or change some of its calls: subtitles, a log of the sounds, a volume
 * decided by the game. Every call goes to the service it wraps; a subclass overrides those it needs and calls
 * {@code super}. Installed by {@code registry.services().wrap(EngineServices.SOUND, (engine, sound) -> new
 * Captions(sound))}: it then hears the sounds of the game, of the scripts, of the maps and of the musics.
 * <p>
 * The short forms of {@link ISoundService} (its {@code default} methods) call the complete ones of this object: every
 * sound goes through {@link #play(SoundSettings)}, the three complete {@code playOnce} and, for the musics,
 * {@link #playTogether}. A phase that is overridden ({@link #lateUpdate}, {@link #unload}...) calls {@code super}, or
 * the wrapped service stops working.
 */
public abstract class ForwardingSoundService implements ISoundService {
    private final ISoundService wrapped;

    protected ForwardingSoundService(ISoundService wrapped) {
        this.wrapped = Objects.requireNonNull(wrapped, "wrapped");
    }

    /** The service that receives the calls: the one of the engine, or the wrapper of another plugin. */
    protected final ISoundService wrapped() { return wrapped; }

    // ---- Phases ----

    @Override
    public void update() { wrapped.update(); }

    @Override
    public void lateUpdate() { wrapped.lateUpdate(); }

    @Override
    public void displayOverlay() { wrapped.displayOverlay(); }

    @Override
    public int overlayLayer() { return wrapped.overlayLayer(); }

    @Override
    public void unload() { wrapped.unload(); }

    @Override
    public void terminate() { wrapped.terminate(); }

    // ---- Buffers ----

    @Override
    public int createBuffer(SoundLoadInfo info) { return wrapped.createBuffer(info); }

    @Override
    public int createStream(ISoundStreamSource source) { return wrapped.createStream(source); }

    @Override
    public void deleteBuffer(int bufferId) { wrapped.deleteBuffer(bufferId); }

    // ---- Sounds ----

    @Override
    public ISound play(SoundSettings settings) { return wrapped.play(settings); }

    @Override
    public void playOnce(SoundData sound, String gainNode, float volume, float pitch) {
        wrapped.playOnce(sound, gainNode, volume, pitch);
    }

    @Override
    public void playOnce(SoundData sound, String gainNode, float volume, float pitch, float x, float y) {
        wrapped.playOnce(sound, gainNode, volume, pitch, x, y);
    }

    @Override
    public void playOnce(SoundData sound, String gainNode, float volume, float pitch, float pan) {
        wrapped.playOnce(sound, gainNode, volume, pitch, pan);
    }

    @Override
    public ISoundGroup playTogether(SoundGroupSettings settings) { return wrapped.playTogether(settings); }

    @Override
    public List<ISoundGroup> getGroups() { return wrapped.getGroups(); }

    @Override
    public List<ISound> getSounds() { return wrapped.getSounds(); }

    @Override
    public void stopSoundsOf(Object owner) { wrapped.stopSoundsOf(owner); }

    // ---- Listener ----

    @Override
    public ISoundListener getListener() { return wrapped.getListener(); }

    @Override
    public void setPanStrength(float strength) { wrapped.setPanStrength(strength); }

    @Override
    public float getPanStrength() { return wrapped.getPanStrength(); }

    @Override
    public void setMono(boolean mono) { wrapped.setMono(mono); }

    @Override
    public boolean isMono() { return wrapped.isMono(); }

    // ---- State ----

    @Override
    public boolean isSilent() { return wrapped.isSilent(); }

    @Override
    public int getVoices() { return wrapped.getVoices(); }

    @Override
    public int getUsedVoices() { return wrapped.getUsedVoices(); }

    @Override
    public int getVirtualSounds() { return wrapped.getVirtualSounds(); }

    @Override
    public long getDroppedSounds() { return wrapped.getDroppedSounds(); }

    @Override
    public long getLimitedSounds() { return wrapped.getLimitedSounds(); }

    @Override
    public int getKeptStreams() { return wrapped.getKeptStreams(); }

    @Override
    public int getOpenStreams() { return wrapped.getOpenStreams(); }

    @Override
    public long getStreamUnderruns() { return wrapped.getStreamUnderruns(); }

    // ---- Gain tree ----

    @Override
    public List<KeyTreeNode<String, Float>> getGainNodes() { return wrapped.getGainNodes(); }

    @Override
    public float getNodeGain(String name) { return wrapped.getNodeGain(name); }

    @Override
    public boolean changeGain(String name, float value, float seconds) {
        return wrapped.changeGain(name, value, seconds);
    }

    @Override
    public boolean setNodeVolume(String name, float volume) { return wrapped.setNodeVolume(name, volume); }

    @Override
    public float getNodeVolume(String name) { return wrapped.getNodeVolume(name); }

    @Override
    public void setMasterVolume(float volume) { wrapped.setMasterVolume(volume); }

    @Override
    public float getMasterVolume() { return wrapped.getMasterVolume(); }

    @Override
    public void setMutedWithoutFocus(boolean muted) { wrapped.setMutedWithoutFocus(muted); }

    @Override
    public boolean isMutedWithoutFocus() { return wrapped.isMutedWithoutFocus(); }

    @Override
    public boolean setNodeFollowsGameTime(String name, boolean follows) {
        return wrapped.setNodeFollowsGameTime(name, follows);
    }

    @Override
    public boolean nodeFollowsGameTime(String name) { return wrapped.nodeFollowsGameTime(name); }

    @Override
    public boolean setNodePitchFollowsGameTime(String name, boolean follows) {
        return wrapped.setNodePitchFollowsGameTime(name, follows);
    }

    @Override
    public boolean nodePitchFollowsGameTime(String name) { return wrapped.nodePitchFollowsGameTime(name); }

    @Override
    public void printGainTree() { wrapped.printGainTree(); }

    // ---- Debug drawing ----

    @Override
    public boolean isDebugDrawEnabled() { return wrapped.isDebugDrawEnabled(); }

    @Override
    public void setDebugDrawEnabled(boolean enabled) { wrapped.setDebugDrawEnabled(enabled); }

    @Override
    public void debugDraw(DebugDraw2D draw) { wrapped.debugDraw(draw); }
}
