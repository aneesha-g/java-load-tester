package loadtester;

import java.util.concurrent.atomic.AtomicLongArray;

/** Counts latencies in 100-microsecond buckets from 0 to 5 seconds, safe for many threads. */
public class LatencyHistogram {

    private static final long BUCKET_MICROS = 100;
    private static final int BUCKETS = 50_000; // 50,000 x 100 us = 5 seconds

    // one extra slot at the end catches anything slower than 5 seconds
    private final AtomicLongArray counts = new AtomicLongArray(BUCKETS + 1);

    public void record(long micros) {
        long safe = Math.max(0, micros);
        int index = (int) Math.min(safe / BUCKET_MICROS, BUCKETS);
        counts.incrementAndGet(index);
    }

    public long total() {
        long sum = 0;
        for (int i = 0; i < counts.length(); i++) {
            sum += counts.get(i);
        }
        return sum;
    }

    /** Returns the latency in milliseconds that p percent of messages were faster than. */
    public double percentileMs(double p) {
        long total = total();
        if (total == 0) {
            return 0;
        }
        long target = (long) Math.ceil(total * p / 100.0);
        long seen = 0;
        for (int i = 0; i < counts.length(); i++) {
            seen += counts.get(i);
            if (seen >= target) {
                return (i + 1) * BUCKET_MICROS / 1000.0; // upper edge of the bucket
            }
        }
        return BUCKETS * BUCKET_MICROS / 1000.0;
    }
}
