package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.BloomEffect2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffects2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ShakeEffect2D;
import io.github.mightycode.mightylib.graphics.utils.Shaking2D;
import io.github.mightycode.mightylib.main.DisplaySettings;
import io.github.mightycode.mightylib.main.ESurfaceResolution;
import io.github.mightycode.mightylib.main.EWindowMode;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.main.WindowInfo;
import io.github.mightycode.mightylib.main.utils.Clock;
import io.github.mightycode.mightylib.main.EScaleMode;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningBehaviour;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningOption;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningType;
import io.github.mightycode.mightylib.physics.tweenings.type.Vector2fTweening;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.SceneArguments;
import io.github.mightycode.mightylib.scenes.camera.cameraComponents.FollowCamera2DComponent;
import io.github.mightycode.mightylib.tweaks.IntTweak;
import io.github.mightycode.mightylib.tweaks.Tweaks;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.ITarget2D;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import io.github.mightycode.mightylibdemo.main.DemoOptions;
import io.github.mightycode.mightylibdemo.main.DemoPlugin;
import io.github.mightycode.mightylibdemo.scenes.submarine.EDivePhase;
import io.github.mightycode.mightylibdemo.scenes.submarine.ESubmarineElement;
import io.github.mightycode.mightylibdemo.scenes.submarine.SubmarineField;
import io.github.mightycode.mightylibdemo.scenes.submarine.SubmarineHud;
import io.github.mightycode.mightylibdemo.scenes.submarine.SubmarineLevel;
import io.github.mightycode.mightylibdemo.scenes.submarine.SubmarineMenus;
import org.joml.Vector2f;
import org.joml.Vector2i;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE;

/**
 * A submarine in a view that moves on by itself, a shooter in pixel art: the acceptance test of the scrolling by pixels
 * of the window ({@link ESurfaceResolution#WINDOW}), everything that a game draws together, at five speeds. Played in
 * the main window, which takes the small virtual size of the game and gives its settings back at the end; the player
 * chooses the scrolling in the pause ({@link DemoOptions#SMOOTH_SCROLLING}). The rules: {@link SubmarineLevel}.
 * Check: python tools/scenario.py "scene Submarine2D" wait-loaded "?window" "window surface window" "?window"
 */
public class Submarine2D extends Scene {
    public static final int WIDTH = SubmarineLevel.WIDTH, HEIGHT = SubmarineLevel.HEIGHT;

    static final SceneArguments ARGUMENTS = SceneArguments.create()
            .optional("distance", Arguments.integer(0, (int) SubmarineLevel.END), "Where the dive begins, 0 by default");

    /** For a measure: 0, the window of the player. */
    public static final IntTweak WINDOW_FACTOR = Tweaks.intValue("demo:submarine.window_factor", 0).range(0, 5)
            .describe("Size of the window of Submarine2D, in times its 480 x 270 pixels (0: the window as it is)");

    // Its own pause: the one of the console neither lifts it nor is lifted by it
    private static final Identifier PAUSE = Identifier.of(DemoPlugin.NAMESPACE, "submarine_pause");
    private static final Identifier DRAWS = Identifier.of(DemoPlugin.NAMESPACE, "submarine");
    private static final Color4f BORDERS = new Color4f(0.01f, 0.02f, 0.05f, 1f);

    // What the window was before the scene, null when the scene did not change it
    private WindowSettings before;
    private DisplaySettings displayBefore;
    private int factor;

    private SubmarineLevel level;
    private SubmarineField field;
    private SubmarineHud hud;
    private SubmarineMenus menus;
    private DemoHelp demoHelp;
    private FollowCamera2DComponent follow;
    private ScreenEffects2D effects;
    private final ShakeEffect2D shake = new ShakeEffect2D();
    private int dive;
    private int explosions;

    /** The effect of {@link DemoOptions#SMOOTH_SCROLLING}: on this scene alone, the others keep their window. */
    public static void ApplySmoothScrolling(Engine engine, boolean smooth) {
        // No window in a test without GL
        if (engine.sceneManager() != null && engine.sceneManager().getCurrentScene() instanceof Submarine2D)
            ((Submarine2D) engine.sceneManager().getCurrentScene()).setSmooth(smooth);
    }

    private void setSmooth(boolean smooth) {
        // Not launched yet: read by the launch
        if (before != null)
            context().setSurfaceResolution(smooth ? ESurfaceResolution.WINDOW : ESurfaceResolution.VIRTUAL);
    }

    @Override
    protected String[] getInvolvedBatch() {
        return new String[]{"submarine"};
    }

    @Override
    public void launch(String[] args) {
        takeTheWindow();
        // After: its texts follow the virtual size
        demoHelp = DemoHelp.of(this);
        demoHelp.keys("The arrows or the left stick move the submarine",
                        demoHelp.key(GLFW_KEY_SPACE) + " held or SOUTH fires: a torpedo digs the rock",
                        demoHelp.key(GLFW_KEY_ESCAPE) + " or BACK pauses, and " + demoHelp.key(GLFW_KEY_SPACE) + " or "
                                + demoHelp.key(GLFW_KEY_ENTER) + " chooses in the menus")
                .commands("scene Submarine2D 96 (the dive begins in the cave)",
                        "option set demo:submarine.smooth_scrolling true", "window surface window",
                        "tweak set demo:submarine.window_factor 4", "stats");

        setClearColor(0.02f, 0.08f, 0.16f);
        level = new SubmarineLevel(phases(EDivePhase.class), context().getInputManager(), engine().random().stream(DRAWS));
        if (args.length > 0)
            level.placeAt(Integer.parseInt(args[0]));
        followTheDive();

        // In the order of the image: what glows, then the whole that shakes
        effects = enableScreenEffects2D();
        effects.add(new BloomEffect2D().setThreshold(1f).setStrength(0.8f).setSpread(2f)).add(shake);
        Lighting2D lighting = enableLighting2D();
        field = new SubmarineField(resources(), engine().time(), camera2D(), screenCamera2D(), lighting,
                enableCutout2D());
        hud = new SubmarineHud(screenCamera2D());
        menus = new SubmarineMenus(context(), resources(), new Choices());
    }

    // The main window at the virtual size of the game, which its cameras read
    private void takeTheWindow() {
        before = new WindowSettings(context());
        context().getWindow().setVirtualSize(WIDTH, HEIGHT);
        context().setScaleMode(EScaleMode.INTEGER);
        context().setBorderColor(BORDERS);
        setSmooth(engine().options().get(DemoOptions.SMOOTH_SCROLLING));
        camera2D().setPixelsPerUnit(SubmarineLevel.PPU);
        screenCamera2D().updateProjection();
    }

    private void giveTheWindowBack() {
        if (displayBefore != null)
            context().setDisplay(displayBefore);
        displayBefore = null;
        if (before != null)
            before.giveBack(context());
        before = null;
    }

    private void followTheDive() {
        follow = new FollowCamera2DComponent(camera2D()).setTarget(new MiddleOfTheView());
        addUpdatable(follow);
    }

    // A point that goes on by itself, in the middle of what the dive shows: no character in the view is followed
    private final class MiddleOfTheView implements ITarget2D {
        @Override
        public void position(Vector2f out) {
            at(1, out);
        }

        @Override
        public void drawPosition(Vector2f out) {
            GameTime time = engine().time();
            at(time.isInterpolating() ? time.tickFraction() : 1, out);
        }

        private void at(float part, Vector2f out) {
            out.set(level.distance(part) + SubmarineLevel.VIEW_WIDTH / 2, SubmarineLevel.VIEW_HEIGHT / 2);
        }
    }

    @Override
    public void update() {
        super.update();
        if (context().getInputManager().inputPressed(ActionId.ESCAPE)) {
            if (level.phase() == EDivePhase.RESULT) {
                DemoScenes.OpenMenu(sceneManager());
                return;
            }
            pause(!isPaused());
        }
        // The phases do not move the level then: drawn where it stopped, not between its last two ticks
        if (!engine().time().game().advanced())
            level.hold();

        menus.update(level, isPaused(), engine().options().get(DemoOptions.SMOOTH_SCROLLING));
        camera2D().setZoomLevel(level.zoom());
        if (dive != level.dives()) {
            dive = level.dives();
            follow.snapToTarget();
        }
        if (explosions != level.explosions()) {
            explosions = level.explosions();
            shake.play(shaking());
        }
        hud.update(level, isPaused());
        resizeTheWindow();
    }

    // In virtual pixels
    private Shaking2D shaking() {
        Vector2fTweening decay = new Vector2fTweening();
        decay.setTweeningOption(ETweeningOption.Direct).setTweeningValues(ETweeningType.Linear, ETweeningBehaviour.In)
                .initTwoValue(0.3f, new Vector2f(3f, 3f), new Vector2f());
        return new Shaking2D(decay, engine().random().effects());
    }

    private void resizeTheWindow() {
        if (factor == WINDOW_FACTOR.get())
            return;
        factor = WINDOW_FACTOR.get();
        if (displayBefore == null)
            displayBefore = context().getDisplay();
        context().setDisplay(factor == 0 ? displayBefore : displayBefore.copy().setMode(EWindowMode.WINDOWED)
                .setWindowedSize(WIDTH * factor, HEIGHT * factor));
        // The window is the one of the player again, who may change it
        if (factor == 0)
            displayBefore = null;
    }

    private void pause(boolean paused) {
        Clock game = engine().time().game();
        if (paused)
            game.pause(PAUSE);
        else
            game.resume(PAUSE);
    }

    private boolean isPaused() {
        return engine().time().game().isPausedBy(PAUSE);
    }

    private final class Choices implements SubmarineMenus.IChoices {
        @Override
        public void resume() {
            pause(false);
        }

        // Its effect is seen at the next frame, behind the pause
        @Override
        public void switchScrolling() {
            EngineOptions options = engine().options();
            options.set(DemoOptions.SMOOTH_SCROLLING, !options.get(DemoOptions.SMOOTH_SCROLLING));
        }

        @Override
        public void restart() {
            pause(false);
            level.start();
        }

        @Override
        public void leave() {
            DemoScenes.OpenMenu(sceneManager());
        }
    }

    @Override
    public void display() {
        field.prepare(level);
        setVirtualScene();
        clear();
        field.display(level);
        // The interface is neither shaken nor blurred
        effects.apply();
        if (field.shows(ESubmarineElement.HUD)) {
            hud.display(menus.shown() != null);
            menus.display();
        }
        if (field.shows(ESubmarineElement.HELP))
            demoHelp.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        // Before the lighting is deleted
        if (field != null)
            field.unload();
        super.unload();
        pause(false);
        // Left before its launch, or in the middle of it: only what was made
        if (hud != null)
            hud.unload();
        if (menus != null)
            menus.unload();
        if (level != null)
            level.unload();
        giveTheWindowBack();
    }

    /** What the scene changes of its window, as it was. */
    private static final class WindowSettings {
        private final Vector2i virtualSize;
        private final EScaleMode scaleMode;
        private final ESurfaceResolution resolution;
        private final Color4f borders;

        WindowSettings(WindowContext window) {
            WindowInfo info = window.getWindow().getInfo();
            virtualSize = info.getVirtualSizeCopy();
            scaleMode = info.getScaleMode();
            resolution = info.getSurfaceResolution();
            borders = info.getBorderColor();
        }

        void giveBack(WindowContext window) {
            window.getWindow().setVirtualSize(virtualSize.x, virtualSize.y);
            window.setScaleMode(scaleMode);
            window.setSurfaceResolution(resolution);
            window.setBorderColor(borders);
        }
    }

    SubmarineLevel level() {
        return level;
    }

    SubmarineField field() {
        return field;
    }

    SubmarineMenus menus() {
        return menus;
    }
}
