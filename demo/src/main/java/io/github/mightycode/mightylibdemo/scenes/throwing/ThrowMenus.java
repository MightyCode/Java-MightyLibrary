package io.github.mightycode.mightylibdemo.scenes.throwing;

import io.github.mightycode.mightylib.graphics.gui.EGUIState;
import io.github.mightycode.mightylib.graphics.gui.TextMenu;
import io.github.mightycode.mightylib.graphics.gui.TextMenuEntry;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.color.ColorList;
import io.github.mightycode.mightylibdemo.main.ActionId;

/**
 * The menus of Throw2D, one shown at a time: the start, the pause and the result, read from every device, and the one of
 * the turn, read from the devices of the player whose turn it is. What an entry does is the scene's ({@link IChoices}).
 */
public final class ThrowMenus {
    /** What the entries ask, called at the end of {@link #update}. */
    public interface IChoices {
        /** A game of this many players, in new winds. */
        void play(int players);

        /** The same players, winds and ground again. */
        void playAgain();

        /** The same players in new winds. */
        void playOther();

        /** The projectile of the turn. */
        void choose(boolean heavy);

        /** The game goes on after the pause. */
        void resume();

        /** Back to the menu of the start. */
        void toMenu();

        /** Out of the scene. */
        void leave();
    }

    private static final int SPACING = 48;
    private static final Color4f SELECTED = new Color4f(1f, 0.85f, 0.35f, 1f);

    private final WindowContext context;
    private final Resources resources;
    private final IInputManager inputs;
    private final TextMenu start;
    private final TextMenu turn;
    private final TextMenuEntry heavy;
    private final TextMenu pause;
    private final TextMenu result;
    // null: none
    private TextMenu shown;

    /** For a screen of this width, in virtual pixels. */
    public ThrowMenus(WindowContext context, Resources resources, int width, IChoices choices) {
        this.context = context;
        this.resources = resources;
        inputs = context.getInputManager();

        start = menu(width / 2, 280);
        for (int i = 1; i <= ThrowLevel.MAX_PLAYERS; ++i) {
            int players = i;
            start.add(i == 1 ? "1 player" : i + " players", () -> choices.play(players));
        }
        start.add("Back", choices::leave);

        // The mouse belongs to nobody
        turn = menu(width / 2, 280).setMouse(null);
        turn.add("Light stone", () -> choices.choose(false));
        heavy = turn.add("Heavy stone", () -> choices.choose(true));

        pause = menu(width / 2, 280);
        pause.add("Resume", choices::resume);
        pause.add("Menu", choices::toMenu);

        result = menu(width / 2, 440);
        result.add("Same wind again", choices::playAgain);
        result.add("New wind", choices::playOther);
        result.add("Menu", choices::toMenu);
    }

    private TextMenu menu(int x, int y) {
        TextMenu menu = new TextMenu(context);
        menu.setFont(EngineResources.PIXEL_FONT).setFontSize(ThrowHud.MEDIUM).setSpacing(SPACING).setPosition(x, y)
                .setupActions(ActionId.MOVE_UP_2D, ActionId.MOVE_DOWN_2D, ActionId.THROW, ActionId.ENTER)
                .setClickActions(ActionId.LEFT_CLICK)
                .setMoveSound(resources.getResource(SoundData.class, "menumove"))
                .setValidateSound(resources.getResource(SoundData.class, "menuvalidate"));
        menu.style().setTextColor(EGUIState.NORMAL, ColorList.White()).setTextColor(EGUIState.HOVERED, SELECTED)
                .setTextColor(EGUIState.PRESSED, SELECTED);
        return menu;
    }

    /** Shows the menu of the pause or of this phase, on its first entry when it opens, and runs the entry validated. */
    public void update(ThrowLevel level, boolean paused) {
        TextMenu menu = paused ? pause : menuOf(level.phase());
        if (menu != shown) {
            shown = menu;
            if (menu == turn) {
                turn.setInputs(inputs.player(level.player()));
                heavy.setEnabled(level.heavyLeft(level.player()));
            }
            if (menu != null)
                menu.select(menu.entries().get(0));
        }
        if (menu != null)
            menu.update();
    }

    private TextMenu menuOf(EThrowPhase phase) {
        switch (phase) {
            case MENU:
                return start;
            case CHOICE:
                return turn;
            case RESULT:
                return result;
            default:
                return null;
        }
    }

    public void display() {
        if (shown != null)
            shown.display();
    }

    public void unload() {
        for (TextMenu menu : new TextMenu[]{start, turn, pause, result})
            menu.unload();
    }

    /** The menu on the screen, null for none. */
    public TextMenu shown() {
        return shown;
    }
}
