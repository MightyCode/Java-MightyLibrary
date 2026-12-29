package io.github.mightycode.mightylibdemo.scenes.greenhouse;

import io.github.mightycode.mightylib.graphics.gui.Button;
import io.github.mightycode.mightylib.graphics.gui.ColorDrawable;
import io.github.mightycode.mightylib.graphics.gui.EGUIState;
import io.github.mightycode.mightylib.graphics.gui.GUI;
import io.github.mightycode.mightylib.graphics.gui.TextField;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.screen.Screen;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.color.ColorList;

import java.util.function.Consumer;

/**
 * The name of a new greenhouse. One is proposed, shown until the player types theirs, and "Start" is selected: a gamepad,
 * that types nothing, validates it at once.
 */
public final class NewGameScreen extends Screen {
    private static final int LEFT = 400, TOP = 220, WIDTH = 480, HEIGHT = 280, MARGIN = 24, LINE = 40;

    private final GreenhouseLook look;
    private final String proposed;
    private final Consumer<String> start;
    private final ColorDrawable back = new ColorDrawable(GreenhouseLook.PANEL);
    private Text title;
    private TextField name;
    private Button startButton, cancel;

    /** @param start told the name, blank for the one proposed, once the screen is closed */
    public NewGameScreen(GreenhouseLook look, String proposed, Consumer<String> start) {
        this.look = look;
        this.proposed = proposed;
        this.start = start;
        setVeil(new Color4f(0, 0, 0, 0.5f));
    }

    @Override
    protected void launch() {
        title = GreenhouseLook.text(screenCamera2D(), LEFT + MARGIN, TOP + 16, GreenhouseLook.LARGE, ColorList.White())
                .setText("New greenhouse");
        name = group().add(new TextField(context(), LEFT + MARGIN, TOP + 84, WIDTH - 2 * MARGIN, LINE,
                EngineResources.PIXEL_FONT, GreenhouseLook.SMALL));
        name.setHint(proposed);
        startButton = button("Start", 148);
        cancel = button("Cancel", 200);
        group().select(startButton);
    }

    private Button button(String label, float y) {
        return group().add(look.button(context(), label, LEFT + MARGIN, TOP + y, WIDTH - 2 * MARGIN, LINE));
    }

    @Override
    protected void update() {
        if (name.isChanged() && name.getText().length() > GreenhouseGames.MAX_TITLE)
            name.setText(name.getText().substring(0, GreenhouseGames.MAX_TITLE));
        GUI activated = group().activated();
        if (activated == startButton || name.isSubmitted()) {
            close();
            start.accept(name.getText());
        } else if (activated == cancel) {
            close();
        }
    }

    @Override
    protected void display() {
        back.draw(screenCamera2D(), LEFT, TOP, WIDTH, HEIGHT, EGUIState.NORMAL);
        title.display();
    }

    @Override
    protected void unload() {
        back.unload();
        if (title != null)
            title.unload();
    }

    /** The field of the name, where a validation or a click starts the typing. */
    public TextField name() { return name; }
}
