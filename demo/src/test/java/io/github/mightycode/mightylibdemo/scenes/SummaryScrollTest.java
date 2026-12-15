package io.github.mightycode.mightylibdemo.scenes;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The summary of a scene in the panel of the menu: description, zones, and the lines shown when it is too long
class SummaryScrollTest {
    private static final String SIX_LINES = "1\n2\n3\n4\n5\n6";

    @Test
    void theSummaryIsTheDescriptionThenOneLinePerZone() {
        // SharedMaterial2D declares its zones: the menu lists them under its description
        DemoScenes.Entry<?> entry = DemoScenes.Find(SharedMaterial2D.class);
        assertFalse(entry.zones().isEmpty());

        String[] lines = SummaryScroll.Summary(entry.description(), entry.zones()).split("\n", -1);
        assertEquals(entry.description(), lines[0]);
        assertEquals("", lines[1]);
        assertEquals(entry.zones().size() + 2, lines.length);
        for (int i = 0; i < entry.zones().size(); ++i)
            assertEquals("- " + entry.zones().get(i).line(), lines[i + 2]);
    }

    @Test
    void aSceneWithoutZonesIsItsDescriptionAlone() {
        assertEquals("A scene.", SummaryScroll.Summary("A scene.", List.of()));
    }

    @Test
    void aTextThatFitsIsShownWhole() {
        SummaryScroll scroll = new SummaryScroll(6);
        scroll.setText(SIX_LINES);

        assertFalse(scroll.overflows());
        assertEquals(SIX_LINES, scroll.visibleText());
        assertEquals("", scroll.position());
        assertFalse(scroll.scroll(1));
    }

    @Test
    void aLongTextShowsItsWindowOfLines() {
        SummaryScroll scroll = new SummaryScroll(4);
        scroll.setText(SIX_LINES);

        assertTrue(scroll.overflows());
        assertEquals("1\n2\n3\n4", scroll.visibleText());
        assertEquals("Lines 1-4 of 6 (wheel)", scroll.position());

        assertTrue(scroll.scroll(1));
        assertEquals("2\n3\n4\n5", scroll.visibleText());
        assertEquals("Lines 2-5 of 6 (wheel)", scroll.position());
    }

    @Test
    void theScrollStopsAtBothEnds() {
        SummaryScroll scroll = new SummaryScroll(4);
        scroll.setText(SIX_LINES);

        assertFalse(scroll.scroll(-3));
        assertEquals(0, scroll.first());
        assertTrue(scroll.scroll(10));
        assertEquals(2, scroll.first());
        assertEquals("3\n4\n5\n6", scroll.visibleText());
        assertFalse(scroll.scroll(1));
        assertTrue(scroll.scroll(-10));
        assertEquals(0, scroll.first());
    }

    @Test
    void anotherTextStartsAtItsFirstLineTheSameOneKeepsItsPlace() {
        SummaryScroll scroll = new SummaryScroll(2);
        scroll.setText(SIX_LINES);
        scroll.scroll(3);

        scroll.setText(SIX_LINES);
        assertEquals(3, scroll.first());

        scroll.setText("a\nb\nc");
        assertEquals(0, scroll.first());
        assertEquals("a\nb", scroll.visibleText());
    }

    @Test
    void blankLinesCountAndAnEmptyTextShowsNothing() {
        SummaryScroll scroll = new SummaryScroll(2);
        scroll.setText("a\n\nb");
        assertTrue(scroll.overflows());
        assertEquals("a\n", scroll.visibleText());

        scroll.setText("");
        assertFalse(scroll.overflows());
        assertEquals("", scroll.visibleText());

        // No room declared: one line all the same
        SummaryScroll narrow = new SummaryScroll(0);
        narrow.setText("a\nb");
        assertEquals("a", narrow.visibleText());
    }
}
