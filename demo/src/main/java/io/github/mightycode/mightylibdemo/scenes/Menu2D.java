package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.gui.Button;
import io.github.mightycode.mightylib.graphics.gui.ButtonStyle;
import io.github.mightycode.mightylib.graphics.gui.EGUIState;
import io.github.mightycode.mightylib.graphics.gui.GUI;
import io.github.mightycode.mightylib.graphics.gui.GUIGroup;
import io.github.mightycode.mightylib.graphics.gui.ScrollList;
import io.github.mightycode.mightylib.graphics.gui.TextField;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.graphics.text.TextWrap;
import io.github.mightycode.mightylib.inputs.MouseManager;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningBehaviour;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningOption;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningType;
import io.github.mightycode.mightylib.physics.tweenings.type.FloatTweening;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.scenes.DefaultLoadingScene;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.SceneRegistry;
import io.github.mightycode.mightylib.scenes.TemplateSceneLoading;
import io.github.mightycode.mightylib.sounds.SoundSettings;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.math.MightyMath;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.DemoPlugin;
import org.joml.Vector2f;
import org.joml.Vector2i;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;


/**
 * The menu of the demo: a field that filters the scenes, the list of the scenes, a panel that describes the one
 * chosen, and Quit. It shows how a game reads the scenes registered by the plugins (Engine.scenes: DemoScenes, with
 * their descriptions) and talks to the engine with its commands: a choice runs "scene <identifier>" (or "exit")
 * through Commands.execute, which works on the window of this scene. A command that fails writes its message in red in
 * the panel.
 * Its four elements are in a GUIGroup, driven by the arrows, Tab, Enter and Escape, by a gamepad or by the mouse
 * (MenuActions): the field (Enter starts typing; then Enter launches the first scene of the list, Escape or a click
 * elsewhere give the focus back, Down goes to the list), the button of the sort, the list, Quit. The sort goes by group
 * (the one each scene declares in DemoScenes, shown with its kind in the panel), by name, last added, last modified
 * (dates read from git by SceneHistory, in a worker). The filter looks at the names and at the groups; an image
 * reference is listed only when it names it. The panel lists the zones of a scene under its description; the wheel over
 * it scrolls a summary too long for it (SummaryScroll).
 */
public class Menu2D extends Scene {
    private static final SoundSettings SELECT_SOUND = new SoundSettings("selectogg").node("noise").volume(0.2f);

    private static final Color4f PANEL_COLOR = new Color4f(0.1f, 0.25f, 0.55f, 1f);
    private static final Color4f TEXT_COLOR = new Color4f(1f, 1f, 1f, 1f);
    private static final Color4f ERROR_COLOR = new Color4f(1f, 0.4f, 0.35f, 1f);
    private static final Color4f GROUP_COLOR = new Color4f(0.75f, 0.88f, 1f, 1f);

    // Kept from one visit of the menu to the next: the dates do not change while the demo runs
    private static volatile Map<String, SceneHistory.Dates> sceneDates;
    private static SceneChoices.ESort lastSort = SceneChoices.ESort.GROUP;

    // The reading of the dates by this visit of the menu, cancelled with it; null when they are already known
    private SceneHistory history;

    private SceneChoices choices;
    // By relative class name (SceneChoices.Entry.name): the description, then one line per zone
    private Map<String, String> summaries;
    private Map<String, Identifier> identifiers;
    // The scenes of the list now (the filter applied)
    private List<SceneChoices.Entry> shown;

    // The four elements below, in the order of Tab
    private GUIGroup elements;
    private TextField field;
    private ScrollList sceneList;
    private Button buttonQuit;
    private Button buttonSort;
    // The style of both buttons: a text, gray while hovered
    private ButtonStyle textButtons;
    private RectangleRenderer panel;
    private Text panelTitle;
    // The group and the kind of the scene, under its name
    private Text panelGroup;
    private Text panelText;
    // "Lines 1-14 of 20 (wheel)" when the summary is longer than the panel
    private Text panelPosition;
    private float panelTextWidth;
    private SummaryScroll panelScroll;
    // Left, top, right, bottom of the panel: the wheel over it scrolls the summary
    private final Vector4f panelBounds = new Vector4f();
    // What the panel says now, before the wrapping
    private String panelContent;
    private Text title;
    private Text version;

    private FloatTweening rotation;

    // Written in red in the panel while the panel is about the scene it happened for (errorKey)
    private String error;
    private String errorKey;
    private boolean errorShown;

    // For the sound of the selection
    private GUI lastElement;
    private Integer lastRow;
    // A scene was launched: the menu ends with this tick
    private boolean leaving;

    @Override
    protected TemplateSceneLoading createLoadingScene(String[] args) {
        // Plain gray screen at the start of the program
        if (args.length > 0 && args[0].equals("start"))
            return new DefaultLoadingScene();

        return super.createLoadingScene(args);
    }

    @Override
    public void launch(String[] args) {
        /// SCENE INFORMATION ///

        context().getMouseManager().setCursor(true);

        camera3D().setPos(new Vector3f(0, 0, 0));
        setClearColor(52, 189, 235, 1f);

        /// DATA ///

        // The scenes registered by the plugins, but this one: nothing to maintain here when one is added
        List<String> names = new ArrayList<>();
        summaries = new HashMap<>();
        identifiers = new HashMap<>();
        // Declared by the demo for its scenes: a scene of another plugin has none
        Map<String, EDemoGroup> groups = new HashMap<>();
        Map<String, EDemoKind> kinds = new HashMap<>();
        for (SceneRegistry.Entry entry : engine().scenes().entries()) {
            String name = DemoScenes.RelativeName(entry.type());
            names.add(name);
            identifiers.put(name, entry.identifier());
            DemoScenes.Entry<?> declared = DemoScenes.Find(entry.type());
            summaries.put(name, SummaryScroll.Summary(entry.description(),
                    declared == null ? Collections.emptyList() : declared.zones()));
            if (declared != null) {
                groups.put(name, declared.group());
                kinds.put(name, declared.kind());
            }
        }

        choices = new SceneChoices(names, Set.of(DemoScenes.RelativeName(Menu2D.class)));
        choices.setCategories(groups, kinds);
        choices.setSort(lastSort);
        if (sceneDates != null) {
            choices.setDates(sceneDates);
        } else {
            history = new SceneHistory();
            engine().workers().supply(history::read).thenAcceptAsync(dates -> {
                // Cancelled: read again by the next visit of the menu
                if (dates == null)
                    return;

                sceneDates = dates;
                // The menu may be gone (unload sets choices to null)
                if (choices != null) {
                    choices.setDates(dates);
                    refilter();
                }
            }, engine().mainThread().executor()).exceptionally(error -> {
                // Without dates, the menu keeps its other sorts
                Logger.LogException("Can't read the dates of the scenes", error);
                return null;
            });
        }
        shown = choices.entries();

        /// RENDERERS ///

        Vector2i windowSize = context().getWindow().getInfo().getVirtualSizeCopy();

        title = new Text();
        title.setAlignment(ETextAlignment.Center)
                .setReference(EDirection.None)
                .setFontSize(80)
                .setPosition(new Vector2f(windowSize.x * 0.5f, windowSize.y * 0.09f))
                .setText("MightyLibrary");

        version = new Text();
        version.setAlignment(ETextAlignment.Right)
                .setReference(EDirection.RightDown)
                .setFontSize(18)
                .setColor(GROUP_COLOR)
                .setPosition(new Vector2f(windowSize.x - 12f, windowSize.y - 8f))
                .setText(engine().projectVersion().release());

        float left = windowSize.x * 0.07f;
        float top = windowSize.y * 0.22f;
        float listWidth = windowSize.x * 0.42f;
        float fieldHeight = 54f;
        float listTop = top + fieldHeight + 10f;
        float bottom = windowSize.y * 0.86f;

        elements = new GUIGroup(context()).onBack(this::quit);

        float sortWidth = 230f;
        field = elements.add(new TextField(context(), left, top, listWidth - sortWidth - 10f, fieldHeight,
                engine().config().getDefaultFont(), 30));
        field.setHint("Filter the scenes...");

        textButtons = ButtonStyle.textOnly();
        buttonSort = elements.add(new Button(context(), textButtons));
        buttonSort.setPosition(left + listWidth - sortWidth, top).setSize(sortWidth, fieldHeight).text()
                .setFontSize(26);
        refreshSortButton();

        sceneList = elements.add(new ScrollList(context(), left, listTop, listWidth, bottom - listTop, 50f,
                engine().config().getDefaultFont(), 30));
        sceneList.setItems(labelsOf(shown));

        float panelLeft = left + listWidth + 40f;
        float panelWidth = windowSize.x - left - panelLeft;
        float padding = 20f;

        panel = new RectangleRenderer("colorShape2D");
        panel.setColorMode(PANEL_COLOR);
        panel.setPosition(new Vector2f(panelLeft, top));
        panel.setSizePix(panelWidth, bottom - top);

        panelTitle = new Text();
        panelTitle.setFontSize(38)
                .setReference(EDirection.LeftUp)
                .setAlignment(ETextAlignment.Left)
                .setColor(TEXT_COLOR)
                .setPosition(new Vector2f(panelLeft + padding, top + padding));

        panelGroup = new Text();
        panelGroup.setFontSize(22)
                .setReference(EDirection.LeftUp)
                .setAlignment(ETextAlignment.Left)
                .setColor(GROUP_COLOR)
                .setPosition(new Vector2f(panelLeft + padding, top + padding + 48f));

        // Wrapped here (panelTextWidth), and only the lines that fit are given to the text: the wheel moves them
        float panelTextTop = top + padding + 86f;
        panelTextWidth = panelWidth - 2 * padding;
        panelText = new Text();
        panelText.setFontSize(22)
                .setReference(EDirection.LeftUp)
                .setAlignment(ETextAlignment.Left)
                .setColor(TEXT_COLOR)
                .setPosition(new Vector2f(panelLeft + padding, panelTextTop));

        panelPosition = new Text();
        panelPosition.setFontSize(18)
                .setReference(EDirection.RightDown)
                .setAlignment(ETextAlignment.Right)
                .setColor(GROUP_COLOR)
                .setPosition(new Vector2f(panelLeft + panelWidth - padding, bottom - padding * 0.5f));

        float positionHeight = 28f;
        panelScroll = new SummaryScroll(
                (int) ((bottom - padding - positionHeight - panelTextTop) / panelText.lineHeight()));
        panelBounds.set(panelLeft, top, panelLeft + panelWidth, bottom);

        float quitWidth = 220f, quitHeight = 56f;
        buttonQuit = elements.add(new Button(context(), textButtons));
        buttonQuit.setPosition(windowSize.x * 0.5f - quitWidth * 0.5f, windowSize.y * 0.93f - quitHeight * 0.5f)
                .setSize(quitWidth, quitHeight).setText("Quit").text().setFontSize(40);

        rotation = new FloatTweening();
        rotation.setTweeningOption(ETweeningOption.LoopReversed)
                .setTweeningValues(ETweeningType.Sinusoidal, ETweeningBehaviour.InOut)
                .initTwoValue(2, 0f, MightyMath.PI_FLOAT * 2f);

        refreshPanel();
    }

    private static List<String> labelsOf(List<SceneChoices.Entry> entries) {
        List<String> labels = new ArrayList<>();
        for (SceneChoices.Entry entry : entries)
            labels.add(entry.label());

        return labels;
    }

    private void refreshSortButton() {
        String label = "Sort: " + choices.sort().label();
        buttonSort.setText(label);
    }

    private void nextSort() {
        lastSort = choices.sort().next();
        choices.setSort(lastSort);
        refreshSortButton();
        // The selection stays on the same scene (ScrollList.setItems)
        refilter();
    }

    // The filter or the sort changed: the list shows the scenes that match in order
    private void refilter() {
        shown = choices.filter(field.getText());
        sceneList.setItems(labelsOf(shown));
        error = null;
    }

    @Override
    public void update() {
        super.update();

        elements.update();

        boolean filterChanged = field.isChanged();
        if (filterChanged)
            refilter();
        if (field.isSubmitted())
            launchScene(shown.isEmpty() ? null : shown.get(0));

        Integer activated = sceneList.getActivated();
        if (activated != null)
            launchScene(shown.get(activated));
        if (buttonSort.isActivated())
            nextSort();
        if (buttonQuit.isActivated())
            quit();

        MouseManager mouse = context().getMouseManager();
        // Positive y: wheel up, so the summary goes toward its start (like the list)
        float wheel = mouse.getMouseScroll().y;
        if (wheel != 0 && mouse.posX() >= panelBounds.x && mouse.posX() <= panelBounds.z
                && mouse.posY() >= panelBounds.y && mouse.posY() <= panelBounds.w)
            panelScroll.scroll(-Math.round(wheel * 2f));

        buttonQuit.setText(buttonQuit.state() == EGUIState.NORMAL ? "Quit" : "->Quit<-");
        refreshPanel();

        rotation.update();
        buttonQuit.text().setRotation(rotation.value(), new Vector3f(0, 0, 1));

        // A sound when the choice changes, not when the filter changes it
        GUI element = elements.selected();
        Integer row = sceneList.getSelected();
        if (lastElement != null && !filterChanged && (element != lastElement || !Objects.equals(row, lastRow)))
            // The choice of a click opens its scene at once: the sound goes on after the menu
            engine().sound().play(leaving ? SELECT_SOUND.copy().acrossScenes() : SELECT_SOUND);
        lastElement = element;
        lastRow = row;
    }

    // The engine's way to change scenes: its command, as the console would run it
    private void launchScene(SceneChoices.Entry entry) {
        if (entry == null) {
            fail("No scene to launch: nothing matches \"" + field.getText() + "\".");
            return;
        }

        CommandResult result = engine().commands().execute("scene " + identifiers.get(entry.name()));
        leaving = result.isSuccess();
        if (!leaving)
            fail(result.getMessage());
    }

    private void quit() {
        CommandResult result = engine().commands().execute("exit");
        if (!result.isSuccess())
            fail(result.getMessage());
    }

    // In the panel, and in the log
    private void fail(String message) {
        error = message;
        errorKey = currentKey();
        Logger.Warn(DemoPlugin.CATEGORY, "Menu: " + message);
    }

    // The scene the panel is about : the one under the mouse, otherwise the selected one
    private String currentKey() {
        Integer row = sceneList.getActive();
        return row == null ? "" : shown.get(row).name();
    }

    private void refreshPanel() {
        // Another choice: the error is old news
        if (error != null && !Objects.equals(errorKey, currentKey()))
            error = null;

        Integer row = sceneList.getActive();
        SceneChoices.Entry entry = row == null ? null : shown.get(row);

        boolean inError = error != null;
        if (inError != errorShown) {
            errorShown = inError;
            panelText.setColor(inError ? ERROR_COLOR : TEXT_COLOR);
        }

        String content;
        if (inError) {
            panelTitle.setText("Error");
            panelGroup.setText("");
            content = error;
        } else if (entry == null) {
            panelTitle.setText("No scene");
            panelGroup.setText("");
            content = "No scene matches the filter.";
        } else {
            panelTitle.setText(entry.label());
            panelGroup.setText(GroupLine(entry));
            content = summaries.get(entry.name());
        }

        // Wrapped again only when the panel says something else
        if (!content.equals(panelContent)) {
            panelContent = content;
            panelScroll.setText(TextWrap.Wrap(content, panelTextWidth, panelText::measureWidth));
        }
        panelText.setText(panelScroll.visibleText());
        panelPosition.setText(panelScroll.position());
    }

    // "2D rendering - Testbed"; empty for a scene of another plugin, which declares neither
    private static String GroupLine(SceneChoices.Entry entry) {
        if (entry.group() == null || entry.kind() == null)
            return "";

        return entry.group().label() + " - " + entry.kind().label();
    }

    @Override
    public void display() {
        super.setVirtualScene();
        clear();
        super.display();

        title.display();
        version.display();
        panel.display();
        panelTitle.display();
        panelGroup.display();
        panelText.display();
        panelPosition.display();
        elements.display();

        super.setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();

        // git does not outlive the menu: the stop of the engine would wait for it
        if (history != null) {
            history.cancel();
            history = null;
        }

        if (title != null)
            title.unload();
        if (version != null)
            version.unload();
        if (panel != null)
            panel.unload();
        if (panelTitle != null)
            panelTitle.unload();
        if (panelGroup != null)
            panelGroup.unload();
        if (panelText != null)
            panelText.unload();
        if (panelPosition != null)
            panelPosition.unload();
        // Gives the focus back if the scene is left while typing
        if (elements != null)
            elements.unload();
        if (textButtons != null)
            textButtons.unload();
        choices = null;
    }
}
