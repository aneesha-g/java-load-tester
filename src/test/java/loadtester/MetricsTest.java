package loadtester;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class MetricsTest {

    @Test
    void tickCapturesOneSecondOfActivity() {
        Metrics m = new Metrics();
        m.connectionOpened();
        m.recordSuccess(1_000);
        m.recordSuccess(1_000);
        m.recordSuccess(1_000);
        m.recordError();
        m.tick();

        Metrics.Point p = m.latest();
        assertEquals(1, p.t());
        assertEquals(3, p.throughput());
        assertEquals(1, p.errors());
        assertEquals(1, p.connections());
    }

    @Test
    void windowResetsAfterEachTick() {
        Metrics m = new Metrics();
        m.recordSuccess(1_000);
        m.recordError();
        m.tick();
        m.tick(); // nothing happened in this second

        Metrics.Point p = m.latest();
        assertEquals(2, p.t());
        assertEquals(0, p.throughput());
        assertEquals(0, p.errors());
    }

    @Test
    void summaryCountsEverythingAcrossTheRun() {
        Metrics m = new Metrics();
        m.recordSuccess(1_000);
        m.recordSuccess(1_000);
        m.recordSuccess(1_000);
        m.recordError();
        m.tick();

        Metrics.Summary s = m.summary(1.0);
        assertEquals(4, s.sent());
        assertEquals(3, s.ok());
        assertEquals(1, s.errors());
        assertEquals(25.0, s.errorRatePct(), 0.001);
        assertEquals(3.0, s.avgThroughput(), 0.001);
    }

    @Test
    void latestIsNullBeforeTheFirstTick() {
        assertNull(new Metrics().latest());
    }
}
