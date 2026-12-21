package io.github.cellul4r.max_flow_racer.gameplay.application;

import java.util.ArrayList;
import java.util.List;

import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.PlayerFinishedGateway;

/**
 * Test stand-in for live-session's "end the round if everyone has finished".
 * It remembers each round asked about and how many attempt saves had happened
 * by then, so a test can show the question comes after the finish was saved.
 */
final class RecordingPlayerFinishedGateway implements PlayerFinishedGateway {
    record Call(long roundId, int savesBefore) {
    }

    private final InMemoryPlayerAttemptRepository attempts;
    private final List<Call> calls = new ArrayList<>();
    private RuntimeException nextFailure;

    RecordingPlayerFinishedGateway(InMemoryPlayerAttemptRepository attempts) {
        this.attempts = attempts;
    }

    /** The next question throws {@code failure}, as a database error would, after it is recorded. */
    void failNextCall(RuntimeException failure) {
        nextFailure = failure;
    }

    List<Call> calls() {
        return List.copyOf(calls);
    }

    @Override
    public void playerFinished(long roundId) {
        calls.add(new Call(roundId, attempts.saves()));
        if (nextFailure != null) {
            RuntimeException failure = nextFailure;
            nextFailure = null;
            throw failure;
        }
    }
}
