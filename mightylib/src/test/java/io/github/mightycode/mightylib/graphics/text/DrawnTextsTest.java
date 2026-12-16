package io.github.mightycode.mightylib.graphics.text;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The texts of one engine
class DrawnTextsTest {
    private final DrawnTexts texts = new DrawnTexts();

    @Test
    void theTextsOfTheFrameInProgressAreNotGivenYet() {
        texts.beginFrame();
        texts.record("a", 0, 0, 1, 1, 10);

        assertTrue(texts.last().isEmpty());
    }

    @Test
    void theLastCompleteFrameIsSortedFromTopToBottomThenLeftToRight() {
        texts.beginFrame();
        texts.record("second row", 5, 20, 1, 1, 10);
        texts.record("first row right", 50, 10, 1, 1, 10);
        texts.record("first row left", 5, 10, 1, 1, 10);
        texts.beginFrame();

        List<DrawnTexts.Entry> last = texts.last();
        assertEquals(3, last.size());
        assertEquals("first row left", last.get(0).text());
        assertEquals("first row right", last.get(1).text());
        assertEquals("second row", last.get(2).text());
    }

    @Test
    void aNewFrameReplacesTheOldOne() {
        texts.beginFrame();
        texts.record("old", 0, 0, 1, 1, 10);
        texts.beginFrame();
        texts.record("new", 0, 0, 1, 1, 10);
        texts.beginFrame();

        List<DrawnTexts.Entry> last = texts.last();
        assertEquals(1, last.size());
        assertEquals("new", last.get(0).text());
    }

    @Test
    void twoEnginesKeepTheirOwnTexts() {
        DrawnTexts other = new DrawnTexts();
        texts.beginFrame();
        texts.record("mine", 0, 0, 1, 1, 10);
        texts.beginFrame();
        other.beginFrame();

        assertEquals(1, texts.last().size());
        assertTrue(other.last().isEmpty());
    }
}
