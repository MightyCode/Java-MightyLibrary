package io.github.mightycode.mightylibdemo.main;

import io.github.mightycode.mightylib.inputs.InputAction;

// Actions of the demo, declared with their default bindings in DemoPlugin
public class ActionId {
    public static final InputAction MOVE_RIGHT = InputAction.of("demo:move_right");
    public static final InputAction MOVE_LEFT = InputAction.of("demo:move_left");
    public static final InputAction MOVE_FORWARD = InputAction.of("demo:move_forward");
    public static final InputAction MOVE_BACKWARD = InputAction.of("demo:move_backward");
    public static final InputAction MOVE_UP = InputAction.of("demo:move_up");
    public static final InputAction MOVE_DOWN = InputAction.of("demo:move_down");

    public static final InputAction MOVE_RIGHT_2D = InputAction.of("demo:move_right_2d");
    public static final InputAction MOVE_LEFT_2D = InputAction.of("demo:move_left_2d");
    public static final InputAction MOVE_UP_2D = InputAction.of("demo:move_up_2d");
    public static final InputAction MOVE_DOWN_2D = InputAction.of("demo:move_down_2d");

    public static final InputAction SHIFT = InputAction.of("demo:shift");
    public static final InputAction LEFT_CLICK = InputAction.of("demo:left_click");
    public static final InputAction RIGHT_CLICK = InputAction.of("demo:right_click");
    public static final InputAction MIDDLE_CLICK = InputAction.of("demo:middle_click");
    public static final InputAction ESCAPE = InputAction.of("demo:escape");
    public static final InputAction ENTER = InputAction.of("demo:enter");
    public static final InputAction TAB = InputAction.of("demo:tab");

    // F1: opens and closes the help panel of a scene (DemoHelp)
    public static final InputAction HELP = InputAction.of("demo:help");

    // Page Down, Page Up: the camera framed on the next and the previous zone of a scene (DemoZones)
    public static final InputAction ZONE_NEXT = InputAction.of("demo:zone_next");
    public static final InputAction ZONE_PREVIOUS = InputAction.of("demo:zone_previous");

    // F7: switch the color space of the current scene (ColorSpaceToggleService)
    public static final InputAction TOGGLE_COLOR_SPACE = InputAction.of("demo:toggle_color_space");

    // The player of Combat2D: J L to run, I to jump (the camera keeps ZQSD / arrows)
    public static final InputAction ACTOR_LEFT = InputAction.of("demo:actor_left");
    public static final InputAction ACTOR_RIGHT = InputAction.of("demo:actor_right");
    public static final InputAction ACTOR_JUMP = InputAction.of("demo:actor_jump");
    // The player of LuaPlatformer2D, read by its script (it runs with MOVE_LEFT_2D, MOVE_RIGHT_2D): space or the south
    // button to jump, E or K or the north button to interact, X or the west button to strike
    public static final InputAction JUMP = InputAction.of("demo:jump");
    public static final InputAction INTERACT = InputAction.of("demo:interact");
    public static final InputAction STRIKE = InputAction.of("demo:strike");

    // The strikes of the player of Combat2D: T up, F left, G down, H right (it runs with J L, jumps with I)
    public static final InputAction STRIKE_UP = InputAction.of("demo:strike_up");
    public static final InputAction STRIKE_LEFT = InputAction.of("demo:strike_left");
    public static final InputAction STRIKE_DOWN = InputAction.of("demo:strike_down");
    public static final InputAction STRIKE_RIGHT = InputAction.of("demo:strike_right");

    public static final InputAction SELECT_UP = InputAction.of("demo:select_up");
    public static final InputAction SELECT_DOWN = InputAction.of("demo:select_down");
}
