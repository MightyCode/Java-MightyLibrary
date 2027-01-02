package io.github.mightycode.mightylib.scenes.screen;

import io.github.mightycode.mightylib.achievements.Achievement;
import io.github.mightycode.mightylib.achievements.EngineAchievements;
import io.github.mightycode.mightylib.graphics.gui.Button;
import io.github.mightycode.mightylib.graphics.gui.ButtonStyle;
import io.github.mightycode.mightylib.graphics.gui.ColorDrawable;
import io.github.mightycode.mightylib.graphics.gui.EGUIState;
import io.github.mightycode.mightylib.graphics.gui.GUI;
import io.github.mightycode.mightylib.graphics.gui.IGUIDrawable;
import io.github.mightycode.mightylib.graphics.gui.ScrollArea;
import io.github.mightycode.mightylib.graphics.gui.TextureDrawable;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.resources.internal.ResourcesAccess;
import io.github.mightycode.mightylib.resources.texture.TextureData;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.color.ColorList;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;
import org.joml.Vector4f;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * The achievements of the game and what the player has of them (screen mightylib:achievements), in the order they were
 * registered: the icon, the label, the description, then the day it was unlocked, or how far its counter is. Those not
 * unlocked are dimmed, and a hidden one says nothing of itself until then. The rows follow what is unlocked while the
 * screen is open.
 *
 * <p>Opened by {@code screens().open(new AchievementsScreen())}; its texts and its look are given before. It loads the
 * icons itself, those of a font by a batch of the scene. Main thread.</p>
 */
public final class AchievementsScreen extends Screen {
    /** Its identifier, to open it by the registry or to replace it there. */
    public static final Identifier IDENTIFIER = Identifier.of(Identifier.ENGINE_NAMESPACE, "achievements");

    private static final float VEIL_OPACITY = 0.8f;
    // Font size by default: the virtual height divided by this
    private static final float LINES_PER_SCREEN = 24;
    private static final float TITLE_SCALE = 2;
    // Of the virtual size
    private static final float CONTENT_WIDTH = 0.9f, MARGIN = 0.04f;
    // Of the width of a row: what is at its right, the day or the count
    private static final float STATE_PART = 0.25f;
    // Of the height of a line of text: what a row has more than its texts, the space between the parts, the icon and
    // the bar of a count
    private static final float ROW_MORE = 0.6f, GAP = 0.4f, ICON = 2, BAR = 0.25f;
    private static final Class<TextureData> ICON_TYPE = TextureData.class;

    private String title = "Achievements", hiddenLabel = "Hidden achievement", noneLabel = "No achievement";
    private String backLabel = "Back";
    private DateTimeFormatter dayFormat = DateTimeFormatter.ISO_LOCAL_DATE.withZone(ZoneId.systemDefault());
    private final Color4f textColor = ColorList.White();
    // Null: the font of the interface of the engine; 0: by the virtual height
    private String fontName;
    private float fontSize;
    // Null: white texts, the button selected between ">" and "<"
    private ButtonStyle style;

    // ---- Null before launch ----

    private EngineAchievements achievements;
    private ScreenParts parts;
    // Not given by the game: unloaded by the screen
    private ButtonStyle ownStyle;
    private Text titleText, countText, noneText;
    private IGUIDrawable highlight, barBack, barFill;
    private ScrollArea area;
    private Button back;
    private final List<Row> rows = new ArrayList<>();
    // The textures of the icons: those the game knows
    private final Set<String> icons = new HashSet<>();
    private boolean iconsHeld;

    // What everything was laid out for
    private float laidWidth, laidHeight, laidLine;
    private float size, line, left;
    private final Vector2f place = new Vector2f();

    /** A screen that covers what is below, with a dark veil. */
    public AchievementsScreen() {
        setVeil(new Color4f(0, 0, 0, VEIL_OPACITY));
        setHidesBelow(true);
    }

    // ---- Texts: before the opening ----

    /** The text at the top, twice the size of the others; empty for none. */
    public AchievementsScreen setTitle(String title) {
        this.title = Objects.requireNonNull(title, "title");
        return this;
    }

    /** What is written instead of the label of a hidden achievement the player does not have. */
    public AchievementsScreen setHiddenLabel(String label) {
        hiddenLabel = Objects.requireNonNull(label, "label");
        return this;
    }

    /** What is written in a game without achievements. */
    public AchievementsScreen setNoneLabel(String label) {
        noneLabel = Objects.requireNonNull(label, "label");
        return this;
    }

    /** The button that closes the screen. */
    public AchievementsScreen setBackLabel(String label) {
        backLabel = Objects.requireNonNull(label, "label");
        return this;
    }

    /** How the day of an unlocking is written, year-month-day by default; in the zone of the system if it has none. */
    public AchievementsScreen setDayFormat(DateTimeFormatter format) {
        dayFormat = format.getZone() != null ? format : format.withZone(ZoneId.systemDefault());
        return this;
    }

    // ---- Look: before the opening ----

    /** The font of every text, loaded by a batch of the scene; that of the interface of the engine by default. */
    public AchievementsScreen setFont(String fontName) {
        this.fontName = Objects.requireNonNull(fontName, "fontName");
        return this;
    }

    /**
     * The font size of the texts, in virtual pixels, half the one of the title; a 24th of the height of the virtual
     * screen by default. The rows and the icons follow it.
     * @throws IllegalArgumentException if it is not above 0
     */
    public AchievementsScreen setFontSize(float size) {
        if (!(size > 0))
            throw new IllegalArgumentException("A font size of " + size);
        fontSize = size;
        return this;
    }

    /** The color of the texts and of the bars (copied), white by default; the one of the button is in its style. */
    public AchievementsScreen setTextColor(Color4f color) {
        textColor.set(color);
        return this;
    }

    /** The style of the button: shared, unloaded by its owner. */
    public AchievementsScreen setStyle(ButtonStyle style) {
        this.style = Objects.requireNonNull(style, "style");
        return this;
    }

    // ---- Sounds: before the opening ----

    /** {@inheritDoc} */
    @Override
    public AchievementsScreen setMoveSound(String name) {
        super.setMoveSound(name);
        return this;
    }

    /** {@inheritDoc} */
    @Override
    public AchievementsScreen setValidateSound(String name) {
        super.setValidateSound(name);
        return this;
    }

    /** {@inheritDoc} */
    @Override
    public AchievementsScreen setBackSound(String name) {
        super.setBackSound(name);
        return this;
    }

    // ---- Opening ----

    @Override
    protected void launch() {
        achievements = engine().achievements();
        parts = new ScreenParts(this, textColor, fontName);
        if (style == null)
            ownStyle = parts.buttonStyle();
        titleText = parts.text(EDirection.Up, ETextAlignment.Center).setText(title);
        countText = parts.text(EDirection.Up, ETextAlignment.Center);
        noneText = parts.text(EDirection.None, ETextAlignment.Center).setText(noneLabel);
        highlight = new ColorDrawable(parts.faded(ScreenParts.FAINT));
        barBack = new ColorDrawable(parts.faded(ScreenParts.FAINT));
        barFill = new ColorDrawable(parts.faded(ScreenParts.DIMMED));
        findIcons();

        area = group().scrollArea();
        back = group().add(parts.button(backLabel, style != null ? style : ownStyle));
        layout();
        group().select(rows.isEmpty() ? back : rows.get(0));
    }

    private void findIcons() {
        for (Achievement achievement : achievements.list()) {
            String name = achievement.icon();
            if (name.isEmpty() || icons.contains(name))
                continue;
            if (engine().resources().isExistingResource(ICON_TYPE, name))
                icons.add(name);
            else
                Logger.Warn(Logger.CATEGORY_RESOURCES, "The achievement " + achievement + " has no texture ->" + name
                        + "<-: shown without icon");
        }
    }

    // Once launched: a screen stays unseen until what its launch asked is loaded, and there may be hundreds of them
    private void holdIcons() {
        if (iconsHeld)
            return;
        iconsHeld = true;
        for (String name : icons)
            engine().resources().reference(ICON_TYPE, name, owner());
    }

    // Its own: another one may be open, or closing
    private String owner() { return IDENTIFIER + " " + System.identityHashCode(this); }

    // ---- Layout ----

    // The virtual size changes with the display, a font may come late, and the game goes on below
    private void follow() {
        if (laidWidth != screenCamera2D().getViewWidth() || laidHeight != screenCamera2D().getViewHeight()
                || laidLine != titleText.lineHeight()) {
            layout();
            return;
        }
        for (Row row : rows) {
            // Another label, another description: another height
            if (row.unlocked != achievements.isUnlocked(row.achievement)) {
                layout();
                return;
            }
            row.followCount();
        }
    }

    private void layout() {
        laidWidth = screenCamera2D().getViewWidth();
        laidHeight = screenCamera2D().getViewHeight();
        size = fontSize > 0 ? fontSize : laidHeight / LINES_PER_SCREEN;
        titleText.setFontSize(size * TITLE_SCALE);
        laidLine = titleText.lineHeight();
        countText.setFontSize(size);
        noneText.setFontSize(size);
        back.text().setFontSize(size);

        line = countText.lineHeight();
        float width = laidWidth * CONTENT_WIDTH, margin = laidHeight * MARGIN;
        left = (laidWidth - width) * 0.5f;
        titleText.setPosition(place.set(laidWidth * 0.5f, margin));
        float top = title.isEmpty() ? margin : margin + titleText.size().y;
        countText.setPosition(place.set(laidWidth * 0.5f, top));
        if (!achievements.list().isEmpty())
            top += line;
        top += line * GAP;
        float backHeight = line * (1 + ROW_MORE), backWidth = ScreenParts.widthOf(back);
        float backTop = laidHeight - margin - backHeight;
        back.setPosition((laidWidth - backWidth) * 0.5f, backTop).setSize(backWidth, backHeight);
        noneText.setPosition(place.set(laidWidth * 0.5f, (top + backTop) * 0.5f));

        GUI before = group().selected();
        int selected = rows.indexOf(before), first = area.first();
        // Scrolled away by the wheel, it stays out of view
        boolean shown = selected >= 0 && area.isShown(before);
        // The rows with it
        area.clear();
        rows.clear();
        area.setBounds(left, top, width, Math.max(line, backTop - line * GAP - top))
                .setBar(size * ScreenParts.SOFT, parts.faded(ScreenParts.FAINT), parts.faded(ScreenParts.DIMMED));
        makeRows(width - size);
        area.setFirst(first);
        if (selected >= 0)
            group().select(rows.get(selected));
        else if (before == back)
            group().select(back);
        if (!shown)
            area.setFirst(first);
    }

    // The bar of the area at their right
    private void makeRows(float width) {
        int unlocked = 0;
        float top = 0;
        for (Achievement achievement : achievements.list()) {
            Row row = new Row(achievement, width);
            rows.add(row);
            area.add(row, top, row.height, row::placeAt);
            top += row.height;
            if (row.unlocked)
                ++unlocked;
        }
        countText.setText(unlocked + " / " + rows.size());

        // Tab goes to it after the rows
        group().remove(back);
        group().add(back);
        if (!rows.isEmpty()) {
            Row last = rows.get(rows.size() - 1);
            group().setNeighbor(last, EDirection.Down, back);
            group().setNeighbor(back, EDirection.Up, last);
        }
    }

    // ---- Tick ----

    @Override
    protected void update() {
        // The group went back at this tick
        if (!isOpen() || !group().isActive())
            return;
        holdIcons();
        if (group().activated() == back)
            close();
        else
            follow();
    }

    @Override
    protected void display() {
        // Also under another screen. The group draws the rows
        follow();
        titleText.display();
        if (rows.isEmpty())
            noneText.display();
        else
            countText.display();
    }

    @Override
    protected void unload() {
        // Its launch may have failed on the way. The group unloaded the rows and the button
        for (Text text : new Text[]{ titleText, countText, noneText }) {
            if (text != null)
                text.unload();
        }
        for (IGUIDrawable drawable : new IGUIDrawable[]{ highlight, barBack, barFill }) {
            if (drawable != null)
                drawable.unload();
        }
        if (ownStyle != null)
            ownStyle.unload();
        if (iconsHeld)
            engine().resources().releaseAll(owner());
    }

    // An achievement in the area: selected to scroll, it answers nothing
    private final class Row extends GUI {
        final Achievement achievement;
        final boolean unlocked;
        final float width, height;
        private final boolean counted;
        private final Text label, description, state;
        // Empty for none
        private final String iconName;
        // Null until its texture is ready
        private TextureDrawable icon;
        private final float textsHeight;
        // Of the counter, as shown
        private long value = -1;
        // Where the area is scrolled now
        private float top;

        Row(Achievement achievement, float width) {
            super(screenCamera2D());
            this.achievement = achievement;
            this.width = width;
            unlocked = achievements.isUnlocked(achievement);
            boolean secret = achievement.isHidden() && !unlocked;
            counted = achievement.counter().isPresent() && !unlocked && !secret;
            iconName = secret || !icons.contains(achievement.icon()) ? "" : achievement.icon();

            float textWidth = width * (1 - STATE_PART) - textsLeft();
            label = text(EDirection.LeftUp, ETextAlignment.Left, secret ? hiddenLabel : achievement.label())
                    .setMaxWidth(textWidth);
            description = text(EDirection.LeftUp, ETextAlignment.Left, secret ? "" : achievement.description())
                    .setMaxWidth(textWidth).setColor(parts.faded(unlocked ? 1 - ScreenParts.SOFT : ScreenParts.DIMMED));
            state = text(EDirection.Right, ETextAlignment.Right,
                    achievements.unlockedAt(achievement).map(dayFormat::format).orElse(""));
            textsHeight = label.size().y + (description.text().isEmpty() ? 0 : description.size().y);
            height = Math.max(ICON * line, textsHeight) + line * ROW_MORE;
            followCount();
        }

        private Text text(EDirection reference, ETextAlignment alignment, String words) {
            return parts.text(reference, alignment).setFontSize(size).setText(words)
                    .setColor(unlocked ? textColor : parts.faded(ScreenParts.DIMMED));
        }

        // From the left of the row; the place of the icon in every row once one has an icon
        private float textsLeft() { return icons.isEmpty() ? line * GAP : line * (ICON + 2 * GAP); }

        void followCount() {
            if (!counted)
                return;
            long now = achievements.value(achievement.counter().orElseThrow());
            if (now == value)
                return;
            value = now;
            state.setText(Math.min(now, achievement.goal()) + " / " + achievement.goal());
        }

        void placeAt(float top) {
            this.top = top;
            float textTop = top + (height - textsHeight) * 0.5f;
            label.setPosition(place.set(left + textsLeft(), textTop));
            description.setPosition(place.set(left + textsLeft(), textTop + label.size().y));
            float middle = top + height * 0.5f - (counted ? line * BAR : 0);
            state.setPosition(place.set(left + width - line * GAP, middle));
            setHoverArea(left, top, width, height);
        }

        // Its hover area selects it: a click does nothing
        @Override
        public boolean GUIMouseSelected() { return false; }

        @Override
        public void bounds(Vector4f destination) { destination.set(left, top, left + width, top + height); }

        @Override
        public void display() {
            if (state() == EGUIState.HOVERED || state() == EGUIState.PRESSED)
                highlight.draw(screenCamera2D(), left, top, width, height, EGUIState.NORMAL);
            if (!iconName.isEmpty())
                displayIcon();
            label.display();
            if (!description.text().isEmpty())
                description.display();
            if (!state.text().isEmpty())
                state.display();
            if (counted)
                displayBar();
        }

        private void displayIcon() {
            if (icon == null) {
                TextureData data = engine().resources().getResource(ICON_TYPE, iconName);
                if (!ResourcesAccess.resources().isReady(engine().resources(), data, owner()))
                    return;
                icon = new TextureDrawable(iconName).setUniform(true)
                        .setTint(EGUIState.DISABLED, new Color4f(1, 1, 1, ScreenParts.DIMMED));
            }
            icon.draw(screenCamera2D(), left + line * GAP, top + (height - line * ICON) * 0.5f, line * ICON,
                    line * ICON, unlocked ? EGUIState.NORMAL : EGUIState.DISABLED);
        }

        private void displayBar() {
            float barWidth = width * (STATE_PART - 0.05f), x = left + width - line * GAP - barWidth;
            float y = top + height * 0.5f + line * (0.5f - BAR * 0.5f);
            barBack.draw(screenCamera2D(), x, y, barWidth, line * BAR, EGUIState.NORMAL);
            float progress = achievements.progress(achievement);
            if (progress > 0)
                barFill.draw(screenCamera2D(), x, y, barWidth * progress, line * BAR, EGUIState.NORMAL);
        }

        @Override
        public void unload() {
            label.unload();
            description.unload();
            state.unload();
            if (icon != null)
                icon.unload();
        }
    }
}
