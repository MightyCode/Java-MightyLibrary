package io.github.mightycode.mightylibdemo.scenes;

/**
 * What a scene of the demo is for. The lessons are not here: they are the tested examples of the manual.
 */
public enum EDemoKind {
    // Checks a system of the engine by eye
    TESTBED("Testbed"),
    // A small game made of several systems
    SAMPLE_GAME("Sample game"),
    // Measures a cost
    STRESS("Stress test"),
    // The still picture of an image test: out of the menu unless searched
    REFERENCE("Image reference");

    private final String label;

    EDemoKind(String label) {
        this.label = label;
    }

    // The name shown by the menu and the manual
    public String label() {
        return label;
    }
}
