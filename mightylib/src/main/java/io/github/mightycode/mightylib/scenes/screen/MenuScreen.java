package io.github.mightycode.mightylib.scenes.screen;

import io.github.mightycode.mightylib.graphics.gui.ButtonStyle;
import io.github.mightycode.mightylib.graphics.gui.EGUIState;
import io.github.mightycode.mightylib.graphics.gui.TextMenu;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.IInputs;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.color.ColorList;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * A screen with a title, a message and a menu of texts, all optional, in the middle of the virtual screen over a black
 * veil (60 %): a pause, a confirmation. An entry validated closes the screen, then runs its action. For another
 * layout, extend {@link Screen}.
 *
 * <pre>{@code
 * scene.screens().setPauseScreen(() -> new MenuScreen().setTitle("Pause").add("Resume").add("Quit", this::quit));
 * }</pre>
 */
public final class MenuScreen extends Screen {
    private static final float VEIL_OPACITY = 0.6f;
    // Font size by default: the virtual height divided by this
    private static final float LINES_PER_SCREEN = 24;
    private static final float TITLE_SCALE = 2;
    // Of the virtual width: a longer message is wrapped
    private static final float MESSAGE_WIDTH = 0.8f;
    private static final String NOTHING = "";

    private static final class Entry {
        final String label;
        final Runnable action;
        final boolean closes;

        Entry(String label, Runnable action, boolean closes) {
            this.label = Objects.requireNonNull(label, "label");
            this.action = action;
            this.closes = closes;
        }
    }

    private final List<Entry> entries = new ArrayList<>();
    private String title = NOTHING, message = NOTHING;
    // Kept for the message, whatever it is; 0: only what it takes
    private int messageLines;
    private final Color4f textColor = ColorList.White();
    // null: the font of the interface of the engine; 0: by the virtual height
    private String fontName;
    private float fontSize;
    // null: white texts, the selected one between ">" and "<"
    private ButtonStyle style;
    private Consumer<TextMenu> setup;

    // Null before launch
    private TextMenu menu;
    private Text titleText, messageText;
    // Those the menu reads, given again when setInputs changed them
    private IInputs menuInputs;
    private final Vector2f place = new Vector2f();

    /** An empty screen: give it its entries, then open it. */
    public MenuScreen() {
        setVeil(new Color4f(0, 0, 0, VEIL_OPACITY));
    }

    // ---- Content ----

    /** The text at the top, twice the size of the others; empty for none. It can change while the screen is open. */
    public MenuScreen setTitle(String title) {
        this.title = Objects.requireNonNull(title, "title");
        if (titleText != null)
            titleText.setText(title);
        return this;
    }

    /** The text at the top, empty for none. */
    public String title() { return title; }

    /**
     * The text between the title and the entries, wrapped to the screen; empty for none. It can change while the
     * screen is open.
     */
    public MenuScreen setMessage(String message) {
        this.message = Objects.requireNonNull(message, "message");
        if (messageText != null)
            messageText.setText(message);
        return this;
    }

    /** The text between the title and the entries as it was given, not wrapped; empty for none. */
    public String message() { return message; }

    /**
     * The height kept for the message, in lines, even when it is shorter or empty: the entries stay in place when it
     * changes, under the mouse of a player who clicks. A longer message still takes what it needs. 0 by default: the
     * height of the message. It can change while the screen is open.
     */
    public MenuScreen setMessageLines(int lines) {
        if (lines < 0)
            throw new IllegalArgumentException("A message of " + lines + " lines");

        messageLines = lines;
        return this;
    }

    /** The height kept for the message, in lines; 0 for the one it takes. */
    public int messageLines() { return messageLines; }

    /** An entry that only closes the screen: resume, cancel. */
    public MenuScreen add(String label) {
        return add(label, null);
    }

    /**
     * An entry that closes the screen, then runs the action (null for none): it may open another screen, or change the
     * scene, and the screen is then drawn until the scene is left.
     */
    public MenuScreen add(String label, Runnable action) {
        return add(new Entry(label, action, true));
    }

    /** An entry that runs the action and keeps the screen open: a confirmation or the options opened over it. */
    public MenuScreen addKeepingOpen(String label, Runnable action) {
        return add(new Entry(label, Objects.requireNonNull(action, "action"), false));
    }

    private MenuScreen add(Entry entry) {
        if (menu != null)
            throw new IllegalStateException("The entries are given before the opening; then change those of menu()");

        entries.add(entry);
        return this;
    }

    // ---- Look: before the opening ----

    /** The font of every text, loaded by a batch of the scene; that of the interface of the engine by default. */
    public MenuScreen setFont(String fontName) {
        this.fontName = Objects.requireNonNull(fontName, "fontName");
        return this;
    }

    /**
     * The font size of the message and of the entries, in virtual pixels, half the one of the title; a 24th of the
     * height of the virtual screen by default.
     */
    public MenuScreen setFontSize(float size) {
        if (size <= 0)
            throw new IllegalArgumentException("A font size of " + size);

        fontSize = size;
        return this;
    }

    /** The color of the texts (copied), white by default; the one of the entries is in their style if one is given. */
    public MenuScreen setTextColor(Color4f color) {
        textColor.set(color);
        return this;
    }

    /** The style of the entries: shared, unloaded by its owner. */
    public MenuScreen setStyle(ButtonStyle style) {
        this.style = Objects.requireNonNull(style, "style");
        return this;
    }

    // ---- Sounds: before the opening ----

    /** {@inheritDoc} */
    @Override
    public MenuScreen setMoveSound(String name) {
        super.setMoveSound(name);
        return this;
    }

    /** {@inheritDoc} */
    @Override
    public MenuScreen setValidateSound(String name) {
        super.setValidateSound(name);
        return this;
    }

    /** {@inheritDoc} */
    @Override
    public MenuScreen setBackSound(String name) {
        super.setBackSound(name);
        return this;
    }

    /**
     * What else to change in the menu, once it is made with its entries: its spacing, a disabled entry. A sound given to
     * the menu there wins over the one of the screen.
     */
    public MenuScreen setupMenu(Consumer<TextMenu> setup) {
        this.setup = Objects.requireNonNull(setup, "setup");
        return this;
    }

    /** The menu of the entries, null before the screen is launched. */
    public TextMenu menu() {
        return menu;
    }

    // ---- Hooks ----

    @Override
    protected void launch() {
        float size = fontSize > 0 ? fontSize : screenCamera2D().getViewHeight() / LINES_PER_SCREEN;
        titleText = text(title, size * TITLE_SCALE);
        messageText = text(message, size);

        menu = new TextMenu(context()).setFontSize(size);
        if (fontName != null)
            menu.setFont(fontName);
        if (style != null)
            menu.setStyle(style);
        else
            menu.style().setTextColor(EGUIState.NORMAL, textColor).setTextColor(EGUIState.HOVERED, null)
                    .setTextColor(EGUIState.PRESSED, null);
        for (Entry entry : entries)
            menu.add(entry.label, () -> validated(entry));
        menu.setMoveSound(moveSound()).setValidateSound(validateSound());
        giveInputs();
        if (setup != null)
            setup.accept(menu);

        // Made active, it looks at what is held: the press that opened the screen validates nothing
        menu.setActive(false).setActive(true);
    }

    private Text text(String words, float size) {
        Text text = new Text();
        text.setReferenceCamera(screenCamera2D());
        if (fontName != null)
            text.setFont(fontName);
        return text.setFontSize(size).setColor(textColor).setAlignment(ETextAlignment.Center)
                .setReference(EDirection.Up).setText(words);
    }

    private void giveInputs() {
        IInputs drivers = drivers();
        if (drivers != menuInputs) {
            menuInputs = drivers;
            menu.setInputs(drivers);
        }
    }

    // Closed first: a screen the action opens is over what is below this one
    private void validated(Entry entry) {
        if (entry.closes)
            close();
        if (entry.action != null)
            entry.action.run();
    }

    @Override
    protected void update() {
        giveInputs();
        // Where the rows are drawn now: the mouse selects them
        layout();
        menu.update();
    }

    // At each tick and frame: a text, the entries shown or the virtual size may change. Nothing allocated, nothing laid
    // out again when nothing changed
    private void layout() {
        float width = screenCamera2D().getViewWidth();
        messageText.setMaxWidth(width * MESSAGE_WIDTH);
        float line = messageText.lineHeight();
        boolean titled = !titleText.text().isEmpty(), told = !messageText.text().isEmpty();
        float titleHeight = titled ? titleText.size().y + line : 0;
        float messageHeight = Math.max(told ? messageText.size().y : 0, messageLines * line);
        if (messageHeight > 0)
            messageHeight += line;
        boolean listed = !menu.entries().isEmpty();
        float menuHeight = listed ? line + menu.height() : 0;

        float y = (screenCamera2D().getViewHeight() - titleHeight - messageHeight - menuHeight) * 0.5f;
        titleText.setPosition(place.set(width * 0.5f, y));
        messageText.setPosition(place.set(width * 0.5f, y + titleHeight));
        menu.setPosition(width * 0.5f, y + titleHeight + messageHeight + line * 0.5f);
    }

    @Override
    protected void display() {
        layout();
        titleText.display();
        messageText.display();
        menu.display();
    }

    @Override
    protected void unload() {
        // Its launch may have failed on the way
        if (titleText != null)
            titleText.unload();
        if (messageText != null)
            messageText.unload();
        if (menu != null)
            menu.unload();
    }

    @Override
    protected void onCovered() { menu.setActive(false); }

    @Override
    protected void onUncovered() { menu.setActive(true); }
}
