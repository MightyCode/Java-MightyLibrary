package io.github.mightycode.mightylib.integrations.links;

import io.github.mightycode.mightylib.main.ColorServiceEngineTest;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

// The addresses that reach the opener, those refused, and what the log keeps of them (the browser itself: by hand)
class LinkServiceTest {
    private final List<String> opened = new ArrayList<>();
    private final List<LogEntry> log = new ArrayList<>();

    private void withLinks(Path resources, ILinkOpener opener, Consumer<LinkService> test) {
        ColorServiceEngineTest.WithHeadlessEngine(resources, engine -> {
            ILogListener listener = log::add;
            engine.log().addListener(listener);
            try {
                test.accept(new LinkService(engine, opener));
            } finally {
                engine.log().removeListener(listener);
            }
        });
    }

    private List<String> warnings() {
        List<String> messages = new ArrayList<>();
        for (LogEntry entry : log) {
            if (entry.level() == ELogLevel.WARNING)
                messages.add(entry.message());
        }
        return messages;
    }

    @Test
    void aWebAddressReachesTheOpenerAsGiven(@TempDir Path resources) {
        withLinks(resources, opened::add, links -> {
            assertTrue(links.open("https://example.org/a%20page?player=12#top"));
            assertTrue(links.open("HTTP://127.0.0.1:8080"));
            assertTrue(links.open("https://my_page.example.org/\u00e9t\u00e9"));
        });
        assertEquals(List.of("https://example.org/a%20page?player=12#top", "HTTP://127.0.0.1:8080",
                "https://my_page.example.org/\u00e9t\u00e9"), opened);
        assertEquals(List.of(), warnings());
    }

    // Given to the system, any of them could start a program or open a file of the player
    @Test
    void theRestIsRefused(@TempDir Path resources) {
        String[] refused = {null, "", "example.org", "www.example.org/page", "https:", "https://", "https:page",
                "https:///page", "file:///C:/Windows/System32/calc.exe", "C:\\Windows\\System32\\calc.exe",
                "/usr/bin/true", "calc.exe", "javascript:alert(1)", "steam://run/1", "mailto:me@example.org",
                " https://example.org", "https://example.org/a page", "https://example.org/\" --flag",
                "https://example.org/\n", "--help"};
        withLinks(resources, opened::add, links -> {
            for (String address : refused)
                assertFalse(links.open(address), address);
        });
        assertEquals(List.of(), opened);
        assertEquals(refused.length, warnings().size(), warnings()::toString);
    }

    @Test
    void aFailureIsToldWithItsReason(@TempDir Path resources) {
        withLinks(resources, address -> {
            throw new IOException("no browser here");
        }, links -> assertFalse(links.open("https://example.org/page")));
        assertEquals(1, warnings().size());
        assertTrue(warnings().get(0).contains("https://example.org/page"), warnings()::toString);
        assertTrue(warnings().get(0).contains("no browser here"), warnings()::toString);
    }

    @Test
    void theLogKeepsNoQuery(@TempDir Path resources) {
        withLinks(resources, opened::add, links -> {
            links.open("https://example.org/report?player=secret");
            links.open("https://example.org/report#secret");
            links.open("ftp://example.org/report?player=secret");
        });
        assertEquals(2, opened.size());
        for (LogEntry entry : log)
            assertFalse(entry.message().contains("secret"), entry.message());
    }

    @Test
    void anotherThreadIsRefused(@TempDir Path resources) {
        withLinks(resources, opened::add, links -> {
            CompletableFuture<Boolean> other = CompletableFuture.supplyAsync(() -> links.open("https://example.org"));
            assertInstanceOf(IllegalStateException.class,
                    assertThrows(CompletionException.class, other::join).getCause());
        });
        assertEquals(List.of(), opened);
    }

    @Test
    void theEngineHasOne(@TempDir Path resources) {
        ColorServiceEngineTest.WithHeadlessEngine(resources,
                engine -> assertInstanceOf(LinkService.class, engine.links()));
    }
}
