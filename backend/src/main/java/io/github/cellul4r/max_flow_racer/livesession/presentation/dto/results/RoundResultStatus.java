package io.github.cellul4r.max_flow_racer.livesession.presentation.dto.results;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptStatus;

/**
 * How a player's round ended, as the results show it: a verified finish, time
 * running out (FR-045), or the host ending the round (FR-048). A player who
 * never acted gets the round's closing status like any unfinished player.
 * RACING appears only on a running round's live board (LS-6d), for a player
 * still solving or yet to act; an ended round's results never show it.
 */
public enum RoundResultStatus {
    FINISHED,
    TIMEOUT,
    ENDED_BY_HOST,
    RACING;

    static RoundResultStatus from(AttemptStatus status) {
        return switch (status) {
            case VERIFIED_FINISHED -> FINISHED;
            case TIMEOUT -> TIMEOUT;
            case ENDED_BY_HOST -> ENDED_BY_HOST;
            case SOLVING -> RACING;
        };
    }
}
