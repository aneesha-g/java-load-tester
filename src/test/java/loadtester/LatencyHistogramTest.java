package loadtester;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class LatencyHistogramTest {

    @Test
    void emptyHistogramReportsZero() {
        assertEquals(0.0, new LatencyHistogram().percentileMs(99));
    }

    @Test
    void percentilesSeparateFastAndSlowMessages() {
        LatencyHistogram h = new LatencyHistogram();
        for (int i = 0; i < 90; i++) h.record(1_000);    // 90 messages at 1 ms
        for (int i = 0; i < 10; i++) h.record(100_000);  // 10 messages at 100 ms

        assertEquals(100, h.total());
        assertEquals(1.0, h.percentileMs(50), 0.2);   // typical message is fast
        assertEquals(100.0, h.percentileMs(95), 0.2); // the slow ones show up here
    }

    @Test
    void verySlowValuesLandInTheOverflowBucket() {
        LatencyHistogram h = new LatencyHistogram();
        h.record(60_000_000); // 60 seconds
        assertEquals(5000.0, h.percentileMs(99), 0.2);
    }
}
