package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.main.ManualExecutor;
import io.github.mightycode.mightylib.main.PlayerDataTestAccess;
import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.options.Option;
import io.github.mightycode.mightylib.options.OptionDeclaration;
import io.github.mightycode.mightylib.options.internal.OptionsAccess;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.utils.enginecommand.CommandOwner;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.Commands;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.ICommandSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The command option (USER) on the options of a game and of a mod
@ExtendWith(BareEngineExtension.class)
class OptionGenComTest {
    private static final Option<Float> VOLUME = Option.range("game:volume", 1f, 0f, 1f, 0.05f).label("Volume")
            .description("Of everything");
    private static final Option<String> LANGUAGE = Option.choice("game:language", "en", List.of("en", "fr"));
    private static final Option<Boolean> OTHER_VOLUME = Option.toggle("mod:volume", true);

    @TempDir
    Path folder;

    private EngineOptions options;
    private Commands commands;

    @BeforeEach
    void setUp() {
        MainThreadTestAccess.setCurrentAsMain();
        options = OptionsAccess.options().create(Engine.current(), List.of(
                new OptionDeclaration<>(VOLUME, null, "game"), new OptionDeclaration<>(LANGUAGE, null, "game"),
                new OptionDeclaration<>(OTHER_VOLUME, null, "mod")),
                PlayerDataTestAccess.withExecutor(folder, new ManualExecutor()), true);
        commands = new Commands(ECommandLevel.DEV, ECommandLevel.DEV);
        commands.register(new OptionGenCom(() -> options), CommandOwner.Plugin(Identifier.ENGINE_NAMESPACE));
    }

    private CommandResult ok(String line) {
        CommandResult result = commands.execute(line, ICommandSource.Named("player", ECommandLevel.USER));
        assertTrue(result.isSuccess(), result.getMessage());
        return result;
    }

    private String refused(String line) {
        CommandResult result = commands.execute(line);
        assertFalse(result.isSuccess(), result.getMessage());
        return result.getMessage();
    }

    @Test
    void listsTheOptions() {
        CommandResult all = ok("option list");
        assertEquals(3, all.getData().getInt("count"));
        assertEquals("game:volume", all.getData().getJSONArray("options").getJSONObject(0).getString("id"));
        assertEquals(1, ok("option list mod").getData().getInt("count"));
        assertEquals(0, ok("option list nobody").getData().getInt("count"));
    }

    @Test
    void readsAnOptionByItsNameAlone() {
        CommandResult result = ok("option get language");
        assertEquals("en", result.getData().getString("value"));
        assertEquals("en, fr", result.getData().getString("allowed"));
        assertTrue(result.getData().getBoolean("isDefault"));
        assertTrue(ok("option get game:volume").getMessage().contains("Of everything"));
        assertTrue(refused("option get volume").contains("mod:volume"), "both identifiers proposed");
        assertTrue(refused("option get nothing").contains("option list"));
    }

    @Test
    void changesAnOptionAndGivesItBackItsDefault() {
        CommandResult result = ok("option set game:volume 0.35");
        assertEquals(0.35f, options.get(VOLUME));
        assertEquals("game:volume = 0.35", result.getMessage());
        assertFalse(result.getData().getBoolean("isDefault"));
        ok("option set mod:volume off");
        ok("option set language fr");
        assertEquals("fr", options.get(LANGUAGE));

        assertTrue(refused("option set game:volume 3").contains("0.0 to 1.0"));
        assertTrue(refused("option set game:volume loud").contains("0.0 to 1.0"));
        assertTrue(refused("option set language de").contains("en, fr"));
        assertEquals(0.35f, options.get(VOLUME));

        ok("option reset game:volume");
        assertEquals(1f, options.get(VOLUME));
        assertFalse(options.get(OTHER_VOLUME));
        refused("option reset");
        refused("option reset language --all");
        assertEquals("fr", options.get(LANGUAGE));
        ok("option reset --all");
        assertTrue(options.get(OTHER_VOLUME));
        assertEquals("en", options.get(LANGUAGE));
    }

    @Test
    void confirmsAndUndoesTheChangesThatWait() {
        Option<Integer> rate = Option.integer("game:rate", 60, 1, 500).toConfirm();
        options = OptionsAccess.options().create(Engine.current(), List.of(new OptionDeclaration<>(rate, null, "game"),
                new OptionDeclaration<>(VOLUME, null, "game")),
                PlayerDataTestAccess.withExecutor(folder, new ManualExecutor()), true);
        OptionsAccess.options().applyEffects(options);
        refused("option confirm");
        refused("option revert");

        CommandResult changed = ok("option set rate 144");
        assertEquals("game:rate = 144 (to confirm, 15 s left)", changed.getMessage());
        assertTrue(changed.getData().getBoolean("needsConfirmation"));
        assertTrue(changed.getData().getBoolean("unconfirmed"));
        ok("option set volume 0.5");
        assertFalse(ok("option get volume").getData().getBoolean("unconfirmed"));

        CommandResult undone = ok("option revert");
        assertEquals(1, undone.getData().getInt("count"));
        assertTrue(undone.getMessage().contains("game:rate = 60 (default)"));
        assertEquals(60, options.get(rate));
        assertEquals(0.5f, options.get(VOLUME));

        ok("option set rate 144");
        ok("option confirm");
        assertEquals(144, options.get(rate));
        assertEquals(List.of(), options.unconfirmed());
        assertEquals("game:rate = 144", ok("option get rate").getMessage().lines().findFirst().orElse(""));
    }

    // What a tool that shows the options needs: the text of the player, the condition, what a screen hides
    @Test
    void theDataSayHowAnOptionIsShown() {
        Option<Integer> rate = Option.integer("game:rate", 60, 1, 500).valueText(value -> value + " Hz")
                .enabledWhen(values -> values.get(VOLUME) > 0.5f).hidden();
        options = OptionsAccess.options().create(Engine.current(), List.of(new OptionDeclaration<>(rate, null, "game"),
                new OptionDeclaration<>(VOLUME, null, "game")),
                PlayerDataTestAccess.withExecutor(folder, new ManualExecutor()), true);
        CommandResult shown = ok("option get rate");
        assertEquals("60 Hz", shown.getData().getString("text"));
        assertTrue(shown.getData().getBoolean("enabled"));
        assertTrue(shown.getData().getBoolean("hidden"));
        ok("option set volume 0.5");
        assertFalse(ok("option get rate").getData().getBoolean("enabled"));
        assertFalse(ok("option get volume").getData().getBoolean("hidden"));
    }

    // Any text is read for a list that depends on the machine: the absent ones are refused before the change
    @Test
    void refusesAChoiceTheMachineDoesNotHave() {
        Option<String> screen = Option.choice("game:screen", "auto", values -> List.of("one", "two"));
        options = OptionsAccess.options().create(Engine.current(), List.of(new OptionDeclaration<>(screen, null, "game")),
                PlayerDataTestAccess.withExecutor(folder, new ManualExecutor()), true);
        ok("option set screen two");
        assertTrue(refused("option set screen three").contains("one, two"));
        assertEquals("two", options.get(screen));
        ok("option set screen auto");
        assertTrue(options.isDefault(screen));
    }

    @Test
    void completesTheNamesAndTheValues() {
        assertTrue(commands.complete("option ").getCandidates().containsAll(List.of("list", "get", "set", "reset")));
        assertEquals(List.of("game", "mod"), commands.complete("option list ").getCandidates());
        assertEquals(List.of("game:volume", "language", "mod:volume"),
                commands.complete("option set ").getCandidates());
        assertEquals(List.of("en", "fr"), commands.complete("option set language ").getCandidates());
        assertEquals(List.of("off", "on"), commands.complete("option set mod:volume o").getCandidates());
        assertEquals(List.of(), commands.complete("option set unknown ").getCandidates());
    }
}
