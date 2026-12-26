package io.github.cellul4r.max_flow_racer.livesession.domain.player;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import io.github.cellul4r.max_flow_racer.livesession.domain.game.SessionState;

/**
 * The one rule for who may join a session, written once so the database
 * adapter and the test fakes cannot disagree. Players join only while the
 * session is in LOBBY (FR-037), up to {@value #CAPACITY} racers, with a
 * nickname no active player has, ignoring case. Removed players are not in
 * {@link #activeNicknames()}, so they free their place and their nickname.
 */
public record Lobby(long sessionId, SessionState state, List<Nickname> activeNicknames) {
    /**
     * The most racers a game lets join (FR-032: 25, owner, 2026-12-22); the
     * capacity target of 50 such rooms at once (NFR-001) follows it.
     */
    public static final int CAPACITY = 25;

    public Lobby {
        if (sessionId <= 0) {
            throw new IllegalArgumentException("Session ID must be positive");
        }
        if (state == null || activeNicknames == null || activeNicknames.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("Lobby values must not be null");
        }
        activeNicknames = List.copyOf(activeNicknames);
    }

    /** Why nobody may join now, whatever their nickname; empty when the lobby is open. */
    public Optional<JoinRefusal> refusal() {
        if (state != SessionState.LOBBY) {
            return Optional.of(JoinRefusal.ALREADY_STARTED);
        }
        if (activeNicknames.size() >= CAPACITY) {
            return Optional.of(JoinRefusal.FULL);
        }
        return Optional.empty();
    }

    /** Why this player may not join; empty when they may. */
    public Optional<JoinRefusal> refusalFor(Nickname nickname) {
        if (nickname == null) {
            throw new IllegalArgumentException("Nickname must not be null");
        }
        return refusal().or(() -> activeNicknames.stream().anyMatch(nickname::sameAs)
                ? Optional.of(JoinRefusal.NICKNAME_TAKEN)
                : Optional.empty());
    }
}
