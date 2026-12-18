package io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.repository;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;

/** What a round says about its puzzle: which problem it uses, and its game's mode. */
public record RoundProblemRow(long problemId, GameMode mode) {
}
