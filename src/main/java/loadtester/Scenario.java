package loadtester;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.File;
import java.io.IOException;
import java.util.List;

/** A test scenario, loaded from a JSON file. */
public record Scenario(String name, String protocol, String host, int port,
                       int payloadBytes, List<Phase> phases, Thresholds thresholds) {

    /** One stage of a run, for example "ramp to 200 connections". */
    public record Phase(String name, int durationSec, int connections,
                        int messagesPerSecPerConn, int dropEveryN) {}

    /** Limits that decide whether the run passes or fails. */
    public record Thresholds(double maxP99Ms, double maxErrorRatePct, double minThroughputPerSec) {}

    public static Scenario load(String path) throws IOException {
        Scenario scenario = new ObjectMapper().readValue(new File(path), Scenario.class);
        scenario.validate();
        return scenario;
    }

    public void validate() {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("name is required");
        if (!"TCP".equals(protocol) && !"UDP".equals(protocol))
            throw new IllegalArgumentException("protocol must be TCP or UDP: " + protocol);
        if (host == null || host.isBlank()) throw new IllegalArgumentException("host is required");
        if (port < 1 || port > 65535) throw new IllegalArgumentException("port must be 1-65535");
        if (payloadBytes < 1 || payloadBytes > 60_000)
            throw new IllegalArgumentException("payloadBytes must be 1-60000");
        if (phases == null || phases.isEmpty())
            throw new IllegalArgumentException("at least one phase is required");
        for (Phase p : phases) {
            if (p.durationSec() < 1)
                throw new IllegalArgumentException(p.name() + ": durationSec must be >= 1");
            if (p.connections() < 1)
                throw new IllegalArgumentException(p.name() + ": connections must be >= 1");
        }
        if (thresholds == null) throw new IllegalArgumentException("thresholds are required");
    }
}
