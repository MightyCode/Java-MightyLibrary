package io.github.mightycode.mightylibdemo.main;

import io.github.mightycode.mightylib.saves.GameSave;
import io.github.mightycode.mightylib.saves.GameSaves;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// The single slot of a sample game: found again, and never written over when it can't be read
class DemoSavesTest {
    private static final String SLOT = "sample";

    private static int gems(GameSave save) {
        return save.section(DemoPlugin.NAMESPACE).values().getInt("gems", 0);
    }

    @Test
    void theSaveIsFoundAgain() {
        try (TestEngine engine = MightyTest.headless(new DemoTestConfig().get()).start()) {
            GameSaves saves = engine.engine().saves();
            engine.run(() -> {
                DemoSaves.play(saves, SLOT).section(DemoPlugin.NAMESPACE).values().setInt("gems", 3);
                DemoSaves.write(saves);
                assertEquals(3, gems(DemoSaves.play(saves, SLOT)));
                assertEquals(SLOT, saves.currentSlot());
            });
        }
    }

    @Test
    void aSlotOfALaterVersionIsKept() throws Exception {
        try (TestEngine engine = MightyTest.headless(new DemoTestConfig().get()).start()) {
            GameSaves saves = engine.engine().saves();
            String later = "{\"format\": 999}";
            engine.engine().playerData().write("saves/" + SLOT + ".json", later).get();
            engine.run(() -> {
                assertEquals(0, gems(DemoSaves.play(saves, SLOT)), "a game all the same");
                assertFalse(saves.hasCurrent());
                DemoSaves.write(saves);
            });
            assertEquals(later, engine.engine().playerData().readString("saves/" + SLOT + ".json").orElseThrow());
        }
    }
}
