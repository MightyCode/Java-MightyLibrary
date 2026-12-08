package io.github.mightycode.mightylib.tweaks;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.main.PlayerData;
import io.github.mightycode.mightylib.main.PlayerDataTestAccess;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import org.joml.Vector2f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

// The file of the changes tweaks.txt: written at each change, read at the start, values applied at once or at their
// declaration, lines refused kept. The files opened are closed after each test: a file left open would give its
// values to the globals declared by the other tests
@ExtendWith(BareEngineExtension.class)
class TweakFileTest {
    enum EMode { WALK, RUN, FLY }

    @TempDir
    Path folder;

    private final List<TweakFile> opened = new ArrayList<>();
    private final List<LogEntry> logs = new CopyOnWriteArrayList<>();
    private final ILogListener listener = logs::add;

    @BeforeEach
    void setUp() {
        MainThreadTestAccess.setCurrentAsMain();
        Engine.current().log().addListener(listener);
    }

    @AfterEach
    void tearDown() {
        for (TweakFile file : opened)
            file.close();
        Engine.current().log().removeListener(listener);
    }

    // Written at once: the writes of the player data run on the calling thread
    private PlayerData playerData() {
        return PlayerDataTestAccess.withExecutor(folder, Runnable::run);
    }

    private TweakFile open() {
        TweakFile file = TweakFile.Open(Engine.current(), playerData());
        opened.add(file);
        return file;
    }

    private String fileContent() throws IOException {
        return Files.readString(folder.resolve(TweakFile.PATH), StandardCharsets.UTF_8);
    }

    private void writeFile(String... lines) throws IOException {
        Files.writeString(folder.resolve(TweakFile.PATH), String.join("\n", lines) + "\n", StandardCharsets.UTF_8);
    }

    private List<String> messages(ELogLevel level) {
        return logs.stream().filter(entry -> entry.level() == level && entry.category().equals("tweaks"))
                .map(LogEntry::message).collect(Collectors.toList());
    }

    // The values in a new engine that opens the same folder, as a new run would
    private Throwable inNextRun(Runnable read) throws InterruptedException {
        return MainThreadTestAccess.onOtherEngine(() -> {
            TweakFile file = TweakFile.Open(Engine.current(), playerData());
            try {
                read.run();
            } finally {
                file.close();
            }
        });
    }

    @Test
    void eachTypeWrittenThenReadBack() throws IOException, InterruptedException {
        BoolTweak flag = Tweaks.boolValue("test:file.trip.flag", false);
        IntTweak count = Tweaks.intValue("test:file.trip.count", 3);
        FloatTweak speed = Tweaks.floatValue("test:file.trip.speed", 15f); int line = new Throwable().getStackTrace()[0].getLineNumber();
        EnumTweak<EMode> mode = Tweaks.enumValue("test:file.trip.mode", EMode.WALK);
        Vector2Tweak offset = Tweaks.vector2Value("test:file.trip.offset", 0f, 0f);
        ColorTweak tint = Tweaks.colorValue("test:file.trip.tint", 1f, 1f, 1f, 1f);
        StringTweak title = Tweaks.stringValue("test:file.trip.title", "Hello");

        open();
        assertFalse(Files.exists(folder.resolve(TweakFile.PATH)), "no change, no file");
        flag.set(true);
        count.set(7);
        speed.set(13.5f);
        mode.set(EMode.FLY);
        offset.set(1.5f, -2f);
        tint.set(0.5f, 0.25f, 0f, 1f);
        title.set("two \"words\" # here");

        String content = fileContent();
        assertTrue(content.contains("test:file.trip.speed = 13.5   # default 15 · TweakFileTest.java:" + line
                + " (" + TweakFileTest.class.getName() + ")\n"), content);
        assertTrue(content.contains("test:file.trip.title = \"two \\\"words\\\" # here\"   # default \"Hello\""), content);
        assertTrue(content.startsWith("# "), "a header explains the file");

        Object[] seen = new Object[7];
        assertNull(inNextRun(() -> {
            seen[0] = flag.get();
            seen[1] = count.get();
            seen[2] = speed.get();
            seen[3] = mode.get();
            seen[4] = offset.get(new Vector2f());
            seen[5] = tint.text();
            seen[6] = title.get();
        }));
        assertArrayEquals(new Object[]{true, 7, 13.5f, EMode.FLY, new Vector2f(1.5f, -2f), "0.5 0.25 0 1",
                "two \"words\" # here"}, seen);
    }

    @Test
    void valueBackToTheDefaultLeavesTheFile() throws IOException {
        FloatTweak speed = Tweaks.floatValue("test:file.back.speed", 15f);
        IntTweak count = Tweaks.intValue("test:file.back.count", 1);
        open();
        speed.set(20f);
        count.set(2);
        speed.reset();
        assertFalse(fileContent().contains("test:file.back.speed"));
        count.set(1);
        assertFalse(Files.exists(folder.resolve(TweakFile.PATH)), "no value left: no file");
    }

    @Test
    void entryEqualToTheDefaultIsRemovedAtTheStart() throws IOException {
        FloatTweak speed = Tweaks.floatValue("test:file.reported.speed", 13.5f);
        IntTweak count = Tweaks.intValue("test:file.reported.count", 1);
        writeFile("test:file.reported.speed = 13.5   # default 15 · Player.java:42 (Player)",
                "test:file.reported.count = 4   # default 1");
        open();
        assertEquals(13.5f, speed.get());
        assertEquals(4, count.get());
        assertFalse(fileContent().contains("test:file.reported.speed"), "reported in the code: its line goes");
        assertTrue(fileContent().contains("test:file.reported.count = 4"));
        assertTrue(messages(ELogLevel.INFO).stream().anyMatch(message -> message.contains("is the default")));
        assertTrue(messages(ELogLevel.INFO).contains("tweaks.txt: applied test:file.reported.count = 4"),
                messages(ELogLevel.INFO).toString());
    }

    @Test
    void listenersCalledForTheValuesAppliedAtTheStart() throws IOException {
        FloatTweak speed = Tweaks.floatValue("test:file.listen.speed", 15f);
        float[] seen = new float[1];
        speed.onChange(() -> seen[0] = speed.get());
        writeFile("test:file.listen.speed = 20");
        open();
        assertEquals(20f, seen[0]);
    }

    @Test
    void globalDeclaredLaterTakesItsValue() throws IOException {
        writeFile("test:file.later.speed = 22");
        open();
        assertTrue(messages(ELogLevel.INFO).get(0).contains("waiting for their declaration: test:file.later.speed"),
                messages(ELogLevel.INFO).toString());

        FloatTweak speed = Tweaks.floatValue("test:file.later.speed", 15f);
        assertEquals(22f, speed.get());
        assertTrue(messages(ELogLevel.INFO).contains("tweaks.txt: applied test:file.later.speed = 22"));
    }

    @Test
    void unknownOrRefusedEntriesWarnedAndKept() throws IOException {
        IntTweak count = Tweaks.intValue("test:file.refused.count", 1);
        writeFile("not a line", "test:file.refused.count = abc", "test:file.refused.never = 3");
        TweakFile file = open();
        assertEquals(1, count.get());
        List<String> warnings = messages(ELogLevel.WARNING);
        assertEquals(2, warnings.size(), warnings.toString());
        assertTrue(warnings.get(0).startsWith("tweaks.txt line 1 ignored"), warnings.get(0));
        assertTrue(warnings.get(1).contains("test:file.refused.count is refused"), warnings.get(1));

        count.set(5);
        String content = fileContent();
        assertTrue(content.contains("not a line\n"), content);
        assertTrue(content.contains("test:file.refused.never = 3\n"), content);
        assertTrue(content.contains("test:file.refused.count = 5"), content);

        opened.remove(file);
        file.close();
        // A value not declared during the run (a scene not visited) is no problem: an INFO, the line kept
        assertEquals(2, messages(ELogLevel.WARNING).size(), messages(ELogLevel.WARNING).toString());
        assertTrue(messages(ELogLevel.INFO).stream()
                        .anyMatch(message -> message.contains("test:file.refused.never was not declared")),
                messages(ELogLevel.INFO).toString());
    }

    @Test
    void valueOutOfTheBoundsGivenAfterTheDeclarationIsRefused() throws IOException {
        writeFile("test:file.bounds.speed = 100", "test:file.bounds.count = 5", "level2.size = -3");
        open();
        // The file applies its value at the declaration, before the bounds of the chain are known
        FloatTweak speed = Tweaks.floatValue("test:file.bounds.speed", 15f).range(0f, 60f);
        IntTweak count = Tweaks.intValue("test:file.bounds.count", 1).range(0, 10);
        IntTweak size = Tweaks.group("level2").intValue("size", 4).range(1, 8);

        assertEquals(15f, speed.get());
        assertEquals("15", speed.text(), "the value shown is the one read");
        assertFalse(speed.isChanged());
        assertEquals(5, count.get(), "a value inside the bounds stays");
        assertEquals(4, size.get());
        assertFalse(size.isChanged());

        List<String> warnings = messages(ELogLevel.WARNING);
        assertEquals(2, warnings.size(), warnings.toString());
        assertTrue(warnings.get(0).contains("test:file.bounds.speed is refused"), warnings.get(0));
        assertTrue(warnings.get(1).contains("level2.size is refused"), warnings.get(1));

        count.set(6);
        String content = fileContent();
        assertTrue(content.contains("test:file.bounds.speed = 100"), "a value refused stays in the file: " + content);
        assertTrue(content.contains("level2.size = -3"), content);
    }

    @Test
    void instanceValueAppliedWhenItsGroupIsCreated() throws IOException {
        writeFile("level.gravity = 30");
        open();
        TweakGroup level = Tweaks.group("level");
        FloatTweak gravity = level.floatValue("gravity", 60f);
        assertEquals(30f, gravity.get());

        gravity.set(40f);
        assertTrue(fileContent().contains("level.gravity = 40   # default 60"));
        level.close();

        FloatTweak again = Tweaks.group("level").floatValue("gravity", 60f);
        assertEquals(40f, again.get(), "the next object of the same name takes the value kept");

        again.setDefault(40f);
        assertFalse(Files.exists(folder.resolve(TweakFile.PATH)), "the game gives the value tweaked: its line goes");

        FloatTweak other = Tweaks.group("other").floatValue("gravity", 60f);
        assertEquals(60f, other.get());
    }
}
