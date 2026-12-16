package io.github.mightycode.mightylib.utils.enginecommand.syntax;

import io.github.mightycode.mightylib.utils.enginecommand.CommandException;

/**
 * A command line that does not follow the declared syntax. Thrown by an ArgumentType for a word it refuses
 * (expected(...): the parser adds the name of the argument and the word), and by the parser itself, with the usage of
 * the branch reached (unless the message gives its own: withUsage(...)).
 */
public final class CommandSyntaxException extends CommandException {
    // What the type expected ("an integer between 1 and 100"), null for a complete message
    private final String expected;
    // The message gives its own usage: the parser adds none
    private final boolean withUsage;

    public CommandSyntaxException(String message) {
        this(message, null, false);
    }

    private CommandSyntaxException(String message, String expected, boolean withUsage) {
        super(message);
        this.expected = expected;
        this.withUsage = withUsage;
    }

    /**
     * Refusal whose message already says how to write the line (a type that knows a better usage than the branch of
     * the command): the parser gives it as it is, without the usage of the branch reached.
     */
    public static CommandSyntaxException withUsage(String message) {
        return new CommandSyntaxException(message, null, true);
    }

    /**
     * Refusal of a word by a type: the parser writes {@code "Expected [expected] for [argument], got ->[word]<-"}.
     * @param expected what the word should have been, with its article: "an integer", "one of : poll, service"
     */
    public static CommandSyntaxException expected(String expected, String word) {
        return new CommandSyntaxException("Expected " + expected + ", got ->" + word + "<-", expected, false);
    }

    // Null for a complete message
    public String getExpected() {
        return expected;
    }

    // True when made by withUsage: the parser adds no usage
    public boolean hasUsage() {
        return withUsage;
    }
}
