package io.github.cellul4r.max_flow_racer.config.limits;

import java.time.Duration;
import java.util.EnumMap;
import java.util.Map;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import io.github.bucket4j.Bucket;
import io.github.bucket4j.TimeMeter;
import io.github.cellul4r.max_flow_racer.shared.limits.Limit;

/**
 * Everyone's bucket for each kind of action (SEC-4). They are kept in memory,
 * which fits the one backend that the architecture runs; after a restart
 * everyone starts with full ones. Only so many are kept, so an attacker can't
 * fill the memory.
 *
 * <p>Addresses, players and hosts are kept apart. Anyone can make up a
 * million seats, and those must not push out the empty bucket of an address
 * that guesses game PINs.
 */
final class Counters {
    /** Longer than any bucket in {@link Limits} needs to fill up again, so forgetting it gives nothing away. */
    private static final Duration FORGOTTEN_AFTER = Duration.ofHours(2);

    private final Map<CountedFor, Cache<Owner, Bucket>> buckets = new EnumMap<>(CountedFor.class);
    private final TimeMeter time;

    /** {@code most} says how many buckets are kept of each. */
    Counters(Map<CountedFor, Integer> most, TimeMeter time) {
        for (CountedFor whom : CountedFor.values()) {
            buckets.put(whom, Caffeine.newBuilder().maximumSize(most.get(whom))
                    .expireAfterAccess(FORGOTTEN_AFTER).build());
        }
        this.time = time;
    }

    Bucket bucket(CountedFor whom, String action, Limit limit, String who) {
        return buckets.get(whom).get(new Owner(action, who), firstTime -> limit.newBucket(time));
    }

    long kept() {
        buckets.values().forEach(Cache::cleanUp);
        return buckets.values().stream().mapToLong(Cache::estimatedSize).sum();
    }

    private record Owner(String action, String who) {
    }
}
