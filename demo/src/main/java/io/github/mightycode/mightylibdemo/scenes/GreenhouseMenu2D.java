package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.gui.Button;
import io.github.mightycode.mightylib.graphics.gui.GUI;
import io.github.mightycode.mightylib.graphics.gui.GUIGroup;
import io.github.mightycode.mightylib.graphics.gui.ScrollList;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.saves.SaveResult;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.screen.MenuScreen;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.color.ColorList;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import io.github.mightycode.mightylibdemo.main.DemoPlugin;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.GreenhouseGames;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.GreenhouseLook;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.NewGameScreen;

import java.io.IOException;
import java.util.List;
import java.util.stream.Collectors;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE;

/**
 * The menu of the greenhouses of the player ({@link GreenhouseGames}), which {@link Greenhouse2D} then plays: the save
 * played goes from a scene to the other. A line validated chooses its game, that "Play" and "Delete" are for: moving the
 * mouse to a button over the other lines does not change it. A fixed interface: no free camera.
 * Check: python tools/scenario.py "scene GreenhouseMenu2D" wait-loaded "saves list" "?gl text"
 */
public class GreenhouseMenu2D extends Scene {
    private static final int LEFT = 40, TOP = 88, LIST_WIDTH = 800, LIST_HEIGHT = 560, ROW = 40;
    private static final int SIDE = 880, SIDE_WIDTH = 360, BUTTON_HEIGHT = 40;

    private GreenhouseGames games;
    private GreenhouseLook look;
    private GUIGroup group;
    private ScrollList list;
    private Button resume, create, achievements, play, delete, back;
    private Text title, empty, details, said;
    private DemoHelp demoHelp;
    // The slots of the rows, in their order
    private List<String> slots = List.of();
    // The slot of the row under the selection of the player, then the one they validated; null for none
    private String row, chosen;
    // The player has moved the selection themselves: it no longer goes to the obvious button by itself
    private boolean moved;
    // The one selected for them, which is no move of theirs
    private Button obvious;

    @Override
    protected String[] getInvolvedBatch() { return new String[]{"greenhouse"}; }

    @Override
    public void launch(String[] args) {
        setClearColor(0.16f, 0.24f, 0.2f);
        demoHelp = DemoHelp.of(this);
        demoHelp.keys("Arrows, left stick, DPAD or mouse: a greenhouse or a button",
                        demoHelp.key(GLFW_KEY_ENTER) + ", SOUTH or click on a greenhouse: chooses it, to play it or "
                                + "to delete it",
                        demoHelp.key(GLFW_KEY_ESCAPE) + " or EAST: back to the menu of the demo")
                .commands("saves list", "saves show greenhouse-1",
                        "-Ddemo.herbs=off at the launch: without the mod of the basil");

        look = new GreenhouseLook();
        title = text(LEFT, 24, GreenhouseLook.LARGE, ColorList.White()).setText("Greenhouses");
        empty = text(LEFT + 16, TOP + 12, GreenhouseLook.SMALL, GreenhouseLook.DIMMED);
        details = text(SIDE, 232, GreenhouseLook.SMALL, ColorList.White());
        said = text(LEFT, 672, GreenhouseLook.SMALL, new Color4f(1f, 0.85f, 0.35f, 1f));

        group = new GUIGroup(context()).setMoveSound(resources().getResource(SoundData.class, "menumove"))
                .setValidateSound(resources().getResource(SoundData.class, "menuvalidate"))
                .onBack(this::leave);
        list = group.add(new ScrollList(context(), LEFT, TOP, LIST_WIDTH, LIST_HEIGHT, ROW,
                EngineResources.PIXEL_FONT, GreenhouseLook.SMALL)).setRowStyle(look.rows());
        resume = button("Continue", TOP);
        create = button("New greenhouse", TOP + 52);
        achievements = button("Achievements", TOP + 104);
        play = button("Play", 400);
        // Far from the button that plays
        delete = button("Delete", 540);
        back = button("Menu of the demo", TOP + LIST_HEIGHT - BUTTON_HEIGHT);

        games = new GreenhouseGames(engine().saves());
        group.onSelectionChanged(selected -> moved |= selected != obvious);
        moved = false;
        show();
    }

    private Text text(float x, float y, int size, Color4f color) {
        return GreenhouseLook.text(screenCamera2D(), x, y, size, color);
    }

    private Button button(String label, float y) {
        return group.add(look.button(context(), label, SIDE, y, SIDE_WIDTH, BUTTON_HEIGHT));
    }

    // ---- What is shown ----

    // The rows as they are now, the selection on the same game
    private void show() {
        List<GreenhouseGames.Line> lines = games.lines();
        List<String> before = slots;
        slots = lines.stream().map(GreenhouseGames.Line::slot).collect(Collectors.toList());
        int first = list.getFirstVisible();
        list.setItems(lines.stream().map(GreenhouseGames.Line::text).collect(Collectors.toList()));
        if (!slots.isEmpty()) {
            list.scrollTo(first);
            // The one after a game deleted; the first until the player goes to the list
            int index = row == null ? 0 : slots.contains(row) ? slots.indexOf(row) : before.indexOf(row);
            list.setSelected(Math.max(0, Math.min(index, slots.size() - 1)));
        }
        empty.setText(!lines.isEmpty() ? "" : games.failure() != null ? "The folder of the saves can't be read"
                : games.isReading() ? "..." : "No greenhouse yet");
        showChoice();
        if (!moved) {
            // Neither can be pressed before the names of the slots are known
            obvious = resume.isEnabled() ? resume : create;
            group.select(obvious);
        }
    }

    private void showChoice() {
        GreenhouseGames.Line line = chosen();
        details.setText(line == null ? "" : line.details());
        resume.setText(games.canContinue() ? "Continue: " + titleOf(games.latest()) : "Continue")
                .setEnabled(games.canContinue());
        create.setEnabled(games.canCreate());
        play.setEnabled(line != null && line.isPlayable());
        delete.setEnabled(line != null);
    }

    private GreenhouseGames.Line line(String slot) {
        for (GreenhouseGames.Line line : games.lines()) {
            if (line.slot().equals(slot))
                return line;
        }
        return null;
    }

    // Null for none
    private GreenhouseGames.Line chosen() { return chosen == null ? null : line(chosen); }

    private String titleOf(String slot) {
        GreenhouseGames.Line line = line(slot);
        return line == null ? slot : line.title();
    }

    // ---- Tick ----

    @Override
    public void update() {
        super.update();
        if (games.update())
            show();

        group.setActive(screens().isEmpty());
        group.update();
        if (!group.isActive())
            return;
        if (group.selected() == list && list.getSelected() != null)
            row = slots.get(list.getSelected());
        GUI activated = group.activated();
        if (activated == list && list.getActivated() != null)
            choose(slots.get(list.getActivated()));
        else if (activated == resume)
            play(games.latest());
        else if (activated == create)
            screens().open(MenuSounds.On(new NewGameScreen(look, games.proposedTitle(), this::start)));
        else if (activated == achievements)
            screens().open(look.achievements());
        else if (activated == play)
            play(chosen);
        else if (activated == delete)
            askDeletion();
        else if (activated == back)
            leave();
    }

    private void choose(String slot) {
        chosen = slot;
        row = slot;
        said.setText("");
        showChoice();
        group.select(play.isEnabled() ? play : delete);
    }

    private void play(String slot) {
        GreenhouseGames.Line line = line(slot);
        List<String> missing = line == null ? List.of() : line.missingPlugins();
        if (missing.isEmpty()) {
            load(slot);
            return;
        }
        screens().open(MenuSounds.On(new MenuScreen().setTitle("Play without " + String.join(", ", missing) + "?")
                .setMessage("What it left in " + line.title() + " is kept, but the end of the season clears its plants.")
                .add("Not now")
                .add("Play", () -> load(slot))));
    }

    private void load(String slot) {
        String problem;
        try {
            SaveResult result = games.play(slot);
            if (result.hasSave()) {
                openGame();
                return;
            }
            problem = result.toString();
        } catch (IOException e) {
            problem = e.toString();
        }
        Logger.Warn(DemoPlugin.CATEGORY, "The greenhouse " + slot + " can't be played: " + problem);
        said.setText(titleOf(slot) + " can't be read: its file stays as it is");
    }

    private void start(String name) {
        games.create(name);
        openGame();
    }

    private void openGame() { sceneManager().setNewScene(new Greenhouse2D(), new String[]{}); }

    private void askDeletion() {
        String slot = chosen;
        // The first entry is the one selected
        screens().open(MenuSounds.On(new MenuScreen().setTitle("Delete " + titleOf(slot) + "?")
                .setMessage("It can't be brought back.")
                .add("Keep")
                .add("Delete", () -> delete(slot))));
    }

    private void delete(String slot) {
        said.setText(titleOf(slot) + " is deleted");
        // A failure is reported by the data of the player (WARNING), and the list read again shows the game
        games.delete(slot);
        chosen = null;
        show();
        // The next one, for the lines read again, where the game deleted no longer is
        row = slots.isEmpty() ? null : slots.get(list.getSelected());
        group.select(slots.isEmpty() ? create : list);
    }

    private void leave() { DemoScenes.OpenMenu(sceneManager()); }

    // ---- Drawing ----

    @Override
    public void display() {
        setVirtualScene();
        clear();
        group.display();
        for (Text text : new Text[]{title, empty, details, said})
            text.display();
        demoHelp.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();
        if (group != null)
            group.unload();
        for (Text text : new Text[]{title, empty, details, said}) {
            if (text != null)
                text.unload();
        }
        if (look != null)
            look.unload();
    }

    GreenhouseGames games() { return games; }

    GUIGroup group() { return group; }

    ScrollList list() { return list; }

    /** The game "Play" and "Delete" are for, null for none. */
    String chosenSlot() { return chosen; }

    /** Continue, New greenhouse, Play, Delete, Menu of the demo. */
    List<Button> buttons() { return List.of(resume, create, play, delete, back, achievements); }

    String said() { return said.text(); }
}
