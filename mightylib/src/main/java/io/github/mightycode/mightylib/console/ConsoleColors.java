package io.github.mightycode.mightylib.console;

import io.github.mightycode.mightylib.console.internal.ConsoleLog;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.math.color.Color4f;

/** Colors of the console, gathered here until there is a theme. */
final class ConsoleColors {
    static final Color4f OUT = new Color4f(0.55f, 0.55f, 0.55f, 1f);
    static final Color4f ERR = new Color4f(0.85f, 0.5f, 0.35f, 1f);
    static final Color4f COMMAND = new Color4f(1f, 0.85f, 0.35f, 1f);
    static final Color4f RESULT = new Color4f(1f, 1f, 1f, 1f);
    static final Color4f ERROR = new Color4f(1f, 0.35f, 0.35f, 1f);
    static final Color4f MESSAGE = new Color4f(0.55f, 0.85f, 1f, 1f);
    static final Color4f DATA = new Color4f(0.6f, 0.7f, 0.8f, 1f);
    // Messages of the Logger channel, by level
    static final Color4f LOG_DEBUG = new Color4f(0.45f, 0.45f, 0.5f, 1f);
    static final Color4f LOG_INFO = new Color4f(0.7f, 0.7f, 0.7f, 1f);
    static final Color4f LOG_WARNING = new Color4f(1f, 0.7f, 0.25f, 1f);
    static final Color4f LOG_ERROR = new Color4f(1f, 0.3f, 0.3f, 1f);
    static final Color4f INPUT = new Color4f(1f, 1f, 1f, 1f);
    // Indicator of the lines below the view, and its background
    static final Color4f INDICATOR = new Color4f(1f, 1f, 1f, 1f);
    static final Color4f INDICATOR_BACKGROUND = new Color4f(0.2f, 0.35f, 0.6f, 0.9f);
    // Behind the selected text
    static final Color4f SELECTION = new Color4f(0.25f, 0.45f, 0.85f, 0.6f);
    // Width shown selected after a line whose end is selected
    static final float SELECTION_LINE_END = 4;

    private ConsoleColors() {}

    static Color4f of(ConsoleLog.Line line) {
        ELogLevel level = line.getLogLevel();
        if (level == null)
            return of(line.getType());

        switch (level) {
            case DEBUG:
                return LOG_DEBUG;
            case WARNING:
                return LOG_WARNING;
            case ERROR:
                return LOG_ERROR;
            default:
                return LOG_INFO;
        }
    }

    static Color4f of(ConsoleLog.EType type) {
        switch (type) {
            case ERR:
                return ERR;
            case ERROR:
                return ERROR;
            case COMMAND:
                return COMMAND;
            case RESULT:
                return RESULT;
            case MESSAGE:
                return MESSAGE;
            case DATA:
                return DATA;
            default:
                return OUT;
        }
    }
}
