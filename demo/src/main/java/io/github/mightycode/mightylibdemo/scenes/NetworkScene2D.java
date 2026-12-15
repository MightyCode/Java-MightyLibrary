package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.network.ClientTcp;
import io.github.mightycode.mightylib.network.NetworkConfiguration;
import io.github.mightycode.mightylib.network.ServerTcp;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.DemoCamera;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import org.joml.Vector2f;

import java.util.ArrayDeque;
import java.util.Deque;

import static org.lwjgl.glfw.GLFW.*;

/**
 * A TCP server and its client in the same game, on localhost and a free port (0: the system chooses, ServerTcp gives
 * it): C sends a message from the client, V from the server, each side reads the whole messages that arrived at each
 * update, without blocking, and the log shows them. Both sockets are closed when the scene ends.
 * Check: python tools/scenario.py "scene NetworkScene2D" wait-loaded "input key C" "input key V" "?gl summary"
 */
public class NetworkScene2D extends Scene {
    private static final int LOG_LINES = 14;

    private ServerTcp server;
    private ClientTcp client;
    private final Deque<String> log = new ArrayDeque<>();
    private int clientSent, serverSent;

    private Text help;
    private Text logText;

    private DemoHelp demoHelp;

    @Override
    public void launch(String[] args) {
        demoHelp = DemoHelp.of(this)
                .keys("C sends a message from the client",
                        "V sends a message from the server");

        DemoCamera.free(this);
        setClearColor(0.1f, 0.13f, 0.17f);
        Camera2D hud = screenCamera2D();

        help = text(new Vector2f(30, 30), 22, hud);
        logText = text(new Vector2f(30, 150), 22, hud);

        // The server first, on a free port; the client connects to it, the server accepts it at once (the system kept
        // the connection waiting): no thread needed
        server = new ServerTcp(configuration("server", 0));
        server.tryCreateConnection();
        int port = server.getLocalPort();
        if (port < 0) {
            add("The server could not open a port (see the log)");
        } else {
            client = new ClientTcp(configuration("client", port));
            client.tryCreateConnection();
            if (client.isConnected()) {
                server.acceptConnection();
                add("Client connected to the server on localhost:" + port);
            } else {
                add("The client could not connect to localhost:" + port);
            }
        }

        help.setText("Server and client on localhost, port " + port + " (free port chosen by the system)\n"
                + "C : the client sends a message   V : the server sends a message   ESCAPE : menu");
        showLog();
    }

    private static NetworkConfiguration configuration(String id, int port) {
        NetworkConfiguration configuration = new NetworkConfiguration(id, null);
        configuration.init("localhost", id, port);
        return configuration;
    }

    private static Text text(Vector2f position, float size, Camera2D hud) {
        Text text = new Text();
        text.setFontSize(size)
                .setReference(EDirection.LeftUp)
                .setAlignment(ETextAlignment.Left)
                .setPosition(position)
                .setColor(new Color4f(1f))
                .setText(" ");
        text.setReferenceCamera(hud);
        return text;
    }

    private boolean connected() {
        return client != null && client.isConnected() && server.hasClient();
    }

    @Override
    public void update() {
        super.update();

        KeyboardManager keyboard = context().getKeyboardManager();
        if (keyboard.keyPressed(GLFW_KEY_ESCAPE)) {
            sceneManager().setNewScene(new MenuScene(), new String[]{});
            return;
        }

        if (!connected())
            return;

        boolean changed = false;
        if (keyboard.keyPressed(GLFW_KEY_C)) {
            String message = "Hello from the client #" + ++clientSent;
            client.sendMessage(message);
            changed |= add("client sent: " + message);
        }
        if (keyboard.keyPressed(GLFW_KEY_V)) {
            String message = "Hello from the server #" + ++serverSent;
            server.sendMessage(message);
            changed |= add("server sent: " + message);
        }

        // Every whole message arrived since the last update, on each side
        for (String message = server.readMessage(); message != null; message = server.readMessage())
            changed |= add("server got: " + message);
        for (String message = client.readMessage(); message != null; message = client.readMessage())
            changed |= add("client got: " + message);

        if (changed)
            showLog();
    }

    private boolean add(String line) {
        log.addLast(line);
        while (log.size() > LOG_LINES)
            log.removeFirst();
        return true;
    }

    private void showLog() {
        logText.setText(String.join("\n", log));
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();

        help.display();
        logText.display();

        demoHelp.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();

        if (client != null && client.isConnected())
            client.closeConnection();
        server.closeConnection();
        help.unload();
        logText.unload();
    }
}
