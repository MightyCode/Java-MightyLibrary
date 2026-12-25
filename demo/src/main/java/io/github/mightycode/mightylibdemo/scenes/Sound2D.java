package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.sounds.SoundSettings;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import io.github.mightycode.mightylibdemo.main.DemoZones;
import io.github.mightycode.mightylibdemo.scenes.sound.EntitiesZone;
import io.github.mightycode.mightylibdemo.scenes.sound.MusicZone;
import io.github.mightycode.mightylibdemo.scenes.sound.PlacedZone;
import io.github.mightycode.mightylibdemo.scenes.sound.StreamZone;
import io.github.mightycode.mightylibdemo.scenes.sound.TravellingMusic;
import io.github.mightycode.mightylibdemo.scenes.sound.VariantsZone;
import io.github.mightycode.mightylibdemo.scenes.sound.VoicesZone;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;

/**
 * Sounds to listen to, seven zones of a fixed interface (DemoZones.screen). formats: the same sound loaded in each
 * supported format (ogg, wav, mp3, flac) through the batch "soundformats" (with the chime), each line shows the
 * state of its sound and plays it when the mouse enters it (ENTER plays the next one). voices: more sounds
 * than the voices of the engine (VoicesZone). variants: steps drawn among several files, the limits of a sound
 * (VariantsZone). stream: a long music decoded while it plays, its loop points and its position (StreamZone).
 * positional: sounds placed in a small map, heard from a listener that changes place (PlacedZone; use
 * headphones). music: the music of the game in layers, its mixes, its beat, and one made by the code (MusicZone).
 * entities: the sounds of the entities of a room of Tiled, sound objects and scripts in Lua (EntitiesZone).
 * ESCAPE goes back to the menu.
 * Check: python tools/scenario.py "scene Sound2D" wait-loaded "input key C" "input key B" "input key H" "input key G"
 * "input key L" "input key E" "input key M" sleep:1 "input key T" sleep:3 "?sounds"
 */
public class Sound2D extends Scene {
    // The zones, in virtual pixels of the window of 1280 x 720: {left, top, width, height}
    private static final float[] FORMATS_ZONE = {20, 60, 180, 140};
    private static final float[] VOICES = {220, 60, 330, 140};
    private static final float[] VARIANTS = {570, 60, 330, 140};
    private static final float[] STREAM = {920, 60, 340, 140};
    private static final float[] POSITIONAL = {20, 240, 860, 276};
    private static final float[] MUSIC = {900, 240, 360, 276};
    private static final float[] ENTITIES = {20, 556, 1240, 148};

    private static final String[] SOUNDS = {"selectogg", "selectwav", "selectmp3", "selectflac"};
    private static final String[] FORMATS = {"ogg", "wav", "mp3", "flac"};
    private static final float LINE_SIZE = 20f;
    private static final float LINE_GAP = 31f;
    private static final Color4f TEXT_COLOR = new Color4f(1f);

    private final List<Text> lines = new ArrayList<>();
    private final List<String> shownLines = new ArrayList<>();
    private int next;
    private int lastPlayed = -1;
    // Line under the mouse at the previous tick, a sound is played when it changes
    private int hovered = -1;

    private VoicesZone voices;
    private VariantsZone variants;
    private StreamZone stream;
    private PlacedZone placed;
    private MusicZone music;
    private TravellingMusic travelling;
    private EntitiesZone entities;

    private DemoHelp demoHelp;
    private DemoZones zones;

    @Override
    protected String[] getInvolvedBatch() {
        return new String[]{ "soundformats" };
    }

    /** Before the loading: ESCAPE leaves it too, and release() then stops the music that came from SoundMap2D. */
    @Override
    public void init(String[] args) {
        travelling = new TravellingMusic(engine());
        travelling.arrive();
    }

    @Override
    public void launch(String[] args) {
        demoHelp = DemoHelp.of(this);
        demoHelp.keys("The mouse over a line of format plays its sound",
                        "ENTER plays the next format",
                        demoHelp.key(VoicesZone.CHIMES) + " adds looping chimes, " + demoHelp.key(VoicesZone.STOP)
                                + " stops them, their slider sets their pitch",
                        demoHelp.key(VoicesZone.BURST) + " launches a burst of short sounds",
                        demoHelp.key(VoicesZone.PAUSE) + " pauses the time of the game: the chimes added, the "
                                + "bursts, the steps and the beacons wait, the room of the entities too, the placed "
                                + "chimes go on",
                        demoHelp.key(VariantsZone.STEPS) + " changes the steps of the walker: drawn among four files, "
                                + "the same file each time, none",
                        demoHelp.key(VariantsZone.HITS) + " launches 20 hits at once: one is heard",
                        demoHelp.key(VariantsZone.BEACONS) + " lights the row of beacons: the three loudest are heard "
                                + "from the listener, move it to the right",
                        demoHelp.key(StreamZone.MUSIC) + " starts and stops the music, " + demoHelp.key(StreamZone.PAUSE)
                                + " pauses it, " + demoHelp.key(StreamZone.SEAM) + " goes just before the end of its "
                                + "loop, " + demoHelp.key(StreamZone.LOOP) + " cuts the loop, a click on its bar goes "
                                + "there",
                        demoHelp.key(MusicZone.NEXT) + " goes to the next music (layers, made by the code, none), "
                                + demoHelp.key(MusicZone.MIX) + " to its next mix, " + demoHelp.key(MusicZone.PAUSE)
                                + " pauses it, a click on the bar of a layer sets its volume",
                        "The move keys (arrows) move the character of the map, or the visitor of the room when it is "
                                + "the listener: use headphones",
                        demoHelp.key(PlacedZone.LISTENER) + " changes the listener: the character, the moving chime, "
                                + "the center of the camera, the visitor of the room of the entities (unless it is left)",
                        demoHelp.key(PlacedZone.SHOT) + " plays a short sound under the mouse, "
                                + demoHelp.key(PlacedZone.SIDE) + " on the left then on the right, wherever the "
                                + "listener is",
                        demoHelp.key(EntitiesZone.LEVER) + " pulls the lever of the machine of the room, "
                                + demoHelp.key(EntitiesZone.KILL) + " kills its walker, "
                                + demoHelp.key(EntitiesZone.LEAVE) + " leaves the room and enters it again",
                        demoHelp.key(SoundMap2D.OTHER_SCENE) + " goes to SoundMap2D, a map of hundreds of sounds: the "
                                + "music goes on",
                        "The last two sliders set the volume of the placed chimes and the strength of the pan",
                        "ESCAPE goes back to the menu")
                .commands("input ENTER",
                        "sounds",
                        "music",
                        "music mix combat 2",
                        "sounds draw off");

        setClearColor(0.2f, 0.2f, 0.2f);
        context().getMouseManager().setCursor(true);

        zones = DemoZones.screen(this)
                .place("formats", FORMATS_ZONE[0], FORMATS_ZONE[1], FORMATS_ZONE[2], FORMATS_ZONE[3])
                .place("voices", VOICES[0], VOICES[1], VOICES[2], VOICES[3])
                .place("variants", VARIANTS[0], VARIANTS[1], VARIANTS[2], VARIANTS[3])
                .place("stream", STREAM[0], STREAM[1], STREAM[2], STREAM[3])
                .place("positional", POSITIONAL[0], POSITIONAL[1], POSITIONAL[2], POSITIONAL[3])
                .place("music", MUSIC[0], MUSIC[1], MUSIC[2], MUSIC[3])
                .place("entities", ENTITIES[0], ENTITIES[1], ENTITIES[2], ENTITIES[3]);

        for (int i = 0; i < SOUNDS.length; ++i) {
            lines.add(text(new Vector2f(FORMATS_ZONE[0] + 20, FORMATS_ZONE[1] + 10 + LINE_GAP * i), LINE_SIZE));
            shownLines.add(" ");
        }
        showLines();

        voices = new VoicesZone(this, VOICES, "selectwav");
        voices.launch();
        variants = new VariantsZone(this, VARIANTS);
        variants.launch();
        stream = new StreamZone(this, STREAM, "loopmusic");
        stream.launch();
        entities = new EntitiesZone(this, ENTITIES);
        entities.launch();
        placed = new PlacedZone(this, POSITIONAL, "selectwav", entities);
        placed.launch();
        music = new MusicZone(this, MUSIC);
        music.launch();
    }

    private Text text(Vector2f position, float size) {
        Text text = new Text();
        text.setFontSize(size)
                .setReference(EDirection.LeftUp)
                .setAlignment(ETextAlignment.Left)
                .setPosition(position)
                .setColor(TEXT_COLOR)
                .setText(" ");
        text.setReferenceCamera(screenCamera2D());
        return text;
    }

    private String state(int index) {
        SoundData data = resources().getResource(SoundData.class, SOUNDS[index]);
        String state = data.hasFailed() ? " (failed)" : data.isLoaded() ? "" : " (loading)";
        return (index == lastPlayed ? "> " : "  ") + FORMATS[index] + state;
    }

    // The box of the text with a margin at its sides, in virtual pixels (the texts are on the screen camera)
    private int lineUnderMouse() {
        Vector2f mouse = screenCamera2D().transformPosition(context().getMouseManager().pos());

        for (int i = 0; i < lines.size(); ++i) {
            Vector2f position = lines.get(i).leftUpPosition();
            Vector2f size = lines.get(i).size();

            if (mouse.x >= position.x - size.x * 0.1f && mouse.x <= position.x + size.x * 1.1f
                    && mouse.y >= position.y && mouse.y <= position.y + size.y)
                return i;
        }

        return -1;
    }

    private void play(int index) {
        engine().sound().play(new SoundSettings(SOUNDS[index]).node("noise").volume(0.2f));

        lastPlayed = index;
    }

    @Override
    public void update() {
        super.update();

        if (context().getInputManager().inputPressed(ActionId.ESCAPE)) {
            DemoScenes.OpenMenu(sceneManager());
            return;
        }

        if (context().getKeyboardManager().keyPressed(SoundMap2D.OTHER_SCENE)) {
            travelling.travel();
            sceneManager().setNewScene(new SoundMap2D(), new String[]{});
            return;
        }

        if (context().getInputManager().inputPressed(ActionId.ENTER)) {
            play(next);
            next = (next + 1) % SOUNDS.length;
        }

        int under = lineUnderMouse();
        if (under != hovered && under != -1)
            play(under);
        hovered = under;
        showLines();

        voices.update();
        variants.update();
        stream.update();
        placed.update();
        music.update();
        entities.update();
    }

    // Each line set again only when it changes
    private void showLines() {
        for (int i = 0; i < lines.size(); ++i) {
            String line = state(i);
            if (!line.equals(shownLines.get(i))) {
                shownLines.set(i, line);
                lines.get(i).setText(line);
            }
        }
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();

        for (Text line : lines)
            line.display();
        voices.display();
        variants.display();
        stream.display();
        music.display();
        // Before the drawing of the sounds, made by the placed zone
        entities.display();
        placed.display();

        zones.display();
        demoHelp.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();

        for (Text line : lines)
            line.unload();
        lines.clear();
        shownLines.clear();
        if (voices != null)
            voices.unload();
        if (variants != null)
            variants.unload();
        if (stream != null)
            stream.unload();
        if (placed != null)
            placed.unload();
        if (music != null)
            music.unload();
        if (entities != null)
            entities.unload();
    }

    @Override
    public void release() {
        if (travelling != null)
            travelling.leave();
    }
}
