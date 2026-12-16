package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.main.internal.MainAccess;
import io.github.mightycode.mightylib.tweaks.TweakGroup;
import io.github.mightycode.mightylib.tweaks.Tweaks;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.internal.DebugHttpServer;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

// The page of the tweaks served by the HTTP debug server of the engine, and the events it listens to: a value set
// gives tweaks.changed, a group closed gives tweaks.tree
class TweaksWebPageTest {
    private Engine engine;

    @AfterEach
    void stop() {
        if (engine != null)
            engine.shutdown(ListError.NO_ERROR);
    }

    private CommandResult run(String line) {
        try (Engine.Activation ignored = engine.activate()) {
            CommandResult result = engine.commands().execute(line);
            assertTrue(result.isSuccess(), line + ": " + result.getMessage());
            return result;
        }
    }

    @Test
    void pageServedAndItsEventsPublished(@TempDir Path resources, @TempDir Path player) throws Exception {
        engine = new Engine(new EngineConfig().setProjectName("tweaks-web").setMode(EEngineMode.DEBUG)
                .setResourcesFolder(resources.toString())
                .setPlayerDataFolder(player.toString())
                .setLogFile(false)
                .setCommandAccess(ECommandLevel.DEV));
        engine.setUnderTest(false);
        assertEquals(ListError.NO_ERROR, engine.setupHeadless(new HeadlessEngineTest.RecordingSink()));

        JSONObject web = run("web").getData();
        assertTrue(web.getJSONArray("pages").toList().contains("tweaks"), web.toString());
        int port = web.getInt("port");
        String url = web.getString("url");
        String token = url.substring(url.indexOf("token=") + 6);

        HttpClient client = HttpClient.newHttpClient();
        for (String file : new String[]{"", "tweaks.js", "tweaks.css"}) {
            HttpResponse<String> page = client.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port
                    + "/tweaks/" + file)).header(DebugHttpServer.TOKEN_HEADER, token).build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, page.statusCode(), file);
        }

        DebugHttpServer server;
        try (Engine.Activation ignored = engine.activate()) {
            server = MainAccess.engine().webServer(engine);
        }
        try (Socket socket = new Socket(InetAddress.getLoopbackAddress(), port)) {
            socket.setSoTimeout(10_000);
            socket.getOutputStream().write(("GET /api/events?topics=tweaks HTTP/1.1\r\nHost: 127.0.0.1:" + port
                    + "\r\n" + DebugHttpServer.TOKEN_HEADER + ": " + token + "\r\n\r\n")
                    .getBytes(StandardCharsets.US_ASCII));
            BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(),
                    StandardCharsets.UTF_8));
            for (int i = 0; i < 500 && !server.wants("tweaks.changed"); ++i)
                Thread.sleep(10);
            assertTrue(server.wants("tweaks.changed"));

            TweakGroup group;
            try (Engine.Activation ignored = engine.activate()) {
                group = Tweaks.group("web");
                group.floatValue("speed", 1);
            }
            assertTrue(nextEvent(in, "tweaks.tree").has("version"), "group made");

            run("tweak set web.speed 2.5");
            JSONObject changed = nextEvent(in, "tweaks.changed");
            assertEquals("web.speed", changed.getString("id"));
            assertEquals("2.5", changed.getString("value"));
            assertTrue(changed.getBoolean("changed"));

            try (Engine.Activation ignored = engine.activate()) {
                group.close();
            }
            nextEvent(in, "tweaks.tree");
        }
    }

    // The data of the next event of this name, the others skipped
    private static JSONObject nextEvent(BufferedReader in, String name) throws IOException {
        String event = null;
        for (String line = in.readLine(); line != null; line = in.readLine()) {
            if (line.startsWith("event: "))
                event = line.substring(7);
            else if (line.startsWith("data: ") && name.equals(event))
                return new JSONObject(line.substring(6));
        }
        throw new AssertionError("No event " + name);
    }
}
