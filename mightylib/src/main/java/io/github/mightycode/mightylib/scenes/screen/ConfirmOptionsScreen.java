package io.github.mightycode.mightylib.scenes.screen;

import io.github.mightycode.mightylib.graphics.gui.ButtonStyle;
import io.github.mightycode.mightylib.graphics.gui.EGUIState;
import io.github.mightycode.mightylib.graphics.gui.TextMenu;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.IInputs;
import io.github.mightycode.mightylib.inputs.MenuActions;
import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.color.ColorList;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;

import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.IntFunction;

/**
 * Asks the player to keep the options changed that wait for a confirmation ({@link EngineOptions#unconfirmed}): a
 * question, the seconds left, then "Keep" and "Revert", in the middle of the virtual screen over a black veil. Going
 * back ({@link MenuActions#BACK}) reverts, and it closes by itself once nothing waits any more: at the end of the delay,
 * the engine reverts the options. Its texts and its look are given before the opening; for another layout, extend
 * {@link Screen}.
 *
 * <pre>{@code
 * // In the update of the screen of the options, which is not called under another one
 * if (!engine().options().unconfirmed().isEmpty())
 *     stack().open(new ConfirmOptionsScreen());
 * }</pre>
 *
 * <p>A scene is updated under its screens: there, open it only if {@code screens().isEmpty()}.</p>
 */
public final class ConfirmOptionsScreen extends Screen {
    private static final float VEIL_OPACITY = 0.8f;
    // Font size by default: the virtual height divided by this
    private static final float LINES_PER_SCREEN = 24;
    // Of the virtual width: a longer text is wrapped
    private static final float TEXT_WIDTH = 0.8f;

    private String question = "Keep these settings?";
    private IntFunction<String> countdown = seconds -> "Reverting in " + seconds + " s";
    private String keepLabel = "Keep", revertLabel = "Revert";
    private final Color4f textColor = ColorList.White();
    // null: the font of the interface of the engine; 0: by the virtual height
    private String fontName;
    private float fontSize;
    // null: white texts, the selected one between ">" and "<"
    private ButtonStyle style;
    private Consumer<TextMenu> setup;

    // Null before launch
    private TextMenu menu;
    private Text questionText, countdownText;
    // The seconds written, -1 before the first ones
    private int secondsShown = -1;
    // Those the menu reads, given again when setInputs changed them
    private IInputs menuInputs;
    private final Vector2f place = new Vector2f();

    /** The screen with its English texts. */
    public ConfirmOptionsScreen() {
        setVeil(new Color4f(0, 0, 0, VEIL_OPACITY));
    }

    // ---- Texts and look: before the opening ----

    /** The question at the top, wrapped to the screen. */
    public ConfirmOptionsScreen setQuestion(String question) {
        this.question = Objects.requireNonNull(question, "question");
        return this;
    }

    /** The text under the question, from the whole seconds left; called again when they change. */
    public ConfirmOptionsScreen setCountdown(IntFunction<String> countdown) {
        this.countdown = Objects.requireNonNull(countdown, "countdown");
        return this;
    }

    /** The entry that keeps the changes. */
    public ConfirmOptionsScreen setKeepLabel(String label) {
        keepLabel = Objects.requireNonNull(label, "label");
        return this;
    }

    /** The entry that undoes the changes, selected at the opening. */
    public ConfirmOptionsScreen setRevertLabel(String label) {
        revertLabel = Objects.requireNonNull(label, "label");
        return this;
    }

    /** The font of every text, loaded by a batch of the scene; that of the interface of the engine by default. */
    public ConfirmOptionsScreen setFont(String fontName) {
        this.fontName = Objects.requireNonNull(fontName, "fontName");
        return this;
    }

    /** The font size of every text, in virtual pixels; a 24th of the height of the virtual screen by default. */
    public ConfirmOptionsScreen setFontSize(float size) {
        if (!(size > 0))
            throw new IllegalArgumentException("A font size of " + size);

        fontSize = size;
        return this;
    }

    /** The color of the texts (copied), white by default; the one of the entries is in their style if one is given. */
    public ConfirmOptionsScreen setTextColor(Color4f color) {
        textColor.set(color);
        return this;
    }

    /** The style of the entries: shared, unloaded by its owner. */
    public ConfirmOptionsScreen setStyle(ButtonStyle style) {
        this.style = Objects.requireNonNull(style, "style");
        return this;
    }

    /** {@inheritDoc} */
    @Override
    public ConfirmOptionsScreen setMoveSound(String name) {
        super.setMoveSound(name);
        return this;
    }

    /** {@inheritDoc} */
    @Override
    public ConfirmOptionsScreen setValidateSound(String name) {
        super.setValidateSound(name);
        return this;
    }

    /** {@inheritDoc} */
    @Override
    public ConfirmOptionsScreen setBackSound(String name) {
        super.setBackSound(name);
        return this;
    }

    /**
     * What else to change in the menu, once it is made with its two entries: its spacing. A sound given to the menu there
     * wins over the one of the screen.
     */
    public ConfirmOptionsScreen setupMenu(Consumer<TextMenu> setup) {
        this.setup = Objects.requireNonNull(setup, "setup");
        return this;
    }

    /** The menu of the two entries, null before the screen is launched. */
    public TextMenu menu() { return menu; }

    // ---- Hooks ----

    @Override
    protected void launch() {
        float size = fontSize > 0 ? fontSize : screenCamera2D().getViewHeight() / LINES_PER_SCREEN;
        questionText = text(size).setText(question);
        countdownText = text(size);

        menu = new TextMenu(context()).setFontSize(size);
        if (fontName != null)
            menu.setFont(fontName);
        if (style != null)
            menu.setStyle(style);
        else
            menu.style().setTextColor(EGUIState.NORMAL, textColor).setTextColor(EGUIState.HOVERED, null)
                    .setTextColor(EGUIState.PRESSED, null);
        menu.add(keepLabel, this::keep);
        // A player who sees nothing validates nothing by mistake
        menu.select(menu.add(revertLabel, this::revert));
        menu.setMoveSound(moveSound()).setValidateSound(validateSound());
        giveInputs();
        if (setup != null)
            setup.accept(menu);

        // Made active, it looks at what is held: the press that opened the screen validates nothing
        menu.setActive(false).setActive(true);
        showSeconds();
    }

    private Text text(float size) {
        Text text = new Text();
        text.setReferenceCamera(screenCamera2D());
        if (fontName != null)
            text.setFont(fontName);
        return text.setFontSize(size).setColor(textColor).setAlignment(ETextAlignment.Center)
                .setReference(EDirection.Up);
    }

    private void giveInputs() {
        IInputs drivers = drivers();
        if (drivers != menuInputs) {
            menuInputs = drivers;
            menu.setInputs(drivers);
        }
    }

    private void keep() {
        close();
        engine().options().confirm();
    }

    private void revert() {
        close();
        engine().options().revert();
    }

    /** Undoes the changes, whatever {@link #setClosesOnBack} says. */
    @Override
    protected void back() { revert(); }

    @Override
    protected void update() {
        // Kept or reverted by the end of the delay, a command or the game
        if (engine().options().unconfirmed().isEmpty()) {
            close();
            return;
        }

        showSeconds();
        giveInputs();
        // Where the rows are drawn now: the mouse selects them
        layout();
        menu.update();
    }

    private void showSeconds() {
        int seconds = (int) Math.ceil(engine().options().confirmationTimeLeft());
        if (seconds != secondsShown) {
            secondsShown = seconds;
            countdownText.setText(countdown.apply(seconds));
        }
    }

    // At each tick and frame: the changes of the display may change the virtual size
    private void layout() {
        float width = screenCamera2D().getViewWidth();
        questionText.setMaxWidth(width * TEXT_WIDTH);
        countdownText.setMaxWidth(width * TEXT_WIDTH);
        float line = questionText.lineHeight();
        float questionHeight = questionText.size().y + line;
        float countdownHeight = countdownText.size().y + line;

        float y = (screenCamera2D().getViewHeight() - questionHeight - countdownHeight - line - menu.height()) * 0.5f;
        questionText.setPosition(place.set(width * 0.5f, y));
        countdownText.setPosition(place.set(width * 0.5f, y + questionHeight));
        menu.setPosition(width * 0.5f, y + questionHeight + countdownHeight + line * 0.5f);
    }

    @Override
    protected void display() {
        layout();
        questionText.display();
        countdownText.display();
        menu.display();
    }

    @Override
    protected void unload() {
        // Its launch may have failed on the way
        if (questionText != null)
            questionText.unload();
        if (countdownText != null)
            countdownText.unload();
        if (menu != null)
            menu.unload();
    }

    @Override
    protected void onCovered() { menu.setActive(false); }

    @Override
    protected void onUncovered() { menu.setActive(true); }
}
