/**
 * The examples of the user manual as a Java module: they read the library only, as a game does, so they can only use
 * what it exports. It exports nothing.
 */
module io.github.mightycode.mightylibmanual {
    // JOML, org.json, java.desktop, JBox2D and GLFW (the key codes) come with the engine (requires transitive)
    requires io.github.mightycode.mightylib;
}
