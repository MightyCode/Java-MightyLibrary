package io.github.mightycode.mightylibdemo.scenes;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SceneChoicesTest {
    private static List<String> labels(List<SceneChoices.Entry> entries) {
        List<String> labels = new ArrayList<>();
        for (SceneChoices.Entry entry : entries)
            labels.add(entry.label());
        return labels;
    }

    private static List<String> commands(List<SceneChoices.Entry> entries) {
        List<String> commands = new ArrayList<>();
        for (SceneChoices.Entry entry : entries)
            commands.add(entry.name());
        return commands;
    }

    @Test
    void sortsByTheShortNameIgnoringTheCase() {
        SceneChoices choices = new SceneChoices(List.of("Scene3D", "GLLoading", "Arcade2D", "gamepadScene", "crates2d.CratesScene"),
                Set.of());

        assertEquals(List.of("Arcade2D", "CratesScene", "gamepadScene", "GLLoading", "Scene3D"), labels(choices.entries()));
    }

    @Test
    void theCommandKeepsTheRelativeName() {
        SceneChoices choices = new SceneChoices(List.of("crates2d.CratesScene"), Set.of());

        SceneChoices.Entry entry = choices.entries().get(0);
        assertEquals("CratesScene", entry.label());
        assertEquals("crates2d.CratesScene", entry.name());
        assertEquals("CratesScene", entry.shortName());
    }

    @Test
    void hiddenScenesAreNotOffered() {
        SceneChoices choices = new SceneChoices(List.of("MenuScene", "Scene2D", "loadingScenes.LoadingSceneImplementation"),
                Set.of("MenuScene", "loadingScenes.LoadingSceneImplementation"));

        assertEquals(List.of("Scene2D"), commands(choices.entries()));
    }

    @Test
    void relativeNameIsShownOnlyForScenesWithTheSameShortName() {
        SceneChoices choices = new SceneChoices(List.of("Game.Level", "Other.Level", "Alone", "Game.Menu"), Set.of());

        assertEquals(List.of("Alone", "Game.Level", "Menu", "Other.Level"), labels(choices.entries()));
        assertEquals(List.of("Alone", "Game.Level", "Game.Menu", "Other.Level"), commands(choices.entries()));
    }

    @Test
    void aHiddenSceneDoesNotMakeTheNameShared() {
        SceneChoices choices = new SceneChoices(List.of("Game.Level", "Other.Level"), Set.of("Other.Level"));

        assertEquals(List.of("Level"), labels(choices.entries()));
    }

    @Test
    void filterContainsTheTextIgnoringTheCase() {
        SceneChoices choices = new SceneChoices(List.of("Scene2D", "Scene3D", "Scene3DBis", "Arcade2D", "PathfindingScene2D"), Set.of());

        assertEquals(List.of("Scene3D", "Scene3DBis"), labels(choices.filter("e3d")));
        assertEquals(List.of("Arcade2D", "PathfindingScene2D", "Scene2D"), labels(choices.filter("2D")));
        assertEquals(List.of("PathfindingScene2D", "Scene2D"), labels(choices.filter(" SCENE2 ")));
    }

    @Test
    void filterLooksAtTheShortNameOnly() {
        SceneChoices choices = new SceneChoices(List.of("crates2d.CratesScene", "Scene2D"), Set.of());

        // Not "crates2d": it is the package, not the short name
        assertTrue(choices.filter("crates2d").isEmpty());
        assertEquals(List.of("CratesScene"), labels(choices.filter("crates")));
        assertTrue(choices.filter("2D.").isEmpty());
    }

    @Test
    void emptyFilterGivesEverything() {
        SceneChoices choices = new SceneChoices(List.of("B", "A"), Set.of());

        assertEquals(List.of("A", "B"), labels(choices.filter("")));
        assertEquals(List.of("A", "B"), labels(choices.filter("   ")));
        assertEquals(List.of("A", "B"), labels(choices.filter(null)));
    }

    @Test
    void noMatchGivesAnEmptyList() {
        SceneChoices choices = new SceneChoices(List.of("A"), Set.of());

        assertTrue(choices.filter("zzz").isEmpty());
    }

    @Test
    void sortsByDateNewestFirstAndScenesWithoutDateLast() {
        SceneChoices choices = new SceneChoices(List.of("A", "B", "C", "D"), Set.of());
        choices.setDates(Map.of(
                "A", new SceneHistory.Dates(10, 50),
                "B", new SceneHistory.Dates(30, 30),
                "C", new SceneHistory.Dates(20, 40)));

        choices.setSort(SceneChoices.ESort.ADDED);
        assertEquals(List.of("B", "C", "A", "D"), labels(choices.entries()));

        choices.setSort(SceneChoices.ESort.MODIFIED);
        assertEquals(List.of("A", "C", "B", "D"), labels(choices.entries()));

        choices.setSort(SceneChoices.ESort.NAME);
        assertEquals(List.of("A", "B", "C", "D"), labels(choices.entries()));
    }

    private static SceneChoices grouped() {
        SceneChoices choices = new SceneChoices(List.of("Zebra2D", "Sprites2D", "Gamepads2D", "Arcade2D",
                "ReferenceSprites2D", "Materials2D", "plugin.Other"), Set.of());
        choices.setCategories(Map.of(
                        "Zebra2D", EDemoGroup.GAMES,
                        "Arcade2D", EDemoGroup.GAMES,
                        "Sprites2D", EDemoGroup.RENDERING_2D,
                        "Materials2D", EDemoGroup.RENDERING_2D,
                        "Gamepads2D", EDemoGroup.INPUT,
                        "ReferenceSprites2D", EDemoGroup.REFERENCES),
                Map.of(
                        "Zebra2D", EDemoKind.SAMPLE_GAME,
                        "Arcade2D", EDemoKind.TESTBED,
                        "Sprites2D", EDemoKind.TESTBED,
                        "Materials2D", EDemoKind.TESTBED,
                        "Gamepads2D", EDemoKind.TESTBED,
                        "ReferenceSprites2D", EDemoKind.REFERENCE));
        return choices;
    }

    @Test
    void sortsByGroupThenByNameByDefault() {
        SceneChoices choices = grouped();

        assertEquals(SceneChoices.ESort.GROUP, choices.sort());
        // The order of EDemoGroup, a scene without group last
        assertEquals(List.of("Arcade2D", "Zebra2D", "Materials2D", "Sprites2D", "Gamepads2D", "Other"),
                labels(choices.entries()));
        assertEquals(EDemoGroup.GAMES, choices.entries().get(0).group());
        assertEquals(EDemoKind.SAMPLE_GAME, choices.entries().get(1).kind());
        assertNull(choices.entries().get(5).group());
        assertNull(choices.entries().get(5).kind());

        choices.setSort(SceneChoices.ESort.NAME);
        assertEquals(List.of("Arcade2D", "Gamepads2D", "Materials2D", "Other", "Sprites2D", "Zebra2D"),
                labels(choices.entries()));
    }

    @Test
    void withoutCategoriesTheGroupSortIsTheNameSort() {
        SceneChoices choices = new SceneChoices(List.of("B", "A"), Set.of());

        assertEquals(SceneChoices.ESort.GROUP, choices.sort());
        assertEquals(List.of("A", "B"), labels(choices.entries()));
    }

    @Test
    void filterLooksAtTheLabelOfTheGroupToo() {
        SceneChoices choices = grouped();

        // "2D rendering": the group; Gamepads2D: the name
        assertEquals(List.of("Materials2D", "Sprites2D"), labels(choices.filter("rendering")));
        assertEquals(List.of("Gamepads2D"), labels(choices.filter(" INPUT ")));
        assertEquals(List.of("Arcade2D", "Zebra2D", "Gamepads2D"), labels(choices.filter("ga")));
        // A scene without group is found by its name
        assertEquals(List.of("Other"), labels(choices.filter("oth")));
    }

    @Test
    void imageReferencesAreListedOnlyWhenTheFilterNamesThem() {
        SceneChoices choices = grouped();

        assertFalse(labels(choices.entries()).contains("ReferenceSprites2D"));
        assertFalse(labels(choices.filter("  ")).contains("ReferenceSprites2D"));
        // By its name, by its group
        assertEquals(List.of("ReferenceSprites2D"), labels(choices.filter("reference")));
        assertEquals(List.of("ReferenceSprites2D"), labels(choices.filter("image ref")));
        assertEquals(List.of("Sprites2D", "ReferenceSprites2D"), labels(choices.filter("sprites")));
        // Every sort leaves them out without filter
        choices.setSort(SceneChoices.ESort.NAME);
        assertFalse(labels(choices.entries()).contains("ReferenceSprites2D"));
    }

    @Test
    void theFilterKeepsTheSort() {
        SceneChoices choices = new SceneChoices(List.of("Scene2D", "Arcade2D", "Scene3D"), Set.of());
        choices.setDates(Map.of("Scene2D", new SceneHistory.Dates(1, 1), "Arcade2D", new SceneHistory.Dates(2, 2)));
        choices.setSort(SceneChoices.ESort.ADDED);

        assertEquals(List.of("Arcade2D", "Scene2D"), labels(choices.filter("2d")));
    }

    @Test
    void sameDateSortsByName() {
        SceneChoices choices = new SceneChoices(List.of("Zeta", "alpha"), Set.of());
        choices.setDates(Map.of("Zeta", new SceneHistory.Dates(5, 5), "alpha", new SceneHistory.Dates(5, 5)));
        choices.setSort(SceneChoices.ESort.ADDED);

        assertEquals(List.of("alpha", "Zeta"), labels(choices.entries()));
    }

    @Test
    void sortCycles() {
        assertEquals(SceneChoices.ESort.NAME, SceneChoices.ESort.GROUP.next());
        assertEquals(SceneChoices.ESort.ADDED, SceneChoices.ESort.NAME.next());
        assertEquals(SceneChoices.ESort.MODIFIED, SceneChoices.ESort.ADDED.next());
        assertEquals(SceneChoices.ESort.GROUP, SceneChoices.ESort.MODIFIED.next());
    }
}
