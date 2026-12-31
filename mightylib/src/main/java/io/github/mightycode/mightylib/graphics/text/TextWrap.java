package io.github.mightycode.mightylib.graphics.text;

/**
 * Word wrapping and cutting without GL: the width of a line is given by the caller (Text.measureWidth in the game).
 *
 * <p>The breaks are line feeds added after the space that ends a word, so the characters keep their index (the line
 * feeds do not count as characters in a Text: cursors and selections of the original text still match). A word
 * longer than a line is cut where the line is full, one character at least per line. The explicit line feeds of the
 * text are kept.
 */
public final class TextWrap {
    /** Width of one line, without line feed, in the unit of the maximum width. */
    public interface ILineWidth {
        float of(CharSequence line);
    }

    // Three characters every font has, not the single one that a font of a game often misses (drawn as a space)
    private static final String ELLIPSIS = "...";

    private TextWrap() {}

    /**
     * @param maxWidth the widest a line may be, spaces at its end not counted; 0 or less: no wrapping
     * @return the text with a line feed added at each break
     */
    public static String Wrap(String text, float maxWidth, ILineWidth width) {
        if (text == null || text.isEmpty() || maxWidth <= 0)
            return text == null ? "" : text;

        StringBuilder result = new StringBuilder(text.length() + 8);
        int lineStart = 0;
        while (true) {
            int lineEnd = text.indexOf('\n', lineStart);
            if (lineEnd < 0)
                lineEnd = text.length();

            WrapLine(text, lineStart, lineEnd, maxWidth, width, result);
            if (lineEnd == text.length())
                break;

            result.append('\n');
            lineStart = lineEnd + 1;
        }

        return result.toString();
    }

    /**
     * Cuts each line wider than this, "..." at its end (after the last character that leaves room for it, the spaces
     * before it removed). A line without room for "..." is "..." alone.
     *
     * @return the text itself when all its lines fit
     */
    public static String Ellipsize(String text, float maxWidth, ILineWidth width) {
        if (text == null)
            return "";

        StringBuilder result = new StringBuilder(text.length() + ELLIPSIS.length());
        boolean cut = false;
        int lineStart = 0;
        while (true) {
            int lineEnd = text.indexOf('\n', lineStart);
            if (lineEnd < 0)
                lineEnd = text.length();

            CharSequence line = text.subSequence(lineStart, lineEnd);
            if (width.of(line) <= maxWidth) {
                result.append(line);
            } else {
                cut = true;
                result.append(line, 0, FittingLength(line, maxWidth - width.of(ELLIPSIS), width)).append(ELLIPSIS);
            }
            if (lineEnd == text.length())
                break;

            result.append('\n');
            lineStart = lineEnd + 1;
        }

        return cut ? result.toString() : text;
    }

    // The longest start of the line that fits, without the spaces at its end; the width grows with the length
    private static int FittingLength(CharSequence line, float maxWidth, ILineWidth width) {
        int fits = 0, tooLong = line.length();
        while (tooLong - fits > 1) {
            int middle = (fits + tooLong) >>> 1;
            if (width.of(line.subSequence(0, middle)) <= maxWidth)
                fits = middle;
            else
                tooLong = middle;
        }

        return TrimmedLength(line.subSequence(0, fits));
    }

    /**
     * The length of a line without the spaces at its end: a wrapped line keeps the space before its break (the
     * characters keep their index), which must not count in its width.
     */
    public static int TrimmedLength(CharSequence line) {
        int length = line.length();
        while (length > 0 && line.charAt(length - 1) == ' ')
            --length;

        return length;
    }

    // One explicit line: text[from, to)
    private static void WrapLine(String text, int from, int to, float maxWidth, ILineWidth width, StringBuilder out) {
        int visualStart = from;
        int index = from;
        while (index < to) {
            int wordEnd = index;
            while (wordEnd < to && text.charAt(wordEnd) != ' ')
                ++wordEnd;
            int tokenEnd = wordEnd;
            while (tokenEnd < to && text.charAt(tokenEnd) == ' ')
                ++tokenEnd;

            if (width.of(text.subSequence(visualStart, wordEnd)) <= maxWidth) {
                index = tokenEnd;
            } else if (index > visualStart) {
                // The word starts a new line
                out.append(text, visualStart, index).append('\n');
                visualStart = index;
            } else {
                // Alone on its line and still too wide: cut where the line is full, one character at least
                int cut = index + 1;
                while (cut < wordEnd && width.of(text.subSequence(visualStart, cut + 1)) <= maxWidth)
                    ++cut;

                out.append(text, visualStart, cut);
                if (cut < to)
                    out.append('\n');
                visualStart = cut;
                index = cut;
            }
        }

        out.append(text, visualStart, to);
    }
}
