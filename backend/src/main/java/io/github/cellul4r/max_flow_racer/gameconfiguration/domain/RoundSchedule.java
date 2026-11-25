package io.github.cellul4r.max_flow_racer.gameconfiguration.domain;

import java.util.List;

/**
 * The ordered rounds of a configuration, valid by construction: between 1 and
 * 3 rounds numbered consecutively from 1 (FR-009), each with a positive
 * whole-minute time limit (FR-010). Immutable, with value equality.
 *
 * @param <R> the round shape, which differs only in how it refers to a problem
 */
public record RoundSchedule<R extends ScheduledRound>(List<R> rounds) {

    public static final int MAX_ROUNDS = 3;

    public RoundSchedule {
        if (rounds == null || rounds.isEmpty() || rounds.size() > MAX_ROUNDS) {
            throw new InvalidGameConfigurationException("Configuration must contain between 1 and 3 rounds");
        }
        for (int index = 0; index < rounds.size(); index++) {
            R round = rounds.get(index);
            if (round == null) {
                throw new InvalidGameConfigurationException("Configuration rounds must not contain null entries");
            }
            if (round.roundNumber() != index + 1) {
                throw new InvalidGameConfigurationException("Rounds must be numbered consecutively from 1");
            }
            if (round.timeLimitMinutes() <= 0) {
                throw new InvalidGameConfigurationException("Round time limits must be positive whole minutes");
            }
        }
        rounds = List.copyOf(rounds);
    }
}
