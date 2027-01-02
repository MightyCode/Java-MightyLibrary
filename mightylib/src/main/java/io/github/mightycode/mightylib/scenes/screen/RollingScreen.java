package io.github.mightycode.mightylib.scenes.screen;

import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.IInputs;
import io.github.mightycode.mightylib.inputs.MenuActions;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.color.ColorList;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * A screen whose content goes up by itself over a black veil (80 %), the screens below hidden: credits, a history, a
 * story. {@link MenuActions#DOWN} held makes it faster, {@link MenuActions#UP} held brings it back; going back,
 * validating, a click or the end of the content closes it.
 *
 * <pre>{@code
 * scene.screens().open(new RollingScreen().addTitle("My game").add("Made by me").addSpace(40).add("Music by a friend"));
 * }</pre>
 *
 * <p>For columns, images or another layout, extend it and override {@link #placeContent}.
 */
public class RollingScreen extends Screen {
    private static final float VEIL_OPACITY = 0.8f;
    // Font size by default: the virtual height divided by this
    private static final float LINES_PER_SCREEN = 24;
    private static final float TITLE_SCALE = 2;
    // Of the virtual width: a longer text is wrapped
    private static final float TEXT_WIDTH = 0.9f;
    // Speed by default: the seconds the content takes to cross the screen
    private static final float SECONDS_PER_SCREEN = 12;
    private static final float DEFAULT_HELD_FACTOR = 6;
    private static final float DEFAULT_START = 0.5f;

    /** Draws a part of the content where it is now ({@link RollingScreen#place(float, float, IDrawing)}). */
    @FunctionalInterface
    public interface IDrawing {
        /** @param top where its top is on the screen, a whole number of virtual pixels, y downwards */
        void draw(float top);
    }

    // A text given before the opening, or a space
    private static final class Entry {
        // Null for a space
        final String text;
        final boolean title;
        final float space;

        Entry(String text, boolean title, float space) {
            this.text = text;
            this.title = title;
            this.space = space;
        }
    }

    // A part of the content, from its top
    private static final class Part {
        final float top, height;
        final IDrawing drawing;

        Part(float top, float height, IDrawing drawing) {
            this.top = top;
            this.height = height;
            this.drawing = drawing;
        }
    }

    private final List<Entry> entries = new ArrayList<>();
    private final Color4f textColor = ColorList.White();
    // null: the font of the interface of the engine; 0: by the virtual height
    private String fontName;
    private float fontSize;
    // Below 0: by the virtual height
    private float speed = -1;
    private float heldFactor = DEFAULT_HELD_FACTOR;
    private float start = DEFAULT_START;
    private boolean stopsOnUp;

    // Those of newText, released with the content
    private final List<Text> texts = new ArrayList<>();
    private final List<Part> parts = new ArrayList<>();
    private float contentHeight;
    // The virtual size the content was placed for; 0 before
    private float placedWidth, placedHeight;
    private float scrolled;
    private boolean ended;
    // The player went up (setStopsOnUp): still while no direction is held
    private boolean stopped;
    private final Vector2f place = new Vector2f();

    /** An empty screen: give it its texts, then open it. */
    public RollingScreen() {
        setVeil(new Color4f(0, 0, 0, VEIL_OPACITY)).setHidesBelow(true);
    }

    // ---- Content: before the opening ----

    /**
     * A text under the previous one, centered, wrapped to the screen; its line feeds are kept. Also in the launch of a
     * class that extends this one, before it calls the one of this class.
     * @throws IllegalStateException once the content is placed
     */
    public final RollingScreen add(String text) {
        return add(new Entry(Objects.requireNonNull(text, "text"), false, 0));
    }

    /** A text as those of {@link #add(String)}, twice their size. */
    public final RollingScreen addTitle(String title) {
        return add(new Entry(Objects.requireNonNull(title, "title"), true, 0));
    }

    /** An empty space under the previous text, in virtual pixels. */
    public final RollingScreen addSpace(float height) {
        if (!(height >= 0) || Float.isInfinite(height))
            throw new IllegalArgumentException("A space of " + height);

        return add(new Entry(null, false, height));
    }

    private RollingScreen add(Entry entry) {
        if (placedWidth > 0)
            throw new IllegalStateException("The texts are given before the opening");

        entries.add(entry);
        return this;
    }

    // ---- Look: before the opening ----

    /** The font of the texts, loaded by a batch of the scene; that of the interface of the engine by default. */
    public final RollingScreen setFont(String fontName) {
        this.fontName = Objects.requireNonNull(fontName, "fontName");
        return this;
    }

    /**
     * The font size of the texts, in virtual pixels, half the one of a title; a 24th of the height of the virtual
     * screen by default.
     */
    public final RollingScreen setFontSize(float size) {
        if (!(size > 0))
            throw new IllegalArgumentException("A font size of " + size);

        fontSize = size;
        return this;
    }

    /** The color of the texts (copied), white by default. */
    public final RollingScreen setTextColor(Color4f color) {
        textColor.set(color);
        return this;
    }

    // ---- Movement: at any time ----

    /**
     * How fast the content goes up, in virtual pixels per real second, 0 to stand still; by default it crosses the
     * screen in 12 seconds.
     */
    public final RollingScreen setSpeed(float speed) {
        if (!(speed >= 0) || Float.isInfinite(speed))
            throw new IllegalArgumentException("A speed of " + speed);

        this.speed = speed;
        return this;
    }

    /** How many times its speed the content goes, up or back, while the player holds a direction: 6 by default. */
    public final RollingScreen setHeldFactor(float factor) {
        if (!(factor >= 0) || Float.isInfinite(factor))
            throw new IllegalArgumentException("A factor of " + factor);

        heldFactor = factor;
        return this;
    }

    /**
     * Whether {@link MenuActions#UP} stops the content, to read at one's own pace: it then only moves while a direction
     * is held, until {@link MenuActions#DOWN} starts it again. False by default: it goes up again once Up is released.
     */
    public final RollingScreen setStopsOnUp(boolean stopsOnUp) {
        this.stopsOnUp = stopsOnUp;
        stopped = stopped && stopsOnUp;
        return this;
    }

    /**
     * Where the top of the content is when the screen opens, as a part of the height of the screen: 0 at the top, 1 at
     * the bottom (nothing is seen at first), 0.5 by default.
     */
    public final RollingScreen setStart(float part) {
        if (!(part >= 0 && part <= 1))
            throw new IllegalArgumentException("A start at " + part + ": from 0 to 1");

        start = part;
        return this;
    }

    // ---- Sounds: before the opening ----

    /** The sound played when the player validates or clicks to close the screen, given as {@link #setMoveSound}. */
    @Override
    public RollingScreen setValidateSound(String name) {
        super.setValidateSound(name);
        return this;
    }

    /** {@inheritDoc} */
    @Override
    public RollingScreen setBackSound(String name) {
        super.setBackSound(name);
        return this;
    }

    // ---- State ----

    /** How far the content went up from its start, in virtual pixels. */
    public final float scrolled() { return scrolled; }

    /** How far the content goes until all of it is out, in virtual pixels; 0 before the launch or without content. */
    public final float length() {
        return contentHeight > 0 ? start * screenCamera2D().getViewHeight() + contentHeight : 0;
    }

    /** The bottom of what is placed so far, in virtual pixels from the top of the content: where to place what follows. */
    public final float contentHeight() { return contentHeight; }

    // ---- For a layout of the game ----

    /**
     * Hook called at the launch, then each time the size of the virtual screen changes, the content placed before being
     * removed and its texts unloaded: places the content. By default the texts given to the screen, one under the other.
     */
    protected void placeContent() {
        float center = screenCamera2D().getViewWidth() * 0.5f;
        float top = contentHeight;
        for (Entry entry : entries) {
            if (entry.text == null) {
                top += entry.space;
                continue;
            }

            Text text = newText().setMaxWidth(screenCamera2D().getViewWidth() * TEXT_WIDTH);
            if (entry.title)
                text.setFontSize(text.getFontSize() * TITLE_SCALE);
            text.setText(entry.text);
            place(text, center, top);
            top += text.size().y;
        }
    }

    /**
     * An empty text in the look of the screen, centered, its reference in the middle of its top; for
     * {@link #placeContent}, unloaded by the screen.
     */
    protected final Text newText() {
        Text text = new Text();
        texts.add(text);
        text.setReferenceCamera(screenCamera2D());
        if (fontName != null)
            text.setFont(fontName);
        return text.setFontSize(fontSize > 0 ? fontSize : screenCamera2D().getViewHeight() / LINES_PER_SCREEN)
                .setColor(textColor).setAlignment(ETextAlignment.Center).setReference(EDirection.Up);
    }

    /**
     * Places a text in the content, its words and its size already given; its reference is on its top (Up, LeftUp or
     * RightUp).
     * @param x   the one of its reference on the screen, in virtual pixels
     * @param top from the top of the content, in virtual pixels, rounded
     */
    protected final void place(Text text, float x, float top) {
        Objects.requireNonNull(text, "text");
        place(top, text.size().y, y -> {
            text.setPosition(place.set(x, y));
            text.display();
        });
    }

    /**
     * Places anything else in the content (an image): the drawing is called at each frame where a part of it is on the
     * screen.
     * @param top    from the top of the content, in virtual pixels, rounded
     * @param height the one it takes, in virtual pixels
     */
    protected final void place(float top, float height, IDrawing drawing) {
        Objects.requireNonNull(drawing, "drawing");
        if (!(height >= 0) || Float.isNaN(top) || Float.isInfinite(top + height))
            throw new IllegalArgumentException("A content from " + top + ", " + height + " high");

        // Whole, as how far it went up: the letters stay on the pixels of the screen, and all move at once
        Part part = new Part(Math.round(top), height, drawing);
        parts.add(part);
        contentHeight = Math.max(contentHeight, part.top + part.height);
    }

    /**
     * Hook called when the content is all out: closes the screen. Override it for something else (another scene); called
     * again if the player brings the content back, then lets it go out.
     */
    protected void onEnd() { close(); }

    // ---- Hooks ----

    /** Places the content: a class that overrides it creates what its {@link #placeContent} draws, then calls it. */
    @Override
    protected void launch() { fill(); }

    private void fill() {
        empty();
        placeContent();
        placedWidth = screenCamera2D().getViewWidth();
        placedHeight = screenCamera2D().getViewHeight();
    }

    private void empty() {
        for (Text text : texts)
            text.unload();
        texts.clear();
        parts.clear();
        contentHeight = 0;
    }

    /** Moves the content and reads the inputs: to be called by a class that overrides it. */
    @Override
    protected void update() {
        if (screenCamera2D().getViewWidth() != placedWidth || screenCamera2D().getViewHeight() != placedHeight)
            fill();

        IInputs drivers = drivers();
        if (drivers.inputPressed(MenuActions.VALIDATE) || drivers.inputPressed(MenuActions.CLICK)) {
            if (isClosingOnBack())
                playValidateSound();
            back();
            return;
        }

        float moved = speed >= 0 ? speed : placedHeight / SECONDS_PER_SCREEN;
        if (drivers.getState(MenuActions.UP)) {
            moved *= -heldFactor;
            stopped = stopsOnUp;
        } else if (drivers.getState(MenuActions.DOWN)) {
            moved *= heldFactor;
            stopped = false;
        } else if (stopped)
            moved = 0;
        // The real time: this screen pauses the one of the game. Bounded as that one: after a long tick (the window
        // moved with the mouse), nothing is skipped
        GameTime time = engine().time();
        moved *= Math.min(time.realDeltaTime(), time.maxGameDelta());

        float length = length();
        scrolled = Math.max(0, Math.min(length, scrolled + moved));
        boolean out = scrolled >= length;
        if (out && !ended)
            onEnd();
        ended = out;
    }

    /** Draws the parts of the content that are on the screen: to be called by a class that overrides it. */
    @Override
    protected void display() {
        float height = screenCamera2D().getViewHeight();
        float contentTop = Math.round(start * height - scrolled);
        for (Part part : parts) {
            float top = contentTop + part.top;
            if (top + part.height > 0 && top < height)
                part.drawing.draw(top);
        }
    }

    /** Unloads the texts of the screen: to be called by a class that overrides it. */
    @Override
    protected void unload() { empty(); }
}
