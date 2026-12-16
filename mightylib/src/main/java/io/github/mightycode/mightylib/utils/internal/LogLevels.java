package io.github.mightycode.mightylib.utils.internal;

import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.Logger;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Thresholds of the {@link Logger} channel read from a text: {@code <level>[,<category>=<level>...]}, in any order
 * ({@code info,resources=debug}, {@code gl=debug}). An invalid item is ignored with a WARNING that names it; the others
 * apply.
 */
public final class LogLevels {
    // Null: the text gives no global threshold
    private final ELogLevel global;
    private final Map<String, ELogLevel> categories;

    private LogLevels(ELogLevel global, Map<String, ELogLevel> categories) {
        this.global = global;
        this.categories = Collections.unmodifiableMap(categories);
    }

    /** The global threshold of the text, null if it gives none. */
    public ELogLevel global() {
        return global;
    }

    /** The category thresholds of the text, in their order. */
    public Map<String, ELogLevel> categories() {
        return categories;
    }

    /** Reads the text; source names it in the warnings (a property). */
    public static LogLevels Parse(String source, String text) {
        ELogLevel global = null;
        Map<String, ELogLevel> categories = new LinkedHashMap<>();
        for (String item : text.split(",", -1)) {
            String trimmed = item.trim();
            if (trimmed.isEmpty())
                continue;

            int equal = trimmed.indexOf('=');
            if (equal < 0) {
                ELogLevel level = ELogLevel.parse(trimmed);
                if (level == null)
                    Invalid(source, trimmed);
                else
                    global = level;
                continue;
            }

            String category = trimmed.substring(0, equal).trim();
            ELogLevel level = ELogLevel.parse(trimmed.substring(equal + 1));
            if (category.isEmpty() || level == null)
                Invalid(source, trimmed);
            else
                categories.put(category, level);
        }
        return new LogLevels(global, categories);
    }

    private static void Invalid(String source, String item) {
        Logger.Warn(Logger.CATEGORY_CONFIG, source + " : invalid item ->" + item
                + "<-, expected <level> or <category>=<level>, level debug, info, warning or error");
    }
}
