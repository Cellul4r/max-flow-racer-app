package io.github.cellul4r.max_flow_racer.account.application.support;

import java.util.ArrayDeque;
import java.util.Queue;

import io.github.cellul4r.max_flow_racer.account.application.gateway.BackgroundWork;

/** Background work that a test starts itself, so it sees what is done before and after a use case answers. */
public final class WaitingWork implements BackgroundWork {
    private final Queue<Runnable> waiting = new ArrayDeque<>();

    @Override
    public void doLater(String name, Runnable work) {
        waiting.add(work);
    }

    public void doAll() {
        while (!waiting.isEmpty()) {
            waiting.remove().run();
        }
    }
}
