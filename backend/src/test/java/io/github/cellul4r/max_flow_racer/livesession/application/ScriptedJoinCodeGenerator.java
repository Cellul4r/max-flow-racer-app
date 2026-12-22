package io.github.cellul4r.max_flow_racer.livesession.application;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

import io.github.cellul4r.max_flow_racer.livesession.domain.game.JoinCode;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.JoinCodeGenerator;

/** Hands out the given codes in order, so a test can force collisions. */
final class ScriptedJoinCodeGenerator implements JoinCodeGenerator {
    private final Deque<JoinCode> codes = new ArrayDeque<>();
    private int draws;

    ScriptedJoinCodeGenerator(String... codes) {
        List.of(codes).forEach(code -> this.codes.add(new JoinCode(code)));
    }

    int draws() {
        return draws;
    }

    @Override
    public JoinCode next() {
        if (codes.isEmpty()) {
            throw new AssertionError("The test scripted too few join codes");
        }
        draws++;
        return codes.removeFirst();
    }
}
