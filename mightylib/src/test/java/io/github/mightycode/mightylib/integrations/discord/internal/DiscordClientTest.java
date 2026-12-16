package io.github.mightycode.mightylib.integrations.discord.internal;

import io.github.mightycode.mightylib.algorithms.OutputCapture;
import io.github.mightycode.mightylib.integrations.discord.DiscordActivity;
import io.github.mightycode.mightylib.integrations.discord.EDiscordState;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

// The client on a fake Discord in memory, its clock driven by the test: handshake then READY, activities merged and
// sent at the minimal interval, PING, ERROR, absence and backoff, loss and reconnection, disable, stop within its
// deadline, and the real loop on its thread
class DiscordClientTest {
    private static final String PATH = "pipe-0";
    private static final long PID = 1234;

    private final FakeDiscord discord = new FakeDiscord(PATH);
    private final List<String> paths = new ArrayList<>(List.of(PATH));
    private final List<LogEntry> logs = new CopyOnWriteArrayList<>();
    private final ILogListener listener = entry -> {
        if (DiscordClient.CATEGORY.equals(entry.category()))
            logs.add(entry);
    };
    private long now = 1_000_000;
    private DiscordClient client;

    @BeforeEach
    void listen() {
        Logger.AddListener(listener);
        client = new DiscordClient("123456789", discord, () -> new ArrayList<>(paths),
                DiscordClient.DEFAULT_MIN_INTERVAL_MILLIS, () -> now, PID);
    }

    @AfterEach
    void stopListening() {
        Logger.RemoveListener(listener);
    }

    private long step() {
        long[] next = new long[1];
        // The expected INFO and WARNING are not printed
        OutputCapture.of(() -> OutputCapture.errorsOf(() -> next[0] = client.step(now)));
        return next[0];
    }

    private void advance(long millis) {
        now += millis;
        step();
    }

    private List<LogEntry> logs(ELogLevel level) {
        return logs.stream().filter(entry -> entry.level() == level).collect(Collectors.toList());
    }

    private static DiscordActivity activity(String details) {
        return DiscordActivity.builder().details(details).build();
    }

    private void connect() {
        step();
        step();
        assertEquals(EDiscordState.CONNECTED, client.state());
    }

    @Test
    void handshakeThenReady() {
        assertEquals(EDiscordState.CONNECTING, client.state());
        step();
        List<DiscordFrames.Frame> handshakes = discord.received(DiscordFrames.HANDSHAKE);
        assertEquals(1, handshakes.size());
        JSONObject handshake = FakeDiscord.json(handshakes.get(0));
        assertEquals(1, handshake.getInt("v"));
        assertEquals("123456789", handshake.getString("client_id"));
        assertEquals(EDiscordState.CONNECTING, client.state());
        assertEquals(PATH, client.connectedPath());

        step();
        assertEquals(EDiscordState.CONNECTED, client.state());
        assertEquals("42", client.user().getString("id"));
        assertEquals(1, logs(ELogLevel.INFO).size());
        // The name of the player is never logged
        for (LogEntry entry : logs)
            assertFalse(entry.message().contains("player"), entry.message());
    }

    @Test
    void activityIsSentOnlyAfterReady() {
        discord.answersReady = false;
        client.setActivity(activity("Menu"));
        step();
        advance(1000);
        assertTrue(discord.activities().isEmpty());

        discord.send(DiscordFrames.FRAME, "{\"cmd\":\"DISPATCH\",\"evt\":\"READY\",\"data\":{}}");
        advance(100);
        List<Object> activities = discord.activities();
        assertEquals(1, activities.size());
        assertEquals("Menu", ((JSONObject) activities.get(0)).getString("details"));
        JSONObject command = FakeDiscord.json(discord.received(DiscordFrames.FRAME).get(0));
        assertEquals(PID, command.getJSONObject("args").getLong("pid"));
        assertFalse(command.getString("nonce").isEmpty());
        assertEquals(activity("Menu"), client.shown());
    }

    @Test
    void handshakeWithoutAnswerIsGivenUp() {
        discord.answersReady = false;
        step();
        advance(DiscordClient.HANDSHAKE_TIMEOUT_MILLIS);
        assertEquals(EDiscordState.UNAVAILABLE, client.state());
        assertNull(client.connectedPath());
    }

    @Test
    void changesWithinTheIntervalAreMergedIntoTheLast() {
        connect();
        client.setActivity(activity("First"));
        step();
        assertEquals(1, discord.activities().size());

        for (int i = 0; i < 10; ++i) {
            client.setActivity(activity("Change " + i));
            advance(100);
        }
        assertEquals(1, discord.activities().size(), "nothing before the interval");

        // The interval passes: only the last one
        now += DiscordClient.DEFAULT_MIN_INTERVAL_MILLIS - 1000 - 1;
        step();
        assertEquals(1, discord.activities().size());
        long next = step();
        assertTrue(next <= now + 1, "next step at the end of the interval");
        advance(1);
        List<Object> activities = discord.activities();
        assertEquals(2, activities.size());
        assertEquals("Change 9", ((JSONObject) activities.get(1)).getString("details"));
        assertEquals(2, client.sendCount());

        // Nothing changed: nothing sent
        advance(10_000);
        assertEquals(2, discord.activities().size());
    }

    @Test
    void sameActivityIsNotSentAgain() {
        connect();
        client.setActivity(activity("Menu"));
        step();
        advance(5000);
        client.setActivity(activity("Menu"));
        advance(5000);
        assertEquals(1, discord.activities().size());
    }

    @Test
    void pingIsAnsweredByPong() {
        connect();
        discord.send(DiscordFrames.PING, "{\"n\":7}");
        step();
        List<DiscordFrames.Frame> pongs = discord.received(DiscordFrames.PONG);
        assertEquals(1, pongs.size());
        assertEquals("{\"n\":7}", pongs.get(0).payload());
    }

    @Test
    void errorOfDiscordIsOneWarningPerMessage() {
        connect();
        discord.refusal = "child \"activity\" fails";
        client.setActivity(activity("One"));
        step();
        step();
        advance(5000);
        client.setActivity(activity("Two"));
        advance(5000);
        step();
        assertEquals(2, client.errorCount());
        assertEquals(1, logs(ELogLevel.WARNING).size());
        assertTrue(logs(ELogLevel.WARNING).get(0).message().contains("child \"activity\" fails"));

        discord.refusal = "another reason";
        client.setActivity(activity("Three"));
        advance(5000);
        step();
        assertEquals(2, logs(ELogLevel.WARNING).size());
        assertEquals("another reason", client.lastError());

        // The next activity is sent normally
        discord.refusal = null;
        client.setActivity(activity("Four"));
        advance(5000);
        assertEquals("Four", ((JSONObject) discord.activities().get(3)).getString("details"));
        assertEquals(EDiscordState.CONNECTED, client.state());
    }

    @Test
    void warningsStopAtTheLimitOfMessagesRemembered() {
        connect();
        int messages = DiscordClient.MAX_WARNED_MESSAGES + 2;
        for (int i = 0; i < 2 * messages; ++i) {
            // Each message twice: past the limit, a message already seen must not be warned again
            discord.refusal = "reason " + (i % messages);
            client.setActivity(activity("Activity " + i));
            advance(5000);
            step();
        }
        assertEquals(2 * messages, client.errorCount());
        assertEquals(DiscordClient.MAX_WARNED_MESSAGES, logs(ELogLevel.WARNING).size());
    }

    @Test
    void absentDiscordIsOneInfoThenABackoff() {
        discord.quit();
        long next = step();
        assertEquals(EDiscordState.UNAVAILABLE, client.state());
        List<Long> waits = new ArrayList<>();
        for (int i = 0; i < 8; ++i) {
            waits.add(next - now);
            now = next;
            next = step();
        }
        assertEquals(List.of(2_000L, 4_000L, 8_000L, 16_000L, 32_000L, 60_000L, 60_000L, 60_000L), waits);
        assertEquals(1, logs(ELogLevel.INFO).size());
        assertTrue(logs.stream().noneMatch(entry -> entry.level().isProblem()));

        // Between two attempts, nothing is tried
        int opened = discord.openedCount();
        step();
        assertEquals(opened, discord.openedCount());
    }

    @Test
    void lostConnectionIsOpenedAgainAndTheActivitySentAgain() {
        connect();
        client.setActivity(activity("Level"));
        step();
        discord.quit();
        step();
        assertEquals(EDiscordState.UNAVAILABLE, client.state());
        assertNull(client.shown());
        assertEquals(2, logs(ELogLevel.INFO).size(), "connected, then lost");

        discord.start(PATH);
        discord.clearReceived();
        advance(DiscordClient.FIRST_RETRY_MILLIS);
        step();
        assertEquals(EDiscordState.CONNECTED, client.state());
        step();
        assertEquals(1, discord.activities().size());
        assertEquals("Level", ((JSONObject) discord.activities().get(0)).getString("details"));
        assertEquals(3, logs(ELogLevel.INFO).size(), "back");
    }

    @Test
    void unansweredActivityClosesTheConnectionAndTriesAgain() {
        connect();
        client.setActivity(activity("Level"));
        step();
        step();
        // Answered: no deadline, however long nothing is sent
        advance(3 * DiscordClient.ANSWER_TIMEOUT_MILLIS);
        assertEquals(EDiscordState.CONNECTED, client.state());

        // A frozen Discord: the connection is given up, never written to again
        discord.answersActivities = false;
        client.setActivity(activity("Boss"));
        step();
        assertEquals(2, discord.activities().size());
        advance(DiscordClient.ANSWER_TIMEOUT_MILLIS - 1);
        assertEquals(EDiscordState.CONNECTED, client.state());
        advance(1);
        assertEquals(EDiscordState.UNAVAILABLE, client.state());
        assertFalse(discord.isConnected());
        assertEquals(2, logs(ELogLevel.INFO).size(), "connected, then lost");
        assertTrue(logs(ELogLevel.INFO).get(1).message().contains("did not answer"));
        assertTrue(logs(ELogLevel.WARNING).isEmpty());

        // Back: the activity wanted sent again
        discord.answersActivities = true;
        discord.clearReceived();
        advance(DiscordClient.FIRST_RETRY_MILLIS);
        step();
        step();
        assertEquals(EDiscordState.CONNECTED, client.state());
        assertEquals("Boss", ((JSONObject) discord.activities().get(0)).getString("details"));
        advance(2 * DiscordClient.ANSWER_TIMEOUT_MILLIS);
        assertEquals(EDiscordState.CONNECTED, client.state());
    }

    @Test
    void secondPathIsTriedWhenTheFirstIsFree() {
        paths.add(0, "pipe-free");
        connect();
        assertEquals(PATH, client.connectedPath());
    }

    @Test
    void wrongApplicationIsAWarningOnce() {
        discord.closeAtHandshake = "{\"code\":4000,\"message\":\"Invalid Client ID\"}";
        step();
        step();
        assertEquals(EDiscordState.UNAVAILABLE, client.state());
        now += DiscordClient.FIRST_RETRY_MILLIS;
        step();
        step();
        assertEquals(1, logs(ELogLevel.WARNING).size());
        assertTrue(logs(ELogLevel.WARNING).get(0).message().contains("Invalid Client ID"));
    }

    @Test
    void unreadableFrameClosesWithAWarningAndTriesAgain() {
        connect();
        discord.send(DiscordFrames.FRAME, "not json");
        step();
        assertEquals(EDiscordState.UNAVAILABLE, client.state());
        assertEquals(1, logs(ELogLevel.WARNING).size());
        advance(DiscordClient.FIRST_RETRY_MILLIS);
        step();
        assertEquals(EDiscordState.CONNECTED, client.state());
    }

    @Test
    void disableClearsThenClosesAndEnableOpensAgain() {
        connect();
        client.setActivity(activity("Level"));
        step();

        client.setEnabled(false);
        step();
        assertEquals(JSONObject.NULL, discord.activities().get(1));
        // The answer to the clear arrives: then CLOSE
        step();
        assertEquals(1, discord.received(DiscordFrames.CLOSE).size());
        assertEquals(EDiscordState.DISABLED, client.state());
        assertFalse(discord.isConnected());
        assertFalse(client.isEnabled());
        assertEquals(activity("Level"), client.activity(), "the activity wanted is kept");

        client.setEnabled(true);
        step();
        step();
        assertEquals(EDiscordState.CONNECTED, client.state());
        step();
        assertEquals("Level", ((JSONObject) discord.activities().get(2)).getString("details"));
    }

    @Test
    void disableWithoutActivityClosesAtOnce() {
        connect();
        client.setEnabled(false);
        step();
        assertTrue(discord.activities().isEmpty());
        assertEquals(1, discord.received(DiscordFrames.CLOSE).size());
        assertEquals(EDiscordState.DISABLED, client.state());
    }

    @Test
    void stopClearsAndClosesWithinItsDeadline() {
        connect();
        client.setActivity(activity("Level"));
        step();
        long start = now;
        client.requestStop();
        long next = step();
        while (next >= 0) {
            now = next;
            next = step();
        }
        assertTrue(now - start <= DiscordClient.CLOSE_TIMEOUT_MILLIS, (now - start) + " ms");
        assertEquals(JSONObject.NULL, discord.activities().get(1));
        assertEquals(1, discord.received(DiscordFrames.CLOSE).size());
        assertEquals(-1, step());
    }

    @Test
    void silentDiscordStillStopsWithinTheDeadline() {
        connect();
        client.setActivity(activity("Level"));
        step();
        discord.answersActivities = false;
        long start = now;
        client.requestStop();
        long next = step();
        int steps = 0;
        while (next >= 0) {
            now = next;
            next = step();
            ++steps;
        }
        assertTrue(steps > 1, "the answer is awaited");
        assertTrue(now - start <= DiscordClient.CLOSE_TIMEOUT_MILLIS, (now - start) + " ms");
        assertEquals(1, discord.received(DiscordFrames.CLOSE).size());
    }

    @Test
    void stopWhileAbsentEndsAtOnce() {
        discord.quit();
        step();
        client.requestStop();
        assertEquals(-1, step());
        assertEquals(EDiscordState.DISABLED, client.state());
    }

    @Test
    void missingTransportIsOneInfoAndNoAttempt() {
        discord.setAvailable(false);
        step();
        now += 3_600_000;
        step();
        assertEquals(EDiscordState.UNAVAILABLE, client.state());
        assertEquals(0, discord.openedCount());
        assertEquals(1, logs(ELogLevel.INFO).size());
    }

    @Test
    void realLoopSendsWhatAnotherThreadSetsAndStops() throws InterruptedException {
        DiscordClient threaded = new DiscordClient("1", discord, () -> List.of(PATH), 0,
                DiscordClient::monotonicMillis, PID);
        Thread thread = new Thread(threaded::run, "discord-test");
        thread.setDaemon(true);
        OutputCapture.of(() -> {
            thread.start();
            threaded.setActivity(activity("From the test"));
            long until = System.nanoTime() + 5_000_000_000L;
            while (discord.activities().isEmpty() && System.nanoTime() < until)
                Thread.onSpinWait();
            threaded.requestStop();
            try {
                thread.join(2000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        assertFalse(thread.isAlive());
        assertEquals("From the test", ((JSONObject) discord.activities().get(0)).getString("details"));
        assertEquals(JSONObject.NULL, discord.activities().get(1));
        assertEquals(1, discord.received(DiscordFrames.CLOSE).size());
    }
}
