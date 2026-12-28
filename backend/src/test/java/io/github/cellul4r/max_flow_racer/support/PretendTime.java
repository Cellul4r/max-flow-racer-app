package io.github.cellul4r.max_flow_racer.support;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

import io.github.bucket4j.TimeMeter;

/** The time for a bucket of tokens, which only a test moves on, so nothing has to wait. */
public final class PretendTime implements TimeMeter {
    private final AtomicLong now = new AtomicLong();

    public void forward(Duration time) {
        now.addAndGet(time.toNanos());
    }

    @Override
    public long currentTimeNanos() {
        return now.get();
    }

    @Override
    public boolean isWallClockBased() {
        return false;
    }
}
