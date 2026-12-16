package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.scenes.Scene;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

// The table of the particular cases of the smoke test, without GL
class SmokeCasesTest {
    @Test
    void everyCaseIsASceneOfTheDemoWithItsReason() {
        Set<Class<? extends Scene>> scenes = new HashSet<>();
        for (DemoScenes.Entry<?> entry : DemoScenes.ALL)
            scenes.add(entry.type());

        Set<String> seen = new HashSet<>();
        for (SmokeCases.Case smokeCase : SmokeCases.ALL) {
            String name = smokeCase.type.getSimpleName();
            assertTrue(scenes.contains(smokeCase.type), name + " is not in DemoScenes.ALL");
            assertTrue(seen.add(SmokeCases.NameOf(smokeCase)), SmokeCases.NameOf(smokeCase) + " is declared twice");
            if (smokeCase.variant != null) {
                assertFalse(smokeCase.variant.isEmpty(), name + " has an empty variant");
                assertTrue(smokeCase.variant.indexOf(SmokeCases.VARIANT_SEPARATOR) < 0
                        && !smokeCase.variant.matches(".*\\s.*"), name + ": variant " + smokeCase.variant);
            }
            assertFalse(smokeCase.reason.trim().isEmpty(), name + " has no reason");
            assertTrue(smokeCase.steps > 0, name);
            assertTrue(smokeCase.knownBug == null || !smokeCase.knownBug.trim().isEmpty(), name);
            assertEquals(smokeCase.expectedLevels.size(), smokeCase.expectedPatterns.size(), name);
        }
    }

    @Test
    void aSceneWithoutCaseHasTheDefaultOne() {
        List<SmokeCases.Case> cases = SmokeCases.of(Sprites2D.class);
        assertEquals(1, cases.size());
        SmokeCases.Case smokeCase = cases.get(0);
        assertNull(smokeCase.variant);
        assertEquals("Sprites2D", SmokeCases.NameOf(smokeCase));
        assertEquals(SmokeCases.DEFAULT_STEPS, smokeCase.steps);
        assertFalse(smokeCase.lenient);
        assertFalse(smokeCase.demoAssets);
        assertNull(smokeCase.knownBug);
        assertEquals(0, smokeCase.args.length);
    }

    // Each scene of the demo has exactly one default case, first in its list
    @Test
    void everySceneHasOneDefaultCase() {
        for (DemoScenes.Entry<?> entry : DemoScenes.ALL) {
            List<SmokeCases.Case> cases = SmokeCases.of(entry.type());
            assertNull(cases.get(0).variant, entry.type().getSimpleName());
            for (int i = 1; i < cases.size(); ++i)
                assertNotNull(cases.get(i).variant, entry.type().getSimpleName() + " has two default cases");
        }
    }

    // Each case of the demo runs in exactly one of the two smoke classes, and its name gives it back
    @Test
    void strictAndLenientCasesCoverTheDemo() {
        int count = 0;
        for (DemoScenes.Entry<?> entry : DemoScenes.ALL)
            count += SmokeCases.of(entry.type()).size();

        Set<String> all = new HashSet<>(SmokeRun.Scenes(false));
        for (String lenient : SmokeRun.Scenes(true))
            assertTrue(all.add(lenient), lenient);
        assertEquals(count, all.size());
        for (String name : all)
            assertEquals(name, SmokeCases.NameOf(SmokeRun.CaseOf(name)));
    }

    @Test
    void theVariantIsCutFromTheNameOfTheScene() {
        assertEquals("Sprites2D", SmokeRun.SceneOf("Sprites2D#keys"));
        assertEquals("Sprites2D", SmokeRun.SceneOf("Sprites2D"));
        assertSame(Sprites2D.class, SmokeRun.TypeOf("Sprites2D#keys"));
    }

    @Test
    void theManifestOfTheDemonstrationPackIsRead() {
        assertTrue(Files.isRegularFile(DemoAssets.MANIFEST));
        assertNotNull(DemoAssets.Missing());
    }
}
