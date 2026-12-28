package io.github.cellul4r.max_flow_racer.shared.limits;

import java.time.Duration;

import io.github.bucket4j.Bucket;
import io.github.bucket4j.TimeMeter;

/**
 * How often something may happen (WEB-SECURITY SEC-4): {@code atOnce} times,
 * and then {@code more} times in each {@code every}. It is a bucket of
 * tokens: each time takes one, and new ones come one after the other, until
 * the bucket is full again. So in any stretch of {@code every} it can happen
 * at most {@code atOnce + more} times.
 */
public record Limit(int atOnce, int more, Duration every) {

    public Limit {
        if (atOnce < 1 || more < 1 || every == null || !every.isPositive()) {
            throw new IllegalArgumentException("A limit must allow something, or nobody could ever do it");
        }
    }

    /** A full one. The server gives it {@link TimeMeter#SYSTEM_NANOTIME}, and a test its own time. */
    public Bucket newBucket(TimeMeter time) {
        return Bucket.builder()
                .addLimit(tokens -> tokens.capacity(atOnce).refillGreedy(more, every))
                .withCustomTimePrecision(time)
                .build();
    }
}
