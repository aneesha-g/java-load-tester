package loadtester;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.LongAdder;

/** Collects everything the load generator measures. Safe to call from many threads. */
public class Metrics {

    /** One point per second, shown on the dashboard. */
    public record Point(int t, String phase, int connections, long throughput,
                        double p50, double p95, double p99, long errors) {}

    /** Totals for the whole run. */
    public record Summary(long sent, long ok, long errors, long faults,
                          double errorRatePct, double avgThroughput,
                          double p50, double p95, double p99) {}

    /** The final result of a run, written to disk and shown on the dashboard. */
    public record Report(String scenario, String startedAt, double durationSec,
                         Summary summary, boolean passed, List<String> failures,
                         List<Point> series) {}

    /** What the dashboard asks for every second. */
    public record State(String status, String phase, int connections,
                        List<Point> series, Report report) {}

    private final LatencyHistogram total = new LatencyHistogram();
    private final AtomicReference<LatencyHistogram> window =
            new AtomicReference<>(new LatencyHistogram());
    private final LongAdder ok = new LongAdder();
    private final LongAdder errors = new LongAdder();
    private final LongAdder faults = new LongAdder();
    private final LongAdder windowErrors = new LongAdder();
    private final AtomicInteger connections = new AtomicInteger();
    private final List<Point> series = new CopyOnWriteArrayList<>();

    private volatile String phase = "-";
    private volatile String status = "idle";
    private volatile Report report;
    private int second = 0;

    public void recordSuccess(long micros) {
        ok.increment();
        total.record(micros);
        window.get().record(micros);
    }

    public void recordError() {
        errors.increment();
        windowErrors.increment();
    }

    public void recordFault() {
        faults.increment();
    }

    public void connectionOpened() {
        connections.incrementAndGet();
    }

    public void connectionClosed() {
        connections.decrementAndGet();
    }

    public void setPhase(String phase) {
        this.phase = phase;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public void setReport(Report report) {
        this.report = report;
    }

    public Point latest() {
        return series.isEmpty() ? null : series.get(series.size() - 1);
    }

    public List<Point> series() {
        return List.copyOf(series);
    }

    /** Called once per second by the sampler thread. */
    public void tick() {
        LatencyHistogram w = window.getAndSet(new LatencyHistogram());
        second++;
        series.add(new Point(second, phase, connections.get(), w.total(),
                w.percentileMs(50), w.percentileMs(95), w.percentileMs(99),
                windowErrors.sumThenReset()));
    }

    public Summary summary(double elapsedSec) {
        long okCount = ok.sum();
        long errorCount = errors.sum();
        long sent = okCount + errorCount;
        double errorRate = sent == 0 ? 0 : 100.0 * errorCount / sent;
        double throughput = elapsedSec <= 0 ? 0 : okCount / elapsedSec;
        return new Summary(sent, okCount, errorCount, faults.sum(), errorRate, throughput,
                total.percentileMs(50), total.percentileMs(95), total.percentileMs(99));
    }

    public State state() {
        return new State(status, phase, connections.get(), List.copyOf(series), report);
    }
}
