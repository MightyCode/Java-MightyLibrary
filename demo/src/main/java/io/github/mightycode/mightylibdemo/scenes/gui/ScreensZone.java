package io.github.mightycode.mightylibdemo.scenes.gui;

import io.github.mightycode.mightylib.graphics.gui.Button;
import io.github.mightycode.mightylib.graphics.gui.ButtonStyle;
import io.github.mightycode.mightylib.graphics.gui.ColorDrawable;
import io.github.mightycode.mightylib.graphics.gui.EGUIState;
import io.github.mightycode.mightylib.graphics.gui.GUI;
import io.github.mightycode.mightylib.graphics.gui.GUIGroup;
import io.github.mightycode.mightylib.graphics.gui.TextMenuEntry;
import io.github.mightycode.mightylib.inputs.MenuActions;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.screen.MenuScreen;
import io.github.mightycode.mightylib.scenes.screen.OptionsScreen;
import io.github.mightycode.mightylib.scenes.screen.RollingScreen;
import io.github.mightycode.mightylib.scenes.screen.Screen;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.scenes.MenuSounds;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Buttons that open screens over the scene: a menu with a confirmation and the options of the player (those of the
 * engine and of the demo, on the screen of the engine) over it, a screen that does not pause the game (the square of
 * the zone widgets goes on), one that loads its own batch, texts that go up by themselves, one sliding from each edge,
 * one whose level changes by Left and Right, under a message that comes and goes above entries that stay in place.
 */
public final class ScreensZone {
    private static final float WIDTH = 106, HEIGHT = 40, GAP = 8, TRANSITION = 0.35f;
    private static final int COLUMNS = 5;
    private static final String[] LEVELS = {"Easy", "Normal", "Hard"};
    // The levels before it are won, those after it are locked
    private static final int LEVEL_REACHED = 1;

    private final Scene scene;
    private final float x, y;
    private GUIGroup group;
    private ButtonStyle style;
    // Beside a level won
    private ColorDrawable mark;
    private int level;
    private final Map<GUI, Supplier<Screen>> screens = new HashMap<>();

    // rect = {left, top, width, height} in virtual pixels
    public ScreensZone(Scene scene, float[] rect) {
        this.scene = scene;
        x = rect[0];
        y = rect[1];
    }

    public void launch() {
        group = new GUIGroup(scene.context());
        style = new ButtonStyle().setBackground(new ColorDrawable(new Color4f(0.25f, 0.28f, 0.36f, 1f))
                        .setColor(EGUIState.HOVERED, new Color4f(0.3f, 0.45f, 0.75f, 1f)))
                .setTextColor(EGUIState.NORMAL, new Color4f(1f));
        mark = new ColorDrawable(new Color4f(1f, 0.8f, 0.2f, 1f));
        button("Stack", this::menu);
        button("No pause", () -> notice("The game goes on").setVeil(new Color4f(0, 0, 0, 0.3f)).setPausesGame(false));
        button("Its own batch", PictureScreen::new);
        button("Fade", () -> notice("A veil").setVeil(new Color4f(0.2f, 0, 0.1f, 0.8f), TRANSITION));
        button("Rolling", ScreensZone::credits);
        for (EDirection edge : new EDirection[]{EDirection.Left, EDirection.Right, EDirection.Up, EDirection.Down})
            button("From " + edge.name().toLowerCase(Locale.ROOT), () -> notice("From an edge")
                    .setVeil(new Color4f(0, 0, 0, 0.6f), TRANSITION).setSlide(edge, TRANSITION));
        button("Levels", this::levels);
        giveKeys(false);
    }

    private void button(String label, Supplier<Screen> screen) {
        int index = screens.size();
        Button button = group.add(new Button(scene.context(), style));
        button.setPosition(x + 8 + index % COLUMNS * (WIDTH + GAP), y + 8 + index / COLUMNS * (HEIGHT + GAP))
                .setSize(WIDTH, HEIGHT).setText(label).text().setFontSize(15);
        screens.put(button, screen);
    }

    private static MenuScreen notice(String title) {
        return MenuSounds.On(new MenuScreen().setTitle(title).add("Close"));
    }

    // Longer than the screen: it goes out of it at both ends; read at the pace of the player after Up
    private static Screen credits() {
        RollingScreen screen = new RollingScreen().setStopsOnUp(true)
                .addTitle("MightyLibrary").add("The demo of the engine").addSpace(60);
        for (String system : new String[]{"Rendering", "Texts", "Interface", "Sounds", "Physics", "Entities", "Scripts"})
            screen.addTitle(system).add("Down: faster, up: back, then still until down\n"
                    + "Escape, Enter or a click: close").addSpace(60);
        return MenuSounds.On(screen);
    }

    private Screen menu() {
        return MenuSounds.On(new MenuScreen().setTitle("Menu").add("Resume")
                .addKeepingOpen("Options", () -> scene.screens().open(OptionsScreen.IDENTIFIER))
                .addKeepingOpen("Close all", () -> scene.screens().open(confirmation())));
    }

    // Left and Right on the level show the one before and the next one, as each press: its message comes and goes, the
    // entries stay under the mouse
    private Screen levels() {
        MenuScreen screen = MenuSounds.On(new MenuScreen().setTitle("Levels").setMessageLines(1));
        return screen.setupMenu(menu -> {
            menu.entries().get(0).onSide(direction -> changeLevel(screen, direction == EDirection.Right ? 1 : -1));
            showLevel(screen, menu.entries().get(0));
        }).addKeepingOpen("", () -> changeLevel(screen, 1)).add("Close");
    }

    private void changeLevel(MenuScreen screen, int way) {
        level = Math.floorMod(level + way, LEVELS.length);
        showLevel(screen, screen.menu().entries().get(0));
    }

    private void showLevel(MenuScreen screen, TextMenuEntry entry) {
        entry.setLabel("Level: " + LEVELS[level]).setIconAfter(level < LEVEL_REACHED ? mark : null, 14, 14);
        screen.setMessage(level > LEVEL_REACHED ? "Win against " + LEVELS[level - 1] + " to unlock" : "");
    }

    private Screen confirmation() {
        return MenuSounds.On(new MenuScreen().setMessage("Close the menu too?")
                .add("Yes", () -> scene.screens().closeAll()).add("No"));
    }

    /** The arrows, Enter and the gamepad drive the buttons, or the mouse only. */
    public void giveKeys(boolean given) {
        if (given)
            group.setupActions(MenuActions.UP, MenuActions.DOWN, MenuActions.LEFT, MenuActions.RIGHT,
                    MenuActions.VALIDATE, null, null, null);
        else
            group.setupActions(null, null, null, null, null, null, null, null);
    }

    public void update() {
        group.update();
        Supplier<Screen> asked = screens.get(group.activated());
        if (asked != null)
            scene.screens().open(asked.get());
    }

    /** How many screens are open. */
    public String state() { return "Open screens: " + scene.screens().screens().size(); }

    public void display() { group.display(); }

    public void unload() {
        if (group == null)
            return;
        group.unload();
        screens.clear();
        style.unload();
        mark.unload();
        group = null;
    }
}
