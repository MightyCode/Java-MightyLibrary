package io.github.mightycode.mightylib.utils.enginecommand.internal;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.github.mightycode.mightylib.console.internal.ConsoleLog;
import io.github.mightycode.mightylib.resources.source.ResourceSources;
import io.github.mightycode.mightylib.resources.source.SourceEntry;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.Commands;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.ICommandSource;
import io.github.mightycode.mightylib.utils.internal.EngineThreads;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.BindException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * The HTTP debug server of an engine, started on demand by the command web (debug mode only): pages for a browser of
 * the same computer, served from the stack of the resource sources ({@code web/<page>/}: the engine gives
 * {@code web/tweaks/}, a game or a mod adds a page by putting {@code web/<name>/index.html} in its resources), the
 * commands of the engine ({@code POST /api/command}: a line, the JSON answer of the TCP debug server) and events pushed
 * by Server-Sent Events ({@code GET /api/events?topics=log,tweaks}).
 * Security: it listens on 127.0.0.1 only; every request carries the token of the start (128 random bits): the
 * parameter token of the URL of a page (then a cookie HttpOnly, SameSite=Strict, named after the port: a browser
 * shares its cookies between the ports of a host, two engines keep their own) or the header X-Mighty-Token; the
 * header Host is 127.0.0.1 or localhost with the port (against the DNS rebinding); the Origin of a POST, when given, is
 * the server's own; no CORS header. A refusal is a 403 without detail.
 * Threads: the requests and the event streams run on daemon threads bound to the engine, never on the workers; each
 * stream has a bounded queue: a slow client loses the events beyond it and never blocks the game.
 */
public final class DebugHttpServer {
    // The pages and their files, read in the stack of the resource sources of the engine
    public interface IPages {
        // The file at this logical path ("web/tweaks/index.html"), null when no source has it
        byte[] read(String path) throws IOException;

        // The names of the folders of web/ that have an index.html, sorted
        List<String> names();
    }

    // The pages of the stack of the sources of the engine: a higher source (a game, a mod) adds or replaces files
    public static IPages FromSources(ResourceSources sources) {
        return new IPages() {
            @Override
            public byte[] read(String path) throws IOException {
                if (!sources.exists(path) || sources.isFolder(path))
                    return null;
                return sources.readBytes(path);
            }

            @Override
            public List<String> names() {
                List<String> names = new ArrayList<>();
                for (SourceEntry entry : sources.list("web")) {
                    if (entry.isFolder() && sources.exists(WEB + entry.name() + "/index.html"))
                        names.add(entry.name());
                }
                return names;
            }
        };
    }

    public static final String TOKEN_HEADER = "X-Mighty-Token";
    // The name of the cookie of the token is this prefix followed by the port (cookieName)
    public static final String TOKEN_COOKIE_PREFIX = "mighty_token_";
    static final int MAX_PORT_TRIES = 100;
    static final int EVENT_QUEUE_SIZE = 1000;
    static final int MAX_STREAMS = 32;
    private static final long COMMAND_TIMEOUT_SECONDS = 30;
    private static final long HEARTBEAT_SECONDS = 15;
    private static final int MAX_COMMAND_BYTES = 64 * 1024;
    private static final String WEB = "web/";

    private final Commands commands;
    private final ConsoleLog log;
    private final IPages pages;
    private final int port;
    private final String token;
    private final List<Stream> streams = new CopyOnWriteArrayList<>();
    private final AtomicInteger nextClient = new AtomicInteger(1);
    private final Consumer<ConsoleLog.Line> logFollower = this::logLine;

    private HttpServer server;
    private ExecutorService executor;
    private volatile boolean stopped;

    /**
     * @param log followed by the streams of the topic log, null for none
     * @param port the first port tried, the next ones when taken
     */
    public DebugHttpServer(Commands commands, ConsoleLog log, IPages pages, int port) {
        this.commands = commands;
        this.log = log;
        this.pages = pages;
        this.port = port;
        byte[] bytes = new byte[16];
        new SecureRandom().nextBytes(bytes);
        StringBuilder hex = new StringBuilder();
        for (byte b : bytes)
            hex.append(String.format(Locale.ROOT, "%02x", b));
        this.token = hex.toString();
    }

    /** Listens on 127.0.0.1, on the port asked or the next free one; false when none is free (WARNING). */
    public boolean start() {
        InetAddress loopback = InetAddress.getLoopbackAddress();
        for (int candidate = port; candidate < port + MAX_PORT_TRIES && candidate <= 65535; ++candidate) {
            try {
                server = HttpServer.create(new InetSocketAddress(loopback, candidate), 0);
                break;
            } catch (BindException e) {
                // Taken by another program: the next one
            } catch (IOException e) {
                Logger.Warn(Logger.CATEGORY_ENGINE, "HTTP debug server can't listen on port " + candidate + ": " + e);
                return false;
            }
        }
        if (server == null) {
            Logger.Warn(Logger.CATEGORY_ENGINE, "HTTP debug server: no free port from " + port);
            return false;
        }

        executor = Executors.newCachedThreadPool(task -> EngineThreads.daemon(task, "MightyLibrary-DebugHttp"));
        server.setExecutor(executor);
        server.createContext("/", this::handle);
        server.start();
        if (log != null)
            log.addListener(logFollower);
        Logger.Info(Logger.CATEGORY_ENGINE, "HTTP debug server listening on 127.0.0.1:" + port());
        return true;
    }

    /** The port listened, -1 when not started. */
    public int port() {
        return server == null ? -1 : server.getAddress().getPort();
    }

    /** The token every request carries. */
    public String token() {
        return token;
    }

    /**
     * The name of the cookie of the token, {@code mighty_token_<port>}: a browser sends the cookies of a host to all its
     * ports, a name by port keeps the token of each engine.
     */
    public String cookieName() {
        return TOKEN_COOKIE_PREFIX + port();
    }

    /** The address of the list of the pages, with the token: to open in a browser of this computer. */
    public String url() {
        return "http://127.0.0.1:" + port() + "/?token=" + token;
    }

    public IPages pages() {
        return pages;
    }

    /** True while a stream of events is open: a source of events may skip building them otherwise. */
    public boolean hasStreams() {
        return !streams.isEmpty();
    }

    /** True when a stream open asks for this topic. Allocates nothing. */
    public boolean wants(String topic) {
        for (int i = 0; i < streams.size(); ++i) {
            if (streams.get(i).wants(topic))
                return true;
        }
        return false;
    }

    /**
     * Pushes an event to the streams that asked for its topic, from any thread, without waiting: a stream whose queue
     * is full loses it.
     */
    public void publish(String topic, JSONObject data) {
        if (streams.isEmpty())
            return;
        String text = "event: " + topic + "\ndata: " + data + "\n\n";
        for (Stream stream : streams) {
            if (stream.wants(topic))
                stream.offer(text);
        }
    }

    /** Closes the streams and the server; the requests being answered are given half a second. */
    public void stop() {
        if (server == null || stopped)
            return;
        stopped = true;
        if (log != null)
            log.removeListener(logFollower);
        for (Stream stream : streams)
            stream.close();
        server.stop(0);
        executor.shutdownNow();
        Logger.Info(Logger.CATEGORY_ENGINE, "HTTP debug server stopped");
    }

    private void logLine(ConsoleLog.Line line) {
        if (!wants("log"))
            return;
        publish("log", new JSONObject()
                .put("id", line.getId())
                .put("type", line.getType().name())
                .put("source", line.getSource() == null ? JSONObject.NULL : line.getSource())
                .put("text", line.getText()));
    }

    // ---- Requests ----

    private void handle(HttpExchange exchange) {
        try {
            String path = exchange.getRequestURI().getPath();
            if (!isOwnHost(exchange.getRequestHeaders().getFirst("Host"))) {
                refuse(exchange);
                return;
            }
            boolean tokenInQuery = sameToken(QueryValue(exchange.getRequestURI(), "token"));
            if (!tokenInQuery && !carriesToken(exchange.getRequestHeaders())) {
                refuse(exchange);
                return;
            }

            String method = exchange.getRequestMethod();
            if (path.equals("/api/command")) {
                if (!method.equals("POST") || !isOwnOrigin(exchange.getRequestHeaders().getFirst("Origin"))) {
                    refuse(exchange);
                    return;
                }
                command(exchange);
            } else if (path.equals("/api/events") && method.equals("GET")) {
                events(exchange);
            } else if (method.equals("GET")) {
                if (tokenInQuery)
                    exchange.getResponseHeaders().add("Set-Cookie", cookieName() + "=" + token
                            + "; HttpOnly; SameSite=Strict; Path=/");
                file(exchange, path);
            } else {
                send(exchange, 405, "text/plain", new byte[0]);
            }
        } catch (IOException e) {
            // The client went away
        } finally {
            exchange.close();
        }
    }

    // 127.0.0.1:port or localhost:port: a page of another site whose name points to 127.0.0.1 is refused
    private boolean isOwnHost(String host) {
        if (host == null)
            return false;
        String own = ":" + port();
        return host.equals("127.0.0.1" + own) || host.equalsIgnoreCase("localhost" + own);
    }

    private boolean isOwnOrigin(String origin) {
        if (origin == null)
            return true;
        String own = ":" + port();
        return origin.equals("http://127.0.0.1" + own) || origin.equalsIgnoreCase("http://localhost" + own);
    }

    private boolean carriesToken(Headers headers) {
        if (sameToken(headers.getFirst(TOKEN_HEADER)))
            return true;
        List<String> cookies = headers.get("Cookie");
        if (cookies == null)
            return false;
        String prefix = cookieName() + "=";
        for (String header : cookies) {
            for (String cookie : header.split(";")) {
                String trimmed = cookie.trim();
                if (trimmed.startsWith(prefix) && sameToken(trimmed.substring(prefix.length())))
                    return true;
            }
        }
        return false;
    }

    // Compared in a constant time
    private boolean sameToken(String given) {
        return given != null && MessageDigest.isEqual(given.getBytes(StandardCharsets.UTF_8),
                token.getBytes(StandardCharsets.UTF_8));
    }

    static String QueryValue(URI uri, String key) {
        String query = uri.getRawQuery();
        if (query == null)
            return null;
        for (String pair : query.split("&")) {
            int equal = pair.indexOf('=');
            if (equal > 0 && pair.substring(0, equal).equals(key))
                return URLDecoder.decode(pair.substring(equal + 1), StandardCharsets.UTF_8);
        }
        return null;
    }

    private static void refuse(HttpExchange exchange) throws IOException {
        send(exchange, 403, "text/plain", new byte[0]);
    }

    private static void send(HttpExchange exchange, int status, String type, byte[] body) throws IOException {
        exchange.getResponseHeaders().set("Content-Type", type);
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        exchange.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
        if (body.length > 0) {
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        }
    }

    // One command line, run on the main thread as those of the TCP debug server; the same JSON answer
    private void command(HttpExchange exchange) throws IOException {
        byte[] body;
        try (InputStream in = exchange.getRequestBody()) {
            body = in.readNBytes(MAX_COMMAND_BYTES + 1);
        }
        if (body.length > MAX_COMMAND_BYTES) {
            send(exchange, 413, "text/plain", new byte[0]);
            return;
        }
        String line = new String(body, StandardCharsets.UTF_8).trim();
        CommandResult result;
        try {
            result = commands.submit(line, new WebSource("web#" + nextClient.getAndIncrement()))
                    .get(COMMAND_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (ExecutionException e) {
            result = CommandResult.error(String.valueOf(e.getCause()));
        } catch (TimeoutException e) {
            result = CommandResult.error("The command took more than " + COMMAND_TIMEOUT_SECONDS + " s");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
        }
        send(exchange, 200, "application/json; charset=utf-8",
                result.toJson().toString().getBytes(StandardCharsets.UTF_8));
    }

    // A command of a page: the developer level (the server only runs in debug mode)
    private static final class WebSource implements ICommandSource {
        private final String name;

        WebSource(String name) {
            this.name = name;
        }

        @Override
        public String name() {
            return name;
        }

        @Override
        public ECommandLevel level() {
            return ECommandLevel.DEV;
        }
    }

    // A static file of a page, from the stack of the sources; "/" lists the pages
    private void file(HttpExchange exchange, String path) throws IOException {
        if (path.equals("/")) {
            send(exchange, 200, "text/html; charset=utf-8", index().getBytes(StandardCharsets.UTF_8));
            return;
        }
        String logical = path.substring(1);
        if (!isSafe(logical.endsWith("/") ? logical + "index.html" : logical)) {
            refuse(exchange);
            return;
        }
        if (logical.indexOf('/') < 0) {
            // A page without its slash: its relative links (tweaks.js) are read from its folder
            String query = exchange.getRequestURI().getRawQuery();
            exchange.getResponseHeaders().set("Location", path + "/" + (query == null ? "" : "?" + query));
            send(exchange, 301, "text/plain", new byte[0]);
            return;
        }
        if (logical.endsWith("/"))
            logical += "index.html";
        byte[] content;
        try {
            content = pages.read(WEB + logical);
        } catch (IOException | IllegalArgumentException e) {
            content = null;
        }
        if (content == null) {
            send(exchange, 404, "text/plain", "Not found".getBytes(StandardCharsets.UTF_8));
            return;
        }
        send(exchange, 200, TypeOf(logical), content);
    }

    // A path of a page: its parts are names (no "..", no ".", no empty part, no backslash)
    static boolean isSafe(String logical) {
        if (logical.indexOf('\\') >= 0 || logical.indexOf(':') >= 0)
            return false;
        for (String part : logical.split("/", -1)) {
            if (part.isEmpty() || part.equals(".") || part.equals(".."))
                return false;
        }
        return true;
    }

    static String TypeOf(String path) {
        String lower = path.toLowerCase(Locale.ROOT);
        Map<String, String> types = Map.of(".html", "text/html; charset=utf-8", ".js",
                "text/javascript; charset=utf-8", ".css", "text/css; charset=utf-8", ".json",
                "application/json; charset=utf-8", ".svg", "image/svg+xml", ".png", "image/png", ".txt",
                "text/plain; charset=utf-8", ".ico", "image/x-icon");
        for (Map.Entry<String, String> type : types.entrySet()) {
            if (lower.endsWith(type.getKey()))
                return type.getValue();
        }
        return "application/octet-stream";
    }

    private String index() {
        StringBuilder html = new StringBuilder("<!DOCTYPE html><html><head><meta charset=\"utf-8\">"
                + "<title>MightyLibrary debug</title></head><body><h1>Debug pages</h1><ul>");
        for (String name : pages.names()) {
            String escaped = name.replace("&", "&amp;").replace("<", "&lt;").replace("\"", "&quot;");
            html.append("<li><a href=\"/").append(escaped).append("/\">").append(escaped).append("</a></li>");
        }
        return html.append("</ul></body></html>").toString();
    }

    // ---- Events ----

    // A stream of events: open until the client goes or the server stops; its own bounded queue
    private static final class Stream {
        private final Set<String> topics;
        private final LinkedBlockingQueue<String> queue = new LinkedBlockingQueue<>(EVENT_QUEUE_SIZE);
        private volatile boolean closed;

        Stream(Set<String> topics) {
            this.topics = topics;
        }

        // Null: every topic; "tweaks" also takes "tweaks.changed"
        boolean wants(String topic) {
            if (topics == null)
                return true;
            int dot = topic.indexOf('.');
            return topics.contains(topic) || (dot > 0 && topics.contains(topic.substring(0, dot)));
        }

        void offer(String event) {
            queue.offer(event);
        }

        void close() {
            closed = true;
            queue.offer("");
        }
    }

    private void events(HttpExchange exchange) throws IOException {
        if (streams.size() >= MAX_STREAMS) {
            send(exchange, 503, "text/plain", new byte[0]);
            return;
        }
        String asked = QueryValue(exchange.getRequestURI(), "topics");
        Set<String> topics = asked == null || asked.isEmpty() ? null : new HashSet<>(Arrays.asList(asked.split(",")));
        Stream stream = new Stream(topics);
        exchange.getResponseHeaders().set("Content-Type", "text/event-stream; charset=utf-8");
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.sendResponseHeaders(200, 0);
        streams.add(stream);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(": open\n\n".getBytes(StandardCharsets.UTF_8));
            out.flush();
            while (!stream.closed && !stopped) {
                String event = stream.queue.poll(HEARTBEAT_SECONDS, TimeUnit.SECONDS);
                // A comment keeps the connection and finds a client gone
                String text = event == null ? ": ping\n\n" : event;
                if (!text.isEmpty()) {
                    out.write(text.getBytes(StandardCharsets.UTF_8));
                    out.flush();
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            streams.remove(stream);
        }
    }

    // For the tests: the streams open
    int streamCount() {
        return streams.size();
    }

}
