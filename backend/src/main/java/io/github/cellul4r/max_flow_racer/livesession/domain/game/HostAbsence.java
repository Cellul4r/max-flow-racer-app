package io.github.cellul4r.max_flow_racer.livesession.domain.game;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundTiming;

/**
 * Since when the host has been away, if they are (FR-104 to FR-109): from the
 * launch until they first watch the game, and again whenever they leave. Only
 * that moment is stored; the end of the {@link #GRACE} period and of the
 * {@link #SUSPENSION} are worked out from it, so they can never disagree.
 * Like {@link RoundTiming}, what the absence means is read at a server time,
 * so nothing has to update the game while the host is gone.
 */
public record HostAbsence(Optional<Instant> since) {

    /** A host reload or a short drop goes unnoticed for this long (owner, 2026-12-22). */
    public static final Duration GRACE = Duration.ofMinutes(2);

    /** After the grace, players wait this long for the host before the game closes. */
    public static final Duration SUSPENSION = Duration.ofMinutes(5);

    private static final HostAbsence NONE = new HostAbsence(Optional.empty());

    public HostAbsence {
        if (since == null) {
            throw new IllegalArgumentException("Absence start must be empty or a time");
        }
    }

    /** The host is present. */
    public static HostAbsence none() {
        return NONE;
    }

    /** The host has been away since this server time. */
    public static HostAbsence since(Instant disconnectedAt) {
        if (disconnectedAt == null) {
            throw new IllegalArgumentException("Disconnect time must not be null");
        }
        return new HostAbsence(Optional.of(disconnectedAt));
    }

    /** When the grace ends and players are told to wait for the host; empty while the host is present. */
    public Optional<Instant> suspendsAt() {
        return since.map(left -> left.plus(GRACE));
    }

    /** When the game is due to close if the host has not come back; empty while the host is present. */
    public Optional<Instant> closesAt() {
        return since.map(left -> left.plus(GRACE).plus(SUSPENSION));
    }

    /**
     * What players know of the absence at this server time: nothing during the
     * grace, so a host reload goes unnoticed, and all of it afterwards.
     */
    public HostAbsence toldToPlayersAt(Instant now) {
        return switch (stateAt(now)) {
            case PRESENT, GRACE -> none();
            case SUSPENDED, CLOSE_DUE -> this;
        };
    }

    /** The absence while the game goes on; a finished game waits for nobody, though it keeps what is stored. */
    public HostAbsence whileOpen(SessionState state) {
        if (state == null) {
            throw new IllegalArgumentException("Session state must not be null");
        }
        return state == SessionState.FINISHED ? none() : this;
    }

    /** What the absence means at this server time. */
    public HostAbsenceState stateAt(Instant now) {
        if (now == null) {
            throw new IllegalArgumentException("Time must not be null");
        }
        if (since.isEmpty()) {
            return HostAbsenceState.PRESENT;
        }
        if (now.isBefore(suspendsAt().orElseThrow())) {
            return HostAbsenceState.GRACE;
        }
        if (now.isBefore(closesAt().orElseThrow())) {
            return HostAbsenceState.SUSPENDED;
        }
        return HostAbsenceState.CLOSE_DUE;
    }
}
