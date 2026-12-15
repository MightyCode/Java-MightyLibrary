package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.SceneArguments;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoCamera;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import org.joml.Vector2f;

import java.util.Arrays;

/**
 * The arguments a registered scene declares (SceneArguments): "scene SceneArguments2D 3 menuscene" gives the words
 * as typed, a number of lines and the name of a scene of the demo whose description is shown. The command completes
 * them (Tab) and refuses a wrong word before changing the scene: "scene SceneArguments2D 12", "scene SceneArguments2D
 * 3 nothing". ESCAPE goes back to the menu.
 * Check: python tools/scenario.py "scene SceneArguments2D 3 menuscene" wait-loaded "?scene"
 */
public class SceneArguments2D extends Scene {
    static final SceneArguments ARGUMENTS = SceneArguments.create()
            .optional("lines", Arguments.integer(1, 9), "Number of lines written, 1 by default")
            .optional("scene", Arguments.oneOf(DemoScenes::Names), "A scene of the demo whose description is shown");

    private Text text;

    private DemoHelp demoHelp;

    @Override
    public void launch(String[] args) {
        demoHelp = DemoHelp.of(this)
                .keys("Tab completes the words in the console")
                .commands("scene SceneArguments2D 3 menuscene",
                        "scene SceneArguments2D 12 (refused before the scene changes)");

        DemoCamera.free(this);
        setClearColor(0.12f, 0.16f, 0.2f);

        text = new Text();
        text.setFontSize(26)
                .setReference(EDirection.LeftUp)
                .setAlignment(ETextAlignment.Left)
                .setPosition(new Vector2f(40, 40))
                .setColor(new Color4f(1f))
                .setMaxWidth(context().getWindow().getInfo().getVirtualSizeRef().x - 80)
                .setText(describe(args));
    }

    // Created by code (menu, smoke test), the scene has no arguments: the defaults are used
    private static String describe(String[] args) {
        // Checked by the command; a scene set by code may receive anything: read without trust
        int lines = 1;
        if (args.length > 0) {
            try {
                lines = Math.max(1, Math.min(9, Integer.parseInt(args[0])));
            } catch (NumberFormatException e) {
                lines = 1;
            }
        }

        StringBuilder text = new StringBuilder("Arguments received (args()): ").append(Arrays.toString(args))
                .append("\nSyntax: scene SceneArguments2D ").append(ARGUMENTS.usage());
        for (int i = 1; i <= lines; ++i)
            text.append("\n  line ").append(i);

        if (args.length > 1) {
            String description = DemoScenes.Description(args[1]);
            text.append("\n\n").append(args[1]).append(": ").append(description == null ? "not a scene of the demo"
                    : description);
        }

        text.append("\n\nTry in the console: scene SceneArguments2D 12 (refused), Tab after the name\nESCAPE: menu");
        return text.toString();
    }

    @Override
    public void update() {
        super.update();

        if (context().getInputManager().inputPressed(ActionId.ESCAPE))
            sceneManager().setNewScene(new MenuScene(), new String[0]);
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();

        text.display();

        demoHelp.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();
        text.unload();
    }
}
