package io.github.mightycode.mightylibdemo.main;

import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.services.IEngineService;
import io.github.mightycode.mightylib.services.ServiceKey;
import io.github.mightycode.mightylib.sounds.ISound;
import io.github.mightycode.mightylib.sounds.ISoundListener;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;

/**
 * A service of the demo (DemoPlugin): the captions of the sounds that are launched and heard, their name and their
 * side, a few seconds each. Written by what the demo puts around the sound of the engine (CaptionedSounds), shown by
 * the scene that asks for them (SoundMap2D). Requires the sound: its lateUpdate comes after the one that places them.
 */
public final class CaptionsService implements IEngineService {
    public static final ServiceKey<CaptionsService> KEY =
            ServiceKey.of(Identifier.of(DemoPlugin.NAMESPACE, "captions"), CaptionsService.class);

    static final int LINES = 5;
    static final float SECONDS = 2.5f;
    // Of the pan, under which a sound is in front: some fifty units with the pan by default
    private static final float FRONT = 0.06f;
    // The width of the view of the demo, in units: the range by default, and twice the gap of the whole pan
    private static final float VIEW_WIDTH = 1280;

    // A line without name is free
    private final String[] names = new String[LINES];
    private final int[] sides = new int[LINES];
    private final float[] ages = new float[LINES];
    // Launched since the last tick: not placed yet
    private final List<ISound> launched = new ArrayList<>();
    private final Vector2f listener = new Vector2f();
    private boolean recording;
    private int changes;

    /** Notes the sounds launched from now on, or forgets them all: nothing is kept for a scene without captions. */
    public void setRecording(boolean recording) {
        this.recording = recording;
        launched.clear();
        for (int i = 0; i < LINES; ++i)
            names[i] = null;
        ++changes;
    }

    /** Changes with the captions: to write them again only then. */
    public int changes() {
        return changes;
    }

    /** A line for each caption, empty without any. */
    public String text() {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < LINES; ++i) {
            if (names[i] == null)
                continue;
            if (text.length() > 0)
                text.append('\n');
            text.append(names[i]).append(sides[i] < 0 ? " (left)" : sides[i] > 0 ? " (right)" : "");
        }
        return text.toString();
    }

    // Captioned at the end of the tick, once it has its place, if it is heard
    void launched(ISound sound) {
        if (recording)
            launched.add(sound);
    }

    // Played once: heard now or never, everywhere
    void played(SoundData sound) {
        played(sound, 0);
    }

    // The same on a side
    void played(SoundData sound, float pan) {
        if (recording)
            caption(sound.getDataName(), pan);
    }

    // The same from a place. One the limits of its description drop is captioned too: the service does not say it
    void played(SoundData sound, float x, float y, ISoundListener from) {
        if (!recording)
            return;
        float range = sound.description() != null && sound.description().range() > 0
                ? sound.description().range() : VIEW_WIDTH;
        from.position(listener);
        if (listener.distance(x, y) < range)
            caption(sound.getDataName(), (x - listener.x) / (VIEW_WIDTH / 2));
    }

    private void caption(String name, float pan) {
        int side = pan < -FRONT ? -1 : pan > FRONT ? 1 : 0;
        int line = 0;
        for (int i = 0; i < LINES; ++i) {
            if (name.equals(names[i]) && sides[i] == side) {
                ages[i] = 0;
                return;
            }
            // A free one, else the oldest
            if (names[line] != null && (names[i] == null || ages[i] > ages[line]))
                line = i;
        }
        names[line] = name;
        sides[line] = side;
        ages[line] = 0;
        ++changes;
    }

    @Override
    public void lateUpdate() {
        if (!recording)
            return;
        for (int i = 0; i < LINES; ++i) {
            if (names[i] == null)
                continue;
            ages[i] += GameTime.DeltaTime();
            if (ages[i] >= SECONDS) {
                names[i] = null;
                ++changes;
            }
        }
        for (int i = 0; i < launched.size(); ++i) {
            ISound sound = launched.get(i);
            if (!sound.isVirtual() && sound.distanceVolume() > 0)
                caption(sound.name(), sound.pan());
        }
        launched.clear();
    }
}
