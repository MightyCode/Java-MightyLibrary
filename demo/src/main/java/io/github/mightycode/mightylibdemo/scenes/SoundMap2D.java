package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.sound.Music;
import io.github.mightycode.mightylib.resources.sound.MusicData;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.sounds.IMusicService;
import io.github.mightycode.mightylib.sounds.ISound;
import io.github.mightycode.mightylib.sounds.ISoundService;
import io.github.mightycode.mightylib.tweaks.IntTweak;
import io.github.mightycode.mightylib.tweaks.Tweaks;
import io.github.mightycode.mightylib.utils.math.KeyTreeNode;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.CaptionsService;
import io.github.mightycode.mightylibdemo.main.DemoCamera;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import io.github.mightycode.mightylibdemo.main.DemoZones;
import io.github.mightycode.mightylibdemo.main.TextPlate;
import io.github.mightycode.mightylibdemo.scenes.sound.LayeredMachine;
import io.github.mightycode.mightylibdemo.scenes.sound.SoundMapPlaces;
import io.github.mightycode.mightylibdemo.scenes.sound.SoundMapRoom;
import io.github.mightycode.mightylibdemo.scenes.sound.SoundMapView;
import io.github.mightycode.mightylibdemo.scenes.sound.TravellingMusic;
import org.joml.Vector2f;

import java.util.List;
import java.util.Locale;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_B;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_E;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_F;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_G;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_I;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_J;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_K;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_L;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_M;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_N;

/**
 * The sound at the scale of a game: a map of six screens (SoundMapRoom) where hundreds of placed sounds last, from the
 * objects of Tiled, from scripts in Lua and from the code (the tweak demo:sound.map_sounds), for the 32 voices of the
 * engine; heard from a character, from the center of the camera or from a walker in Lua. The color of each sound says
 * whether it has a voice (SoundMapView). What a game adds to the sound: captions of the sounds heard (CaptionsService,
 * a service of the demo written by what it wraps around the sound), a falloff of its own (FalloffPair), sounds played
 * together to the sample whose volumes follow the character (LayeredMachine), a node of the gains muffled in a fade.
 * The music of the game in layers changes its mood in a fade, and goes on
 * without a cut in Sound2D and back (TravellingMusic).
 * ESCAPE goes back to the menu.
 * Check: python tools/scenario.py "scene SoundMap2D" wait-loaded sleep:1 "?sounds" "?stats" "zone crowd"
 * "input key N" sleep:1 "?sounds" "tweak set demo:sound.map_sounds 0" sleep:1 "?sounds"
 */
public class SoundMap2D extends Scene {
    public static final int WALK_UP = GLFW_KEY_I;
    public static final int WALK_LEFT = GLFW_KEY_J;
    public static final int WALK_DOWN = GLFW_KEY_K;
    public static final int WALK_RIGHT = GLFW_KEY_L;
    public static final int LISTENER = GLFW_KEY_N;
    public static final int LEVER = GLFW_KEY_E;
    public static final int MOOD = GLFW_KEY_M;
    public static final int DRAWING = GLFW_KEY_B;
    public static final int MUFFLE = GLFW_KEY_G;
    /** Goes to the other scene of sounds, the music with it: here and in Sound2D. */
    public static final int OTHER_SCENE = GLFW_KEY_F;

    // Tuned while the game runs: command tweak (debug mode)
    public static final IntTweak SOUNDS = Tweaks.intValue("demo:sound.map_sounds", 500)
            .range(0, SoundMapPlaces.MAX_SOUNDS)
            .describe("Sounds that last in SoundMap2D: the map, its scripts, then the code; 0 leaves the map");

    private static final String MUSIC = "cave";
    private static final String MUFFLED_NODE = "sfx";
    private static final float MUFFLED_GAIN = 0.2f;
    private static final float MUFFLE_SECONDS = 0.8f;
    // In units per second, twice as fast with SHIFT
    private static final float SPEED = 320;
    private static final float STATUS_SECONDS = 0.25f;

    private SoundMapRoom room;
    private SoundMapView view;
    private LayeredMachine machine;
    private TravellingMusic music;
    // The music paused by this scene, near the machine: its layers are the same files
    private boolean musicHeld;
    // The own gain of the node before it was muffled
    private float gain;
    private boolean muffled;

    private CaptionsService captions;
    private Text captionText;
    private int shownCaptions;
    private Text status;
    // Under the text of the screen, black: the ground behind it is dark
    private TextPlate plate;
    private float statusTimer;
    private DemoHelp demoHelp;
    private DemoZones zones;

    @Override
    protected String[] getInvolvedBatch() {
        return new String[]{"soundmap"};
    }

    private Text text(EDirection reference, ETextAlignment alignment, float size, float x, float y) {
        Text text = new Text();
        text.setReferenceCamera(screenCamera2D());
        text.setFontSize(size).setReference(reference).setAlignment(alignment).setPosition(new Vector2f(x, y));
        return text;
    }

    @Override
    public void launch(String[] args) {
        zones = DemoZones.of(this, DemoCamera.free(this)).titlesOnPlates();
        demoHelp = DemoHelp.of(this);
        demoHelp.keys("ESCAPE goes back to the menu",
                        demoHelp.key(WALK_UP) + " " + demoHelp.key(WALK_LEFT) + " " + demoHelp.key(WALK_DOWN) + " "
                                + demoHelp.key(WALK_RIGHT) + " walk (SHIFT runs), the camera on the character: use "
                                + "headphones",
                        demoHelp.key(LISTENER) + " changes the listener: the character, the center of the camera, a "
                                + "walker in Lua",
                        demoHelp.key(LEVER) + " pulls the lever of the machine, at the left top of the map",
                        demoHelp.key(MOOD) + " changes the mood of the music in a fade",
                        demoHelp.key(MUFFLE) + " muffles the sounds in a fade, not the music",
                        demoHelp.key(DRAWING) + " draws the ranges and the listener",
                        demoHelp.key(OTHER_SCENE) + " goes to Sound2D, the music goes on",
                        "Yellow: a sound with a voice; red: in range without a voice; blue: out of range")
                .commands("tweak set demo:sound.map_sounds 900", "sounds", "stats", "music");
        setClearColor(0.05f, 0.06f, 0.08f, 1f);

        ISoundService sounds = engine().sound();
        room = new SoundMapRoom(sounds, resources().getResource(TileMap.class, SoundMapRoom.MAP));
        machine = new LayeredMachine(engine());
        view = new SoundMapView(camera2D());
        zones.place("map", 0, 0, SoundMapPlaces.WIDTH, SoundMapPlaces.HEIGHT);
        place("crowd", SoundMapPlaces.CROWD);
        place("group", SoundMapPlaces.GROUP);
        place("curve", SoundMapPlaces.CURVE);

        music = new TravellingMusic(engine());
        music.arrive();
        if (engine().music().current() == null)
            engine().music().play(MUSIC);

        for (KeyTreeNode<String, Float> node : sounds.getGainNodes()) {
            if (MUFFLED_NODE.equals(node.getKey()))
                gain = node.getValue();
        }
        captions = engine().service(CaptionsService.KEY);
        captions.setRecording(true);

        plate = new TextPlate(screenCamera2D());
        status = text(EDirection.Up, ETextAlignment.Center, 16, 640, 660);
        captionText = text(EDirection.LeftDown, ETextAlignment.Left, 22, 30, 630);
        camera2D().setViewCenter(room.characterX(), room.characterY());
    }

    private void place(String name, float[] rect) {
        zones.place(name, rect[0], rect[1], rect[2], rect[3]);
    }

    @Override
    public void update() {
        super.update();

        if (context().getInputManager().inputPressed(ActionId.ESCAPE)) {
            DemoScenes.OpenMenu(sceneManager());
            return;
        }

        KeyboardManager keyboard = context().getKeyboardManager();
        if (keyboard.keyPressed(OTHER_SCENE)) {
            music.travel();
            sceneManager().setNewScene(new Sound2D(), new String[]{});
            return;
        }
        if (keyboard.keyPressed(LISTENER))
            room.nextListener();
        if (keyboard.keyPressed(LEVER))
            room.pullLever();
        if (keyboard.keyPressed(MOOD))
            nextMood(engine().music());
        ISoundService sounds = engine().sound();
        if (keyboard.keyPressed(DRAWING))
            sounds.setDebugDrawEnabled(!sounds.isDebugDrawEnabled());
        if (keyboard.keyPressed(MUFFLE)) {
            muffled = !muffled;
            sounds.changeGain(MUFFLED_NODE, muffled ? gain * MUFFLED_GAIN : gain, MUFFLE_SECONDS);
        }

        walk(keyboard);
        room.update(SOUNDS.get());
        machine.update(room.characterX(), room.characterY());
        holdMusic(engine().music());

        if (captions.changes() != shownCaptions) {
            shownCaptions = captions.changes();
            captionText.setText(captions.text());
        }

        statusTimer -= GameTime.DeltaTime();
        if (statusTimer <= 0) {
            statusTimer = STATUS_SECONDS;
            status.setText(describe(sounds));
        }
    }

    private void walk(KeyboardManager keyboard) {
        float right = (keyboard.getKeyState(WALK_RIGHT) ? 1 : 0) - (keyboard.getKeyState(WALK_LEFT) ? 1 : 0);
        float down = (keyboard.getKeyState(WALK_DOWN) ? 1 : 0) - (keyboard.getKeyState(WALK_UP) ? 1 : 0);
        if (right == 0 && down == 0)
            return;
        float step = SPEED * GameTime.DeltaTime()
                * (context().getInputManager().getState(ActionId.SHIFT) ? 2 : 1);
        room.walk(right * step, down * step);
        camera2D().setViewCenter(room.characterX(), room.characterY());
    }

    // Two times of the same music at once would be noise: the one of the game waits near the machine
    private void holdMusic(IMusicService service) {
        if (machine.isHeard() == musicHeld)
            return;
        if (musicHeld) {
            musicHeld = false;
            service.resume();
        } else if (!service.isPaused()) {
            musicHeld = true;
            service.pause();
        }
    }

    // The next mix of the music in layers, played again if another one is
    private void nextMood(IMusicService service) {
        if (!MUSIC.equals(service.current())) {
            service.play(MUSIC);
            return;
        }
        Music described = resources().getResource(MusicData.class, MUSIC).music();
        if (described == null || described.mixes().isEmpty())
            return;
        List<String> mixes = described.mixes();
        service.mix(mixes.get((mixes.indexOf(service.currentMix()) + 1) % mixes.size()));
    }

    private String describe(ISoundService sounds) {
        List<ISound> followed = sounds.getSounds();
        int inRange = 0;
        for (int i = 0; i < followed.size(); ++i) {
            if (followed.get(i).distanceVolume() > 0)
                ++inRange;
        }
        String mix = engine().music().currentMix();
        return String.format(Locale.ROOT, "heard from %s   sounds %d   in range %d   voices %d / %d   virtual %d   "
                        + "%.3f ms of CPU per tick   mood %s", room.listener(), followed.size(), inRange,
                sounds.getUsedVoices(), sounds.getVoices(), sounds.getVirtualSounds(),
                Math.max(0, engine().stats().getSoundTickCpuMs()), mix == null ? "none" : mix);
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();

        view.display(batch2D(), camera2D(), engine().sound().getSounds(), room, machine);
        engine().sound().debugDraw(debugDraw());
        zones.display();

        plate.display(status);
        plate.display(captionText);
        super.display();
        demoHelp.display();
        setAndDisplayRealScene();
    }

    /** The drawing of the sounds, the gains and the captions belong to the engine: as before. */
    @Override
    public void unload() {
        super.unload();

        if (room != null) {
            engine().sound().setDebugDrawEnabled(false);
            room.close();
        }
        if (machine != null)
            machine.close();
        if (muffled)
            engine().sound().changeGain(MUFFLED_NODE, gain);
        if (captions != null)
            captions.setRecording(false);
        if (musicHeld)
            engine().music().resume();
        if (view != null)
            view.unload();
        if (music != null)
            music.leave();
        if (plate != null)
            plate.unload();
        if (status != null)
            status.unload();
        if (captionText != null)
            captionText.unload();
    }
}
