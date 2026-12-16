package io.github.mightycode.mightylibdemo.scenes;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SceneHistoryTest {
    private static final String DIR = SceneHistory.SCENES_DIRECTORY;

    @Test
    void addedIsTheFirstCommitAndModifiedTheLast() {
        String log = "@100\n\nA\t" + DIR + "Sprites2D.java\n\n"
                + "@200\n\nA\t" + DIR + "Arcade2D.java\nM\t" + DIR + "Sprites2D.java\n\n"
                + "@300\n\nM\t" + DIR + "Arcade2D.java\n";

        Map<String, SceneHistory.Dates> dates = SceneHistory.ByRelativeName(SceneHistory.ParseLog(log));

        assertEquals(100, dates.get("Sprites2D").added());
        assertEquals(200, dates.get("Sprites2D").modified());
        assertEquals(200, dates.get("Arcade2D").added());
        assertEquals(300, dates.get("Arcade2D").modified());
    }

    @Test
    void aRenameKeepsTheDateOfAddition() {
        String log = "@100\nA\t" + DIR + "Old.java\n"
                + "@200\nR087\t" + DIR + "Old.java\t" + DIR + "Platformer2D/New.java\n";

        Map<String, SceneHistory.Dates> dates = SceneHistory.ByRelativeName(SceneHistory.ParseLog(log));

        assertFalse(dates.containsKey("Old"));
        assertEquals(100, dates.get("Platformer2D.New").added());
        assertEquals(200, dates.get("Platformer2D.New").modified());
    }

    @Test
    void aMoveFromAnOldFolderKeepsTheDateOfAddition() {
        String oldDir = "old/folder/scenes/";
        String log = "@100\nA\t" + oldDir + "Sprites2D.java\n"
                + "@200\nM\t" + oldDir + "Sprites2D.java\n"
                + "@300\nR100\t" + oldDir + "Sprites2D.java\t" + DIR + "Sprites2D.java\n";

        Map<String, SceneHistory.Dates> dates = SceneHistory.ByRelativeName(SceneHistory.ParseLog(log));

        assertEquals(1, dates.size());
        assertEquals(100, dates.get("Sprites2D").added());
        assertEquals(300, dates.get("Sprites2D").modified());
    }

    @Test
    void theStatusOfTheCurrentFolderIsReadAfterAMove() {
        Map<String, SceneHistory.Dates> byPath = SceneHistory.ParseLog(
                "@100\nA\told/scenes/Sprites2D.java\n@200\nR100\told/scenes/Sprites2D.java\t" + DIR + "Sprites2D.java\n");
        SceneHistory.ApplyStatus(byPath, " M " + DIR + "Sprites2D.java\n", path -> 500);

        Map<String, SceneHistory.Dates> dates = SceneHistory.ByRelativeName(byPath);

        assertEquals(100, dates.get("Sprites2D").added());
        assertEquals(500, dates.get("Sprites2D").modified());
    }

    @Test
    void aDeletedSceneHasNoDates() {
        String log = "@100\nA\t" + DIR + "Gone.java\n@200\nD\t" + DIR + "Gone.java\n";

        assertTrue(SceneHistory.ParseLog(log).isEmpty());
    }

    @Test
    void changesNotCommittedTakeTheDateOfTheFile() {
        Map<String, SceneHistory.Dates> byPath = SceneHistory.ParseLog("@100\nA\t" + DIR + "Sprites2D.java\n");
        String status = " M " + DIR + "Sprites2D.java\n?? " + DIR + "NewScene2D.java\n";

        SceneHistory.ApplyStatus(byPath, status, path -> 500);
        Map<String, SceneHistory.Dates> dates = SceneHistory.ByRelativeName(byPath);

        assertEquals(100, dates.get("Sprites2D").added());
        assertEquals(500, dates.get("Sprites2D").modified());
        assertEquals(500, dates.get("NewScene2D").added());
        assertEquals(500, dates.get("NewScene2D").modified());
    }

    @Test
    void onlyTheSourcesOfTheScenesCount() {
        String log = "@100\nA\t" + DIR + "notes.txt\nA\tsrc/Other.java\nA\t" + DIR + "Sprites2D.java\n";

        assertEquals(1, SceneHistory.ByRelativeName(SceneHistory.ParseLog(log)).size());
    }
}
