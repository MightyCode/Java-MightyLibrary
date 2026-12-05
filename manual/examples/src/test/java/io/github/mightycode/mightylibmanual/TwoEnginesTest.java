package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The example of the page about tests: two engines in one test, each call under its engine, the code of the test under
// the last engine started, run and supply for the other
class TwoEnginesTest {
    @Test
    void aServerAndAClientInOneTest() {
        // @start region=two-engines
        try (TestEngine server = MightyTest.headless(new ManualTestConfig().get()).start();
             TestEngine client = MightyTest.headless(new ManualTestConfig().get()).start()) {
            // Each call runs under its engine: 5 seconds pass for the server only
            server.advance(5).step();
            client.step();

            // Between two calls, the code of the test runs under the client, started last
            assertSame(client.engine(), Engine.current());
            double clientTime = GameTime.CurrentTime();

            // Under the server, through supply (run for code that returns nothing)
            double serverTime = server.supply(GameTime::CurrentTime);
            assertTrue(serverTime >= clientTime + 5, serverTime + " / " + clientTime);
        }
        // @end
    }
}
