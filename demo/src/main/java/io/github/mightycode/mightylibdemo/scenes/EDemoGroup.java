package io.github.mightycode.mightylibdemo.scenes;

/**
 * The groups of the scenes of the demo, one per group of features of the engine, in the order of the menu and of
 * the page of the manual. Declared by each entry of DemoScenes; the registry of the engine knows nothing of them.
 */
public enum EDemoGroup {
    GAMES("Games"),
    RENDERING_2D("2D rendering"),
    LIGHTING_2D("2D lighting"),
    SCREEN_EFFECTS_2D("2D screen effects"),
    VECTOR("Vector drawing"),
    DEV_TOOLS("Development tools"),
    INPUT("Input"),
    GUI_SOUND("GUI and sound"),
    RESOURCES("Resources"),
    // Windows, contexts and engines of one process
    WINDOWS("Windows"),
    // Services, network, scripts
    ENGINE("Engine"),
    ALGORITHMS("Algorithms"),
    STRESS("Stress tests"),
    RENDERING_3D("3D rendering"),
    REFERENCES("Image references"),
    MENU("Menu");

    private final String label;

    EDemoGroup(String label) {
        this.label = label;
    }

    // The name shown by the menu and the manual
    public String label() {
        return label;
    }
}
