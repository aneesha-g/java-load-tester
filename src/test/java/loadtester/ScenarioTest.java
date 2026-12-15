package loadtester;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ScenarioTest {

    private static final String VALID = """
            {
              "name": "demo", "protocol": "TCP", "host": "127.0.0.1",
              "port": 9000, "payloadBytes": 64,
              "phases": [
                { "name": "a", "durationSec": 5, "connections": 10,
                  "messagesPerSecPerConn": 5 },
                { "name": "b", "durationSec": 5, "connections": 20,
                  "messagesPerSecPerConn": 5, "dropEveryN": 10 }
              ],
              "thresholds": { "maxP99Ms": 50, "maxErrorRatePct": 1, "minThroughputPerSec": 10 }
            }
            """;

    @Test
    void loadsAValidScenario(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("demo.json");
        Files.writeString(file, VALID);

        Scenario scenario = Scenario.load(file.toString());

        assertEquals("demo", scenario.name());
        assertEquals(2, scenario.phases().size());
        assertEquals(0, scenario.phases().get(0).dropEveryN()); // a missing field becomes 0
        assertEquals(10, scenario.phases().get(1).dropEveryN());
    }

    @Test
    void rejectsAnUnknownProtocol(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("bad.json");
        Files.writeString(file, VALID.replace("\"TCP\"", "\"SCTP\""));

        assertThrows(IllegalArgumentException.class, () -> Scenario.load(file.toString()));
    }

    @Test
    void loadsTheRealSmokeScenario() throws Exception {
        Scenario scenario = Scenario.load("scenarios/smoke.json");

        assertEquals("smoke", scenario.name());
        assertEquals(9000, scenario.port());
    }
}
