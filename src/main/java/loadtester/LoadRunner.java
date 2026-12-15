package loadtester;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;

/** Runs a scenario: starts the workers for each phase and judges the result. */
public class LoadRunner {
    private static final int TIMEOUT_MS = 2000;

    private final Scenario scenario;
    private final Metrics metrics;
    private final byte[] payload;

    public LoadRunner(Scenario scenario, Metrics metrics) {
        this.scenario = scenario;
        this.metrics = metrics;
        this.payload = new byte[scenario.payloadBytes()];
        Arrays.fill(payload, (byte) 'x');
    }

    public Metrics.Report run() throws InterruptedException {
        String startedAt = Instant.now().toString();
        metrics.setStatus("running");

        ScheduledExecutorService sampler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "sampler");
            t.setDaemon(true);
            return t;
        });
        sampler.scheduleAtFixedRate(metrics::tick, 1, 1, TimeUnit.SECONDS);

        long start = System.nanoTime();
        for (Scenario.Phase phase : scenario.phases()) {
            runPhase(phase);
        }
        double elapsedSec = (System.nanoTime() - start) / 1e9;
        sampler.shutdownNow();

        Metrics.Summary summary = metrics.summary(elapsedSec);
        List<String> failures = evaluate(summary);
        boolean passed = failures.isEmpty();
        Metrics.Report report = new Metrics.Report(scenario.name(), startedAt, elapsedSec,
                summary, passed, failures, metrics.series());
        metrics.setReport(report);
        metrics.setStatus(passed ? "passed" : "failed");
        return report;
    }

    private void runPhase(Scenario.Phase phase) throws InterruptedException {
        metrics.setPhase(phase.name());
        long deadline = System.nanoTime() + phase.durationSec() * 1_000_000_000L;
        List<Thread> workers = new ArrayList<>();
        for (int i = 0; i < phase.connections(); i++) {
            workers.add(Thread.ofVirtual().start(() -> {
                if ("TCP".equals(scenario.protocol())) tcpWorker(phase, deadline);
                else udpWorker(phase, deadline);
            }));
        }
        for (Thread worker : workers) {
            worker.join();
        }
    }

    // ---------------------------------------------------------------- TCP

    private void tcpWorker(Scenario.Phase phase, long deadline) {
        long interval = interval(phase);
        byte[] reply = new byte[payload.length];
        Socket socket = null;
        int sentOnThisConnection = 0;
        long next = startOffset(interval);
        try {
            while (System.nanoTime() < deadline) {
                try {
                    if (socket == null) {
                        socket = openTcp();
                        metrics.connectionOpened();
                        sentOnThisConnection = 0;
                    }
                    long t0 = System.nanoTime();
                    socket.getOutputStream().write(payload);
                    int got = socket.getInputStream().readNBytes(reply, 0, reply.length);
                    if (got != reply.length) throw new IOException("connection closed by server");
                    metrics.recordSuccess((System.nanoTime() - t0) / 1_000);
                    sentOnThisConnection++;

                    if (phase.dropEveryN() > 0 && sentOnThisConnection >= phase.dropEveryN()) {
                        closeTcp(socket); // fault injection: drop the connection on purpose
                        socket = null;
                        metrics.recordFault();
                    }
                } catch (IOException e) {
                    metrics.recordError();
                    closeTcp(socket);
                    socket = null;
                    pause(100); // short back-off before trying to reconnect
                }
                next = pace(next, interval);
            }
        } finally {
            closeTcp(socket);
        }
    }

    private Socket openTcp() throws IOException {
        Socket socket = new Socket();
        try {
            socket.setTcpNoDelay(true); // send small messages immediately (no Nagle delay)
            socket.setSoTimeout(TIMEOUT_MS);
            socket.connect(new InetSocketAddress(scenario.host(), scenario.port()), TIMEOUT_MS);
            return socket;
        } catch (IOException e) {
            try { socket.close(); } catch (IOException ignored) { }
            throw e;
        }
    }

    private void closeTcp(Socket socket) {
        if (socket == null) return;
        try { socket.close(); } catch (IOException ignored) { }
        metrics.connectionClosed();
    }

    // ---------------------------------------------------------------- UDP

    private void udpWorker(Scenario.Phase phase, long deadline) {
        long interval = interval(phase);
        byte[] replyBuffer = new byte[payload.length];
        long next = startOffset(interval);
        try (DatagramSocket socket = new DatagramSocket()) {
            socket.setSoTimeout(1000);
            socket.connect(new InetSocketAddress(scenario.host(), scenario.port()));
            DatagramPacket out = new DatagramPacket(payload, payload.length);
            DatagramPacket in = new DatagramPacket(replyBuffer, replyBuffer.length);
            metrics.connectionOpened();
            try {
                while (System.nanoTime() < deadline) {
                    try {
                        long t0 = System.nanoTime();
                        socket.send(out);
                        in.setLength(replyBuffer.length);
                        socket.receive(in); // a lost packet shows up as a timeout
                        metrics.recordSuccess((System.nanoTime() - t0) / 1_000);
                    } catch (IOException e) {
                        metrics.recordError();
                        pause(50);
                    }
                    next = pace(next, interval);
                }
            } finally {
                metrics.connectionClosed();
            }
        } catch (IOException e) {
            metrics.recordError();
        }
    }

    // ---------------------------------------------------------------- helpers

    private static long interval(Scenario.Phase phase) {
        int rate = phase.messagesPerSecPerConn();
        return rate > 0 ? 1_000_000_000L / rate : 0;
    }

    /** Spreads the workers out so they do not all send at the same instant. */
    private static long startOffset(long interval) {
        if (interval > 0) {
            LockSupport.parkNanos(ThreadLocalRandom.current().nextLong(interval));
        }
        return System.nanoTime();
    }

    /** Waits until it is time for the next message and returns the following send time. */
    private static long pace(long next, long interval) {
        if (interval <= 0) return next; // no rate limit: send as fast as replies come back
        next += interval;
        long wait = next - System.nanoTime();
        if (wait > 0) LockSupport.parkNanos(wait);
        return next;
    }

    private static void pause(long millis) {
        LockSupport.parkNanos(millis * 1_000_000L);
    }

    private List<String> evaluate(Metrics.Summary s) {
        Scenario.Thresholds t = scenario.thresholds();
        List<String> failures = new ArrayList<>();
        if (s.ok() == 0) {
            failures.add("no request succeeded");
        }
        if (s.p99() > t.maxP99Ms()) {
            failures.add(String.format("p99 latency %.1f ms is above the limit of %.1f ms",
                    s.p99(), t.maxP99Ms()));
        }
        if (s.errorRatePct() > t.maxErrorRatePct()) {
            failures.add(String.format("error rate %.2f%% is above the limit of %.2f%%",
                    s.errorRatePct(), t.maxErrorRatePct()));
        }
        if (s.avgThroughput() < t.minThroughputPerSec()) {
            failures.add(String.format("throughput %.0f msg/s is below the minimum of %.0f msg/s",
                    s.avgThroughput(), t.minThroughputPerSec()));
        }
        return failures;
    }
}
