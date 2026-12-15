package io.github.mightycode.mightylibdemo.scenes.devtools;

import io.github.mightycode.mightylibdemo.main.DemoZoneArea;

import java.util.Arrays;
import java.util.function.UnaryOperator;

/**
 * The zone "arguments" of DevTools2D: the arguments the scene declares (SceneArguments) and receives, as typed: a
 * number of lines and the name of a scene of the demo whose description is shown. The command scene completes them
 * and refuses a wrong word before changing the scene; created by code (menu, smoke test), the scene has none.
 */
public final class ArgumentsZone {
    private final DemoZoneArea area;
    private final String usage;
    private final UnaryOperator<String> descriptions;

    /**
     * Built in the init of the scene; rect = {left, top, width, height} in units of the world.
     *
     * @param usage        the syntax of the arguments of the scene, after its name
     * @param descriptions the description of a scene of the demo by its path, null if none
     */
    public ArgumentsZone(float[] rect, String usage, UnaryOperator<String> descriptions) {
        this.area = new DemoZoneArea(rect);
        this.usage = usage;
        this.descriptions = descriptions;
    }

    /** Creates the background and the text of the arguments received: launch of the scene. */
    public void launch(String[] args) {
        area.launch();
        area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 18).setText(describe(args));
    }

    private String describe(String[] args) {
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
                .append("\nSyntax: scene DevTools2D ").append(usage);
        for (int i = 1; i <= lines; ++i)
            text.append("\n  line ").append(i);

        if (args.length > 1) {
            String description = descriptions.apply(args[1]);
            text.append("\n\n").append(args[1]).append(": ").append(description == null ? "not a scene of the demo"
                    : description);
        }

        return text.toString();
    }

    /** Draws the zone, in the world. */
    public void display() {
        area.display();
    }

    /** Frees what the launch created. */
    public void unload() {
        area.unload();
    }
}
