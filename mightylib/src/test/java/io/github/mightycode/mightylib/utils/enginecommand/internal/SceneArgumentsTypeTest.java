package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.SceneArguments;
import io.github.mightycode.mightylib.scenes.SceneRegistry;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandContext;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandParser;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandSyntaxException;
import org.junit.jupiter.api.Test;

import java.util.List;

import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.argument;
import static org.junit.jupiter.api.Assertions.*;

/**
 * The words given to a scene by the syntax of the command scene: each one read by the type of its place in the
 * arguments of the scene named before, kept as typed; any words for a scene without declaration (no GL, no engine).
 */
class SceneArgumentsTypeTest {
    private abstract static class Room extends Scene {}

    private static final SceneRegistry SCENES = new SceneRegistry()
            .declare(Identifier.parse("game:room"), Room.class, () -> null, "A room", SceneArguments.create()
                    .required("room", Arguments.choice("sanctuary", "cave"), "The room")
                    .optional("arrival", Arguments.integer(1, 9), "The arrival point"))
            .declare(Identifier.parse("game:menu"), Room.class, () -> null, "The menu", SceneArguments.create())
            .declare(Identifier.parse("game:free"), Room.class, () -> null, "Any words")
            .freeze();

    // The branches of the command scene, the change replaced by the words it would give
    private static final CommandParser PARSER = new CommandParser(CommandNode.root("scene", "Change the scene")
            .then(argument("name", Arguments.suggest(SCENES::completions), "The scene")
                    .executes(context -> CommandResult.ok("no words"))
                    .then(argument("args", new SceneArgumentsType(() -> SCENES, "name", "args"), "The words")
                            .variadic()
                            .executes(context -> CommandResult.ok(String.join(",", context.<String>getList("args")))))));

    private static CommandContext context() {
        return new CommandContext("scene", ECommandLevel.DEV, null);
    }

    private static String run(String... words) {
        CommandContext context = context();
        CommandParser.Parsed parsed = PARSER.parse(words, context);
        return parsed.getHandler().run(context).getMessage();
    }

    private static String refusal(String... words) {
        return assertThrows(CommandSyntaxException.class, () -> PARSER.parse(words, context())).getMessage();
    }

    @Test
    void wordsAccepted_AreGivenAsTyped() {
        assertEquals("sanctuary", run("room", "sanctuary"));
        assertEquals("cave,03", run("room", "cave", "03"));
        assertEquals("cave,03", run("game:room", "cave", "03"));
        // Read by the choice whatever the case, given as typed
        assertEquals("CAVE", run("room", "CAVE"));
    }

    @Test
    void aWordRefusedByItsType_NamesItsArgumentAndTheUsage() {
        String message = refusal("room", "cave", "12");
        assertTrue(message.contains("<arrival>"), message);
        assertTrue(message.contains("->12<-"), message);
        assertTrue(message.contains("scene game:room <room> [arrival]"), message);
        // The usage of the scene alone, not the one of the command after it
        assertFalse(message.contains("Usage :"), message);

        message = refusal("room", "attic");
        assertTrue(message.contains("<room>"), message);
    }

    @Test
    void tooManyWords_AreRefused() {
        String message = refusal("room", "cave", "1", "more");
        assertTrue(message.contains("at most 2 arguments"), message);
        assertFalse(message.contains("Usage :"), message);
        message = refusal("menu", "anything");
        assertTrue(message.contains("takes no argument"), message);
    }

    // No declaration, or a name the command will refuse itself: any words
    @Test
    void withoutDeclaration_AnyWordsAreGiven() {
        assertEquals("anything,12,--", run("free", "anything", "12", "--", "--"));
        assertEquals("x,y", run("unknown", "x", "y"));
    }

    @Test
    void completionFollowsThePlaceOfTheWord() {
        assertEquals(List.of("sanctuary", "cave"), PARSER.complete(new String[]{"room", ""}, context()));
        // An integer proposes nothing
        assertTrue(PARSER.complete(new String[]{"room", "cave", ""}, context()).isEmpty());
        assertTrue(PARSER.complete(new String[]{"room", "cave", "1", ""}, context()).isEmpty());
        assertTrue(PARSER.complete(new String[]{"free", ""}, context()).isEmpty());
    }

    @Test
    void theUsageListsEachArgument() {
        String usage = SceneArgumentsType.Usage(SCENES.find("room"));
        assertTrue(usage.startsWith("Usage of the scene: scene game:room <room> [arrival]"), usage);
        assertTrue(usage.contains("[arrival]"), usage);
        assertTrue(usage.contains("The arrival point"), usage);
        assertEquals("Usage of the scene: scene game:free", SceneArgumentsType.Usage(SCENES.find("free")));
    }
}
