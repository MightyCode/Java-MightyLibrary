package io.github.mightycode.mightylibdemo.main;

import io.github.mightycode.mightylib.inputs.InputScheme;

// Schemes of the demo, declared with their first player in DemoPlugin: the two halves of the keyboard of the duel
public class SchemeId {
    // W A S D (their positions) and space, of player 0 at the start
    public static final InputScheme DUEL_LEFT = InputScheme.of("demo:duel_left_side");
    // The arrows and enter, of player 1 at the start
    public static final InputScheme DUEL_RIGHT = InputScheme.of("demo:duel_right_side");
}
