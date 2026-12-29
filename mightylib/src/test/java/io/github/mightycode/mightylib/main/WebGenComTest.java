package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.internal.DebugHttpServer;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.ConnectException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;

// The command web of an engine without window: the HTTP debug server started on demand, its pages from the stack of
// the sources, its commands run on the main thread of the engine, a port by engine, stopped with the engine, refused in
// release
class WebGenComTest {
    private final List<Engine> started = new ArrayList<>();
    private final List<Engine> stopped = new ArrayList<>();
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    @AfterEach
    void stop() {
        for (Engine engine : started) {
            if (!stopped.contains(engine))
                engine.shutdown(ListError.NO_ERROR);
        }
    }

    private Engine start(Path resources, Path player, EEngineMode mode) {
        Engine engine = new Engine(new EngineConfig().setProjectName("web-test")
                .setMode(mode)
                .setResourcesFolder(resources.toString())
                .setPlayerDataFolder(player.toString())
                .setLogFile(false)
                .setMaxCommandAccess(ECommandLevel.DEV)
                .setCommandAccess(ECommandLevel.DEV));
        engine.setUnderTest(false);
        started.add(engine);
        assertEquals(ListError.NO_ERROR, engine.setupHeadless(new HeadlessEngineTest.RecordingSink()));
        return engine;
    }

    private static CommandResult execute(Engine engine, String line) {
        try (Engine.Activation ignored = engine.activate()) {
            return engine.commands().execute(line);
        }
    }

    private static CommandResult run(Engine engine, String line) {
        CommandResult result = execute(engine, line);
        assertTrue(result.isSuccess(), line + ": " + result.getMessage());
        return result;
    }

    private HttpResponse<String> get(String url) throws IOException, InterruptedException {
        return client.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(10)).GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }

    // The server of this address, told by its token: another one may listen on its port since, and refuses it
    private void assertStopped(String url) throws InterruptedException {
        try {
            assertEquals(403, get(url).statusCode());
        } catch (ConnectException e) {
            // Nobody took the port
        } catch (IOException e) {
            fail("Neither stopped nor of another engine: " + url, e);
        }
    }

    @Test
    void startedOnDemandWithThePagesOfTheSources(@TempDir Path resources, @TempDir Path player) throws Exception {
        Files.createDirectories(resources.resolve("web/game"));
        Files.writeString(resources.resolve("web/game/index.html"), "<html>page of the game</html>",
                StandardCharsets.UTF_8);
        Engine engine = start(resources, player, EEngineMode.DEBUG);
        assertFalse(run(engine, "web pages").getData().getBoolean("running"));

        CommandResult result = run(engine, "web");
        JSONObject data = result.getData();
        String url = data.getString("url");
        int port = data.getInt("port");
        assertTrue(url.startsWith("http://127.0.0.1:" + port + "/?token="), url);
        assertTrue(data.getJSONArray("pages").toList().contains("game"), data.toString());
        assertTrue(result.getMessage().startsWith("HTTP debug server started: " + url), result.getMessage());
        assertTrue(run(engine, "web").getMessage().startsWith("HTTP debug server running"), "started once");

        String token = url.substring(url.indexOf("token=") + 6);
        HttpResponse<String> page = get("http://127.0.0.1:" + port + "/game/?token=" + token);
        assertEquals(200, page.statusCode());
        assertEquals("<html>page of the game</html>", page.body(), "a page of a higher source");

        // A command of a page: run on the main thread of the engine, at its next tick
        CompletableFuture<HttpResponse<String>> answer = client.sendAsync(HttpRequest.newBuilder(
                        URI.create("http://127.0.0.1:" + port + "/api/command"))
                .header(DebugHttpServer.TOKEN_HEADER, token)
                .POST(HttpRequest.BodyPublishers.ofString("engines")).build(), HttpResponse.BodyHandlers.ofString());
        for (int i = 0; i < 1_000 && !answer.isDone(); ++i) {
            try (Engine.Activation ignored = engine.activate()) {
                engine.commands().processPendingCommands();
            }
            Thread.sleep(5);
        }
        JSONObject json = new JSONObject(answer.get().body());
        assertTrue(json.getBoolean("success"), json.toString());

        assertEquals("HTTP debug server stopped", run(engine, "web stop").getMessage());
        assertStopped(url);
        assertEquals("The HTTP debug server is not running", run(engine, "web stop").getMessage());
    }

    @Test
    void stoppedWithTheEngine(@TempDir Path resources, @TempDir Path player) throws Exception {
        Engine engine = start(resources, player, EEngineMode.DEBUG);
        String url = run(engine, "web").getData().getString("url");
        stopped.add(engine);
        engine.shutdown(ListError.NO_ERROR);
        assertStopped(url);

        // The next engine takes the port left, as one of another JVM of the tests may at any time
        run(start(resources, player, EEngineMode.DEBUG), "web");
        assertStopped(url);
    }

    @Test
    void aPortByEngine(@TempDir Path resources, @TempDir Path playerA, @TempDir Path playerB) {
        Engine first = start(resources, playerA, EEngineMode.DEBUG);
        Engine second = start(resources, playerB, EEngineMode.DEBUG);
        int firstPort = run(first, "web").getData().getInt("port");
        int secondPort = run(second, "web").getData().getInt("port");
        assertNotEquals(firstPort, secondPort);
        assertEquals(firstPort, describedPort(first));
        assertEquals(secondPort, describedPort(second));
    }

    private static int describedPort(Engine engine) {
        return engine.describe().getInt("webPort");
    }

    @Test
    void refusedInRelease(@TempDir Path resources, @TempDir Path player) {
        Engine engine = start(resources, player, EEngineMode.RELEASE);
        CommandResult result = execute(engine, "web");
        assertFalse(result.isSuccess());
        assertEquals("The HTTP debug server only runs in debug mode", result.getMessage());
    }
}
