package io.github.mightycode.mightylibdemo.main;

import io.github.mightycode.mightylib.inputs.ActionSet;

// The actions of the demo used at the same time (DemoPlugin): one input chosen by the player for two actions of a set is
// a conflict. The reserved keys (ESCAPE, F1, Page Up, Page Down) and F7 are in none: they meet every action
public class SetId {
    // The player of LuaPlatformer2D
    public static final ActionSet PLATFORMER = ActionSet.of("demo:platformer");
    // The two players of Duel2D
    public static final ActionSet DUEL = ActionSet.of("demo:duel");
    // Everything else: the cameras, the tools and the games of the scenes
    public static final ActionSet SCENES = ActionSet.of("demo:scenes");
}
