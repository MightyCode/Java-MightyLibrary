package io.github.mightycode.mightylib.achievements;

import io.github.mightycode.mightylib.graphics.gui.ColorDrawable;
import io.github.mightycode.mightylib.graphics.gui.IGUIDrawable;
import io.github.mightycode.mightylib.graphics.text.FontFace;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.color.ColorList;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

/**
 * The notices of the engine: the icon of the achievement, a title and its label in a corner of the main window, over the
 * scene, its screens and its loading, under the console. One at a time, the next ones wait; each lasts a few real
 * seconds, whatever the pause and the speed of the game. A game gives it its look where it declares its services:
 *
 * <pre>{@code
 * registry.services().replace(EngineServices.ACHIEVEMENT_NOTICES,
 *         engine -> new AchievementNotices(engine).setTitle("Trophy").setCorner(EDirection.LeftDown));
 * }</pre>
 *
 * <p>The font, the icons and the sound need no batch: the notices load them, the font and the sound once, at the first
 * tick of the engine. Nothing is shown by an engine without window. Main thread.</p>
 */
public final class AchievementNotices implements IAchievementNotices {
    /** Real seconds a notice lasts by default. */
    public static final float DEFAULT_SECONDS = 4;

    private static final int OVERLAY_LAYER = 500;
    private static final String OWNER = "achievement notices";
    private static final float BACKGROUND_OPACITY = 0.85f;
    private static final float CORNER_RADIUS = 6;

    private final Engine engine;
    private final NoticeQueue queue = new NoticeQueue(DEFAULT_SECONDS);
    private boolean shown = true;

    private String title = "Achievement unlocked";
    private EDirection corner = EDirection.RightUp;
    private final Color4f textColor = ColorList.White();
    // Null: the font of the interface of the engine; 0: by the virtual height
    private String fontName;
    private float fontSize;
    private IGUIDrawable background = new ColorDrawable(new Color4f(0.08f, 0.08f, 0.1f, BACKGROUND_OPACITY))
            .setCornerRadius(CORNER_RADIUS);
    // Null for none
    private String soundName;

    // The font and the sound are asked to the resources once these are ready
    private boolean prepared;
    // Created with the first notice of a series, released after the last one: null between them
    private NoticePanel panel;
    // The icon held for the notice in progress, null for none
    private String heldIcon;
    // That of the notice in progress, until it is loaded: a notice of the start comes before it
    private boolean soundWaits;
    private final Set<String> unknownNames = new HashSet<>();
    private boolean displayFailed;

    /** Created by the factory of the service. */
    public AchievementNotices(Engine engine) {
        this.engine = Objects.requireNonNull(engine, "engine");
    }

    // ---- Look: before the first notice ----

    /** The text above the label of the achievement, in the same size; empty for none. */
    public AchievementNotices setTitle(String title) {
        this.title = Objects.requireNonNull(title, "title");
        return this;
    }

    /**
     * The corner of the window, {@link EDirection#RightUp} by default.
     * @throws IllegalArgumentException for another direction than one of the four corners
     */
    public AchievementNotices setCorner(EDirection corner) {
        if (corner != EDirection.LeftUp && corner != EDirection.RightUp && corner != EDirection.LeftDown
                && corner != EDirection.RightDown)
            throw new IllegalArgumentException("Not a corner: " + corner);
        this.corner = corner;
        return this;
    }

    /**
     * The real seconds each notice lasts ({@link #DEFAULT_SECONDS} otherwise), from the next one on.
     * @throws IllegalArgumentException if they are not above 0
     */
    public AchievementNotices setSeconds(float seconds) {
        if (!(seconds > 0) || Float.isInfinite(seconds))
            throw new IllegalArgumentException("A notice lasts more than 0 second: " + seconds);
        queue.setSeconds(seconds);
        return this;
    }

    /** The font of the texts, that the notices load; that of the interface of the engine by default. */
    public AchievementNotices setFont(String fontName) {
        this.fontName = Objects.requireNonNull(fontName, "fontName");
        return this;
    }

    /**
     * The font size of the texts, in virtual pixels; a 30th of the height of the virtual screen by default. The icon and
     * the margins follow it.
     * @throws IllegalArgumentException if it is not above 0
     */
    public AchievementNotices setFontSize(float size) {
        if (!(size > 0))
            throw new IllegalArgumentException("A font size of " + size);
        fontSize = size;
        return this;
    }

    /** The color of the texts (copied), white by default; the title is fainter. */
    public AchievementNotices setTextColor(Color4f color) {
        textColor.set(color);
        return this;
    }

    /**
     * What is drawn behind the icon and the texts, dark by default. The notices unload it after each series of them,
     * then draw it again: one of their own, not of the style of a screen.
     */
    public AchievementNotices setBackground(IGUIDrawable background) {
        this.background = Objects.requireNonNull(background, "background");
        return this;
    }

    /** The sound played when a notice appears, that the notices load; none by default. */
    public AchievementNotices setSound(String name) {
        soundName = Objects.requireNonNull(name, "name");
        return this;
    }

    // ---- Notices ----

    @Override
    public void show(Achievement achievement) {
        Objects.requireNonNull(achievement, "achievement");
        if (shown && !engine.isHeadless())
            queue.add(achievement);
    }

    @Override
    public void setShown(boolean shown) {
        this.shown = shown;
        if (!shown)
            drop();
    }

    @Override
    public boolean isShown() { return shown; }

    // ---- Phases of the service ----

    @Override
    public void update() {
        if (engine.isHeadless())
            return;
        prepare();
        if (queue.tick(engine.time().realDeltaTime())) {
            Achievement next = queue.current();
            if (next == null) {
                drop();
                return;
            }
            holdIcon(next.icon());
            soundWaits = soundName != null && isKnown(SoundData.class, soundName);
        }
        if (soundWaits)
            playSound();
    }

    private void playSound() {
        SoundData sound = engine.resources().getResource(SoundData.class, soundName);
        if (!sound.isLoaded() && !sound.hasFailed())
            return;
        soundWaits = false;
        engine.sound().playOnce(sound);
    }

    // Nothing is announced any more
    private void drop() {
        queue.clear();
        soundWaits = false;
        holdIcon("");
        if (panel != null)
            panel.unload();
        panel = null;
    }

    // Held until the end of the engine: a notice may come in any scene
    private void prepare() {
        if (prepared)
            return;
        prepared = true;
        hold(FontFace.class, fontName);
        hold(SoundData.class, soundName);
    }

    private void hold(Class<? extends DataType> type, String name) {
        if (name != null && isKnown(type, name))
            engine.resources().reference(type, name, OWNER);
    }

    // A WARNING once by name: the notice goes without it
    private boolean isKnown(Class<? extends DataType> type, String name) {
        if (engine.resources().isExistingResource(type, name))
            return true;
        if (unknownNames.add(type.getSimpleName() + name))
            Logger.Warn(Logger.CATEGORY_RESOURCES, "The notices of the achievements have no " + type.getSimpleName()
                    + " ->" + name + "<-: shown without it");
        return false;
    }

    // Only for the time of its notice; empty for none
    private void holdIcon(String name) {
        Resources resources = engine.resources();
        String held = name.isEmpty() || !isKnown(NoticePanel.ICON_TYPE, name) ? null : name;
        if (Objects.equals(held, heldIcon))
            return;
        if (panel != null)
            panel.releaseIcon();
        // First the new one: nothing is loaded again
        if (held != null)
            resources.reference(NoticePanel.ICON_TYPE, held, OWNER);
        if (heldIcon != null)
            resources.release(NoticePanel.ICON_TYPE, heldIcon, OWNER);
        heldIcon = held;
    }

    @Override
    public int overlayLayer() { return OVERLAY_LAYER; }

    @Override
    public void displayOverlay() {
        Achievement current = queue.current();
        if (current == null || displayFailed)
            return;
        try {
            if (panel == null)
                panel = new NoticePanel(engine, background, textColor, fontName, OWNER);
            panel.display(title, current.label(), heldIcon, corner, fontSize);
        } catch (RuntimeException e) {
            // As the console: a notice does not stop the game
            displayFailed = true;
            Logger.LogException("The notices of the achievements failed, they are no longer shown", e);
        }
    }

    @Override
    public void unload() {
        drop();
        if (prepared)
            engine.resources().releaseAll(OWNER);
        prepared = false;
    }
}
