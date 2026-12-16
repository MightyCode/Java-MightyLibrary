package io.github.mightycode.mightylib.graphics.text;

import io.github.mightycode.mightylib.graphics.text.internal.TextAccess;
import io.github.mightycode.mightylib.main.Engine;

import java.util.ArrayList;
import java.util.List;

/**
 * The texts an engine drew during its last complete frame ({@link Engine#drawnTexts()}), to check what is on screen as
 * text (command {@code gl text}). Main thread of the engine only. Entries are reused from one frame to the next:
 * nothing is allocated once the frames are stable.
 */
public final class DrawnTexts {
    /**
     * A text drawn during the last frame: its content, its box on the screen and its font size.
     */
    public static final class Entry {
        private String text = "";
        private float x;
        private float y;
        private float width;
        private float height;
        private float fontSize;

        public String text() { return text; }

        /** Left of the first character, in the space of the camera of the text. */
        public float x() { return x; }

        /** Top of the first line, in the space of the camera of the text. */
        public float y() { return y; }

        public float width() { return width; }

        public float height() { return height; }

        /** The font size given to Text.setFontSize, in pixels of font. */
        public float fontSize() { return fontSize; }
    }

    // The other packages of the engine reach the members reserved to it through TextAccess
    static {
        TextAccess.setDrawnTexts(new Access());
    }

    private static final class Access implements TextAccess.IDrawnTextsAccess {
        @Override
        public DrawnTexts create() {
            return new DrawnTexts();
        }

        @Override
        public void beginFrame(DrawnTexts texts) {
            texts.beginFrame();
        }
    }

    private List<Entry> current = new ArrayList<>();
    private List<Entry> last = new ArrayList<>();
    private int currentCount = 0;
    private int lastCount = 0;

    DrawnTexts() {}

    // The frame that starts is the one being recorded, the one that ends becomes the one given by last()
    void beginFrame() {
        List<Entry> swap = last;
        last = current;
        lastCount = currentCount;
        current = swap;
        currentCount = 0;
    }

    void record(String text, float x, float y, float width, float height, float fontSize) {
        if (currentCount == current.size())
            current.add(new Entry());

        Entry entry = current.get(currentCount++);
        entry.text = text;
        entry.x = x;
        entry.y = y;
        entry.width = width;
        entry.height = height;
        entry.fontSize = fontSize;
    }

    /** Copy of the texts of the last complete frame, from top to bottom then from left to right. */
    public List<Entry> last() {
        List<Entry> copy = new ArrayList<>(lastCount);
        for (int i = 0; i < lastCount; ++i) {
            Entry source = last.get(i);
            Entry entry = new Entry();
            entry.text = source.text;
            entry.x = source.x;
            entry.y = source.y;
            entry.width = source.width;
            entry.height = source.height;
            entry.fontSize = source.fontSize;
            copy.add(entry);
        }

        copy.sort((a, b) -> a.y != b.y ? Float.compare(a.y, b.y) : Float.compare(a.x, b.x));
        return copy;
    }
}
