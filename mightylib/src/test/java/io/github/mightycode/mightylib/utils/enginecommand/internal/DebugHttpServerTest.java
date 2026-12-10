package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;
import io.github.mightycode.mightylib.utils.enginecommand.CommandOwner;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.Commands;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.*;

// The HTTP debug server alone: security (token, Host, Origin, paths), commands run as by the TCP server, pages, events
// pushed to the streams without blocking the publisher. The commands run on a thread of the test that plays the main
// thread
class DebugHttpServerTest {
    private final Map<String, String> files = new HashMap<>();
    private Commands commands;
    private DebugHttpServer server;
    private Thread pump;
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    // A command of the test: its words back
    private static final class EchoCommand extends BaseCommand {
        EchoCommand() {
            super(Identifier.parse("test:echo"), ECommandLevel.DEV, "Gives back its words");
        }

        @Override
        protected void syntax(CommandNode root) {
            root.executes("Nothing", context -> CommandResult.ok("echo", new JSONObject().put("answer", 42)));
        }
    }

    @BeforeEach
    void setUp() {
        commands = new Commands(ECommandLevel.DEV, ECommandLevel.DEV);
        commands.register(new EchoCommand(), CommandOwner.Plugin("test"));
        files.put("web/tweaks/index.html", "<html>tweaks</html>");
        files.put("web/tweaks/tweaks.js", "let a = 1;");
        files.put("web/game/index.html", "<html>game</html>");
        server = new DebugHttpServer(commands, null, new DebugHttpServer.IPages() {
            @Override
            public byte[] read(String path) {
                String content = files.get(path);
                return content == null ? null : content.getBytes(StandardCharsets.UTF_8);
            }

            @Override
            public List<String> names() {
                return List.of("game", "tweaks");
            }
        }, freePort());
        assertTrue(server.start());
        pump = new Thread(() -> {
            while (!Thread.currentThread().isInterrupted()) {
                commands.processPendingCommands();
                try {
                    Thread.sleep(2);
                } catch (InterruptedException e) {
                    return;
                }
            }
        }, "DebugHttpServerTest-main");
        pump.setDaemon(true);
        pump.start();
    }

    @AfterEach
    void tearDown() throws InterruptedException {
        server.stop();
        pump.interrupt();
        pump.join();
    }

    private static int freePort() {
        try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            return socket.getLocalPort();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private String base() {
        return "http://127.0.0.1:" + server.port();
    }

    private HttpResponse<String> get(String path, String... headers) throws IOException, InterruptedException {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(base() + path)).timeout(Duration.ofSeconds(10));
        for (int i = 0; i < headers.length; i += 2)
            request.header(headers[i], headers[i + 1]);
        return client.send(request.GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> post(String line, String... headers) throws IOException, InterruptedException {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(base() + "/api/command"))
                .timeout(Duration.ofSeconds(10));
        for (int i = 0; i < headers.length; i += 2)
            request.header(headers[i], headers[i + 1]);
        return client.send(request.POST(HttpRequest.BodyPublishers.ofString(line)).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    // The status of a request written as given (Host and path exactly), with the token header
    private int raw(String path, String host) throws IOException {
        try (Socket socket = new Socket(InetAddress.getLoopbackAddress(), server.port())) {
            socket.setSoTimeout(5_000);
            OutputStream out = socket.getOutputStream();
            out.write(("GET " + path + " HTTP/1.1\r\nHost: " + host + "\r\n" + DebugHttpServer.TOKEN_HEADER + ": "
                    + server.token() + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            out.flush();
            String status = new BufferedReader(new InputStreamReader(socket.getInputStream(),
                    StandardCharsets.US_ASCII)).readLine();
            return Integer.parseInt(status.split(" ")[1]);
        }
    }

    @Test
    void urlWithItsToken() {
        assertEquals(32, server.token().length(), "128 bits in hexadecimal");
        assertEquals(base() + "/?token=" + server.token(), server.url());
    }

    @Test
    void withoutTokenRefused() throws IOException, InterruptedException {
        HttpResponse<String> page = get("/tweaks/");
        assertEquals(403, page.statusCode());
        assertEquals("", page.body(), "no detail");
        assertEquals(403, get("/tweaks/?token=wrong").statusCode());
        assertEquals(403, post("test:echo").statusCode());
        assertEquals(403, get("/api/events").statusCode());
    }

    @Test
    void pageWithTheTokenGivesItsCookie() throws IOException, InterruptedException {
        HttpResponse<String> page = get("/tweaks/?token=" + server.token());
        assertEquals(200, page.statusCode());
        assertEquals("<html>tweaks</html>", page.body());
        assertTrue(page.headers().firstValue("Content-Type").orElse("").startsWith("text/html"));
        String cookie = page.headers().firstValue("Set-Cookie").orElse("");
        assertEquals("mighty_token_" + server.port(), server.cookieName(), "a name by port");
        assertTrue(cookie.startsWith(server.cookieName() + "=" + server.token()), cookie);
        assertTrue(cookie.contains("HttpOnly") && cookie.contains("SameSite=Strict"), cookie);
        assertFalse(page.headers().firstValue("Access-Control-Allow-Origin").isPresent(), "no CORS");

        HttpResponse<String> script = get("/tweaks/tweaks.js", "Cookie", "other=1; " + server.cookieName() + "="
                + server.token());
        assertEquals(200, script.statusCode());
        assertTrue(script.headers().firstValue("Content-Type").orElse("").startsWith("text/javascript"));
        assertEquals(404, get("/tweaks/none.js", DebugHttpServer.TOKEN_HEADER, server.token()).statusCode());

        HttpResponse<String> index = get("/?token=" + server.token());
        assertTrue(index.body().contains("href=\"/game/\"") && index.body().contains("href=\"/tweaks/\""),
                index.body());
        HttpResponse<String> withoutSlash = get("/game?token=" + server.token());
        assertEquals(301, withoutSlash.statusCode(), "a page without its slash: its relative links need it");
        assertEquals("/game/?token=" + server.token(), withoutSlash.headers().firstValue("Location").orElse(""));
        assertEquals("/game/", get("/game", DebugHttpServer.TOKEN_HEADER, server.token()).headers()
                .firstValue("Location").orElse(""));
    }

    // Two engines on two ports of 127.0.0.1: the browser sends both cookies to each, each server reads its own
    @Test
    void cookieOfAnotherPortRefused() throws IOException, InterruptedException {
        int other = server.port() + 1;
        assertEquals(403, get("/tweaks/", "Cookie", DebugHttpServer.TOKEN_COOKIE_PREFIX + other + "="
                + server.token()).statusCode(), "the token under the name of another port");
        assertEquals(200, get("/tweaks/", "Cookie", DebugHttpServer.TOKEN_COOKIE_PREFIX + other + "=wrong; "
                + server.cookieName() + "=" + server.token()).statusCode(), "its own among those of the others");
    }

    @Test
    void wrongHostRefused() throws IOException {
        assertEquals(200, raw("/tweaks/", "127.0.0.1:" + server.port()));
        assertEquals(200, raw("/tweaks/", "localhost:" + server.port()));
        assertEquals(403, raw("/tweaks/", "evil.example:" + server.port()), "DNS rebinding");
        assertEquals(403, raw("/tweaks/", "127.0.0.1:1"));
    }

    @Test
    void pathOutOfThePagesRefused() throws IOException {
        assertEquals(403, raw("/tweaks/../../secret.txt", "127.0.0.1:" + server.port()));
        assertEquals(403, raw("/tweaks/./index.html", "127.0.0.1:" + server.port()));
        assertEquals(403, raw("/tweaks//index.html", "127.0.0.1:" + server.port()));
        assertEquals(403, raw("/tweaks/..%2F..%2Fsecret", "127.0.0.1:" + server.port()));
        assertFalse(DebugHttpServer.isSafe("a/../b"));
        assertFalse(DebugHttpServer.isSafe("a\\b"));
        assertFalse(DebugHttpServer.isSafe("c:/b"));
        assertTrue(DebugHttpServer.isSafe("tweaks/tweaks.js"));
    }

    @Test
    void commandRunAndAnsweredAsByTheTcpServer() throws IOException, InterruptedException {
        HttpResponse<String> answer = post("test:echo", DebugHttpServer.TOKEN_HEADER, server.token());
        assertEquals(200, answer.statusCode());
        JSONObject json = new JSONObject(answer.body());
        assertTrue(json.getBoolean("success"));
        assertEquals("echo", json.getString("message"));
        assertEquals(42, json.getJSONObject("data").getInt("answer"));
        assertEquals(json.toString(), commands.execute("test:echo").toJson().toString(), "the JSON of the TCP server");

        assertFalse(new JSONObject(post("nocommand", DebugHttpServer.TOKEN_HEADER, server.token()).body())
                .getBoolean("success"));
        assertEquals(403, get("/api/command", DebugHttpServer.TOKEN_HEADER, server.token()).statusCode(),
                "POST only");
    }

    @Test
    void foreignOriginOfAPostRefused() throws IOException, InterruptedException {
        assertEquals(403, post("test:echo", DebugHttpServer.TOKEN_HEADER, server.token(),
                "Origin", "http://evil.example").statusCode());
        assertEquals(200, post("test:echo", DebugHttpServer.TOKEN_HEADER, server.token(),
                "Origin", "http://127.0.0.1:" + server.port()).statusCode());
        assertEquals(200, post("test:echo", DebugHttpServer.TOKEN_HEADER, server.token(),
                "Origin", "http://localhost:" + server.port()).statusCode());
    }

    @Test
    void eventsPushedToTheStreamsOfTheirTopic() throws Exception {
        try (Socket socket = openStream("tweaks")) {
            BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(),
                    StandardCharsets.UTF_8));
            Map<String, String> headers = readHeaders(in);
            assertTrue(headers.get("content-type").startsWith("text/event-stream"), headers.toString());
            awaitStreams(1);
            assertTrue(server.wants("tweaks.changed"));
            assertFalse(server.wants("log"));

            server.publish("log", new JSONObject().put("text", "not asked"));
            server.publish("tweaks.changed", new JSONObject().put("id", "world.gravity"));
            String event = nextEvent(in);
            assertEquals("event: tweaks.changed\ndata: {\"id\":\"world.gravity\"}", event);
        }
        awaitStreams(0);
        assertFalse(server.hasStreams());
    }

    @Test
    void slowStreamNeverBlocksThePublisher() throws Exception {
        try (Socket ignored = openStream(null)) {
            awaitStreams(1);
            // The client reads nothing: its queue fills, the events beyond it are lost
            String big = "x".repeat(1_000);
            long start = System.nanoTime();
            for (int i = 0; i < 20_000; ++i)
                server.publish("tweaks.changed", new JSONObject().put("text", big));
            long millis = (System.nanoTime() - start) / 1_000_000;
            assertTrue(millis < 5_000, "20000 events published in " + millis + " ms");
        }
    }

    @Test
    void portTakenGivesTheNext() throws IOException {
        try (ServerSocket taken = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            DebugHttpServer other = new DebugHttpServer(commands, null, server.pages(), taken.getLocalPort());
            try {
                assertTrue(other.start());
                assertTrue(other.port() > taken.getLocalPort());
            } finally {
                other.stop();
            }
        }
    }

    private Socket openStream(String topics) throws IOException {
        Socket socket = new Socket(InetAddress.getLoopbackAddress(), server.port());
        socket.setSoTimeout(5_000);
        String query = topics == null ? "" : "?topics=" + topics;
        socket.getOutputStream().write(("GET /api/events" + query + " HTTP/1.1\r\nHost: 127.0.0.1:" + server.port()
                + "\r\n" + DebugHttpServer.TOKEN_HEADER + ": " + server.token() + "\r\n\r\n")
                .getBytes(StandardCharsets.US_ASCII));
        socket.getOutputStream().flush();
        return socket;
    }

    // Published by awaitStreams: a stream whose client went away ends at its next write
    private static final String PING = "tweaks.ping";

    private static Map<String, String> readHeaders(BufferedReader in) throws IOException {
        Map<String, String> headers = new TreeMap<>();
        String status = in.readLine();
        assertTrue(status.contains(" 200"), status);
        for (String line = in.readLine(); line != null && !line.isEmpty(); line = in.readLine()) {
            int colon = line.indexOf(':');
            headers.put(line.substring(0, colon).trim().toLowerCase(Locale.ROOT),
                    line.substring(colon + 1).trim());
        }
        return headers;
    }

    // The next event of a chunked stream: its lines "event:" and "data:", comments and chunk sizes skipped, and the
    // pings of awaitStreams (one may reach the stream opened while it waits)
    private static String nextEvent(BufferedReader in) throws IOException {
        StringBuilder event = new StringBuilder();
        for (String line = in.readLine(); line != null; line = in.readLine()) {
            if (line.startsWith("event:") || line.startsWith("data:")) {
                if (event.length() > 0)
                    event.append('\n');
                event.append(line);
                if (line.startsWith("data:")) {
                    if (!event.toString().startsWith("event: " + PING))
                        return event.toString();
                    event.setLength(0);
                }
            }
        }
        return event.toString();
    }

    // A stream whose client went away ends at its next write: events are published while waiting
    private void awaitStreams(int count) throws InterruptedException {
        for (int i = 0; i < 500 && server.streamCount() != count; ++i) {
            server.publish(PING, new JSONObject());
            Thread.sleep(10);
        }
        assertEquals(count, server.streamCount());
    }
}
