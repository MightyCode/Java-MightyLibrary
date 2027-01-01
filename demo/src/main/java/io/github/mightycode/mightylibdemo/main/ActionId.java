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

    // V: the view of Scene3D split in two, linear on the left, gamma on the right
    public static final InputAction SPLIT_VIEW = InputAction.of("demo:split_view");

    // The player of LuaPlatformer2D, read by its script (it runs with MOVE_LEFT_2D, MOVE_RIGHT_2D and aims its strikes
    // with MOVE_UP_2D, MOVE_DOWN_2D): space or the south button to jump, E or K or the north button to interact, X or
    // the west button to strike
    public static final InputAction JUMP = InputAction.of("demo:jump");
    public static final InputAction INTERACT = InputAction.of("demo:interact");
    public static final InputAction STRIKE = InputAction.of("demo:strike");

    // Two players on the same actions, each with a half of the keyboard (SchemeId) and a gamepad (Inputs2D)
    public static final InputAction DUEL_LEFT = InputAction.of("demo:duel_left");
    public static final InputAction DUEL_RIGHT = InputAction.of("demo:duel_right");
    public static final InputAction DUEL_UP = InputAction.of("demo:duel_up");
    public static final InputAction DUEL_DOWN = InputAction.of("demo:duel_down");
    public static final InputAction DUEL_FIRE = InputAction.of("demo:duel_fire");
    // R: the players swap their halves of the keyboard
    public static final InputAction DUEL_SWAP = InputAction.of("demo:duel_swap");

    // Throw2D: held to give the strength of the throw, also validates its menus
    public static final InputAction THROW = InputAction.of("demo:throw");

    // Submarine2D: the submarine in its view, its torpedoes while it is held
    public static final InputAction SUBMARINE_UP = InputAction.of("demo:submarine_up");
    public static final InputAction SUBMARINE_DOWN = InputAction.of("demo:submarine_down");
    public static final InputAction SUBMARINE_LEFT = InputAction.of("demo:submarine_left");
    public static final InputAction SUBMARINE_RIGHT = InputAction.of("demo:submarine_right");
    public static final InputAction SUBMARINE_FIRE = InputAction.of("demo:submarine_fire");

    public static final InputAction SELECT_UP = InputAction.of("demo:select_up");
    public static final InputAction SELECT_DOWN = InputAction.of("demo:select_down");
}
