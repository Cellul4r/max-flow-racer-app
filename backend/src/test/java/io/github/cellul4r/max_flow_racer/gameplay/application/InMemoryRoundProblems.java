package io.github.cellul4r.max_flow_racer.gameplay.application;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.RoundProblem;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.RoundProblemGateway;

/** Test stand-in for the round-problem port: rounds added by the test, and how often it was asked. */
final class InMemoryRoundProblems implements RoundProblemGateway {
    private final Map<Long, RoundProblem> rounds = new HashMap<>();
    private int lookups;

    InMemoryRoundProblems add(long roundId, RoundProblem round) {
        rounds.put(roundId, round);
        return this;
    }

    int lookups() {
        return lookups;
    }

    @Override
    public Optional<RoundProblem> find(long roundId) {
        lookups++;
        return Optional.ofNullable(rounds.get(roundId));
    }
}
