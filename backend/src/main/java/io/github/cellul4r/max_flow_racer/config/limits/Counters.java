package io.github.cellul4r.max_flow_racer.config.limits;

import java.time.Duration;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import io.github.bucket4j.Bucket;
import io.github.bucket4j.TimeMeter;
import io.github.cellul4r.max_flow_racer.shared.limits.Limit;

/**
 * The bucket of each visitor for each kind of action (SEC-4). They are kept
 * in memory, which fits the one backend that the architecture runs; after a
 * restart everyone starts with full ones. Only so many are kept, so an
 * attacker with very many addresses can't fill the memory.
 */
final class Counters {
    /** Longer than any bucket in {@link Limits} needs to fill up again, so forgetting it gives nothing away. */
    private static final Duration FORGOTTEN_AFTER = Duration.ofHours(2);

    private final Cache<Owner, Bucket> buckets;
    private final TimeMeter time;

    Counters(int most, TimeMeter time) {
        this.buckets = Caffeine.newBuilder().maximumSize(most).expireAfterAccess(FORGOTTEN_AFTER).build();
        this.time = time;
    }

    Bucket bucket(String action, Limit limit, String visitor) {
        return buckets.get(new Owner(action, visitor), firstTime -> limit.newBucket(time));
    }

    long kept() {
        buckets.cleanUp();
        return buckets.estimatedSize();
    }

    private record Owner(String action, String visitor) {
    }
}
