package loadtester;

import org.junit.jupiter.api.Test;

import java.net.ServerSocket;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LoadRunnerTest {

    @Test
    void shortRunAgainstARealServerPasses() throws Exception {
        try (ServerSocket server = EchoServer.startTcp(0)) {
            Scenario scenario = new Scenario("unit", "TCP", "127.0.0.1", server.getLocalPort(), 32,
                    List.of(new Scenario.Phase("p", 2, 5, 20, 0)),
                    new Scenario.Thresholds(1000, 5.0, 10));
            Metrics metrics = new Metrics();

            Metrics.Report report = new LoadRunner(scenario, metrics).run();

            assertTrue(report.passed(), report.failures().toString());
            assertTrue(report.summary().ok() > 100);
            assertEquals("passed", metrics.state().status());
        }
    }

    @Test
    void runFailsWhenNothingIsListening() throws Exception {
        int closedPort;
        try (ServerSocket probe = new ServerSocket(0)) {
            closedPort = probe.getLocalPort(); // free port, but nobody listens once we close it
        }
        Scenario scenario = new Scenario("unit-down", "TCP", "127.0.0.1", closedPort, 32,
                List.of(new Scenario.Phase("p", 1, 2, 10, 0)),
                new Scenario.Thresholds(1000, 5.0, 10));

        Metrics.Report report = new LoadRunner(scenario, new Metrics()).run();

        assertFalse(report.passed());
        assertEquals(0, report.summary().ok());
    }
}
