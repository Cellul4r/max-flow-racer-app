package io.github.cellul4r.max_flow_racer.livesession.application.support;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.JoinResult;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.ParticipantRepository;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.PlayerSeat;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.RemoveResult;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.JoinCode;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.SessionState;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Avatar;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Lobby;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.NewParticipant;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Participant;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.SeatTokenDigest;

/**
 * Seats kept in memory with IDs 1, 2, 3, ..., next to the sessions of an
 * {@link InMemoryGameSessionRepository}. {@code join} asks the same
 * {@link Lobby} rule as the JPA adapter, so both behave alike; the lock that
 * makes it atomic is covered by the JPA adapter tests.
 */
public final class InMemoryParticipantRepository implements ParticipantRepository {
    private final InMemoryGameSessionRepository sessions;
    private final List<Seat> seats = new ArrayList<>();
    private long nextId = 1;

    public InMemoryParticipantRepository(InMemoryGameSessionRepository sessions) {
        this.sessions = sessions;
        sessions.countPlayersWith(sessionId -> activeIn(sessionId).size());
    }

    /** Every seat ever saved, removed ones included, in join order. */
    public List<Participant> everyone() {
        return seats.stream().map(Seat::participant).toList();
    }

    @Override
    public Optional<Lobby> findOpenLobby(JoinCode code) {
        return sessions.openByCode(code).map(session -> new Lobby(session.id(), session.state(),
                activeIn(session.id()).stream().map(Participant::nickname).toList()));
    }

    @Override
    public JoinResult join(JoinCode code, NewParticipant seat) {
        Optional<Lobby> lobby = findOpenLobby(code);
        if (lobby.isEmpty()) {
            return new JoinResult.NoOpenSession();
        }
        Optional<JoinResult> refused = lobby.get().refusalFor(seat.nickname()).map(JoinResult.Refused::new);
        if (refused.isPresent()) {
            return refused.get();
        }
        if (seats.stream().anyMatch(stored -> stored.digest().equals(seat.seatTokenDigest()))) {
            throw new IllegalStateException("Seat token digests are unique");
        }
        Participant joined = seat.withIds(nextId++, lobby.get().sessionId());
        seats.add(new Seat(joined, seat.seatTokenDigest(), null));
        return new JoinResult.Joined(joined);
    }

    @Override
    public boolean leaveLobby(long sessionId, long participantId, Instant leftAt) {
        return sessions.byId(sessionId)
                .map(session -> freeSeat(session, participantId, leftAt) == RemoveResult.REMOVED)
                .orElse(false);
    }

    @Override
    public Optional<PlayerSeat> findActiveSeat(SeatTokenDigest digest) {
        return seats.stream()
                .filter(seat -> seat.isActive() && seat.digest().equals(digest))
                .findFirst()
                .map(seat -> {
                    var session = sessions.byId(seat.participant().sessionId()).orElseThrow();
                    return new PlayerSeat(seat.participant(), session.settings().title(), session.state(),
                            session.rounds(), session.hostAbsence(), session.endReason());
                });
    }

    @Override
    public void changeAvatar(long participantId, Avatar avatar) {
        for (int i = 0; i < seats.size(); i++) {
            Seat seat = seats.get(i);
            if (seat.isActive() && seat.participant().id() == participantId) {
                seats.set(i, new Seat(seat.participant().withAvatar(avatar), seat.digest(), null));
            }
        }
    }

    @Override
    public List<Participant> findActiveBySession(long sessionId) {
        return activeIn(sessionId);
    }

    @Override
    public RemoveResult removeFromLobby(long sessionId, long hostId, long participantId, Instant removedAt) {
        return sessions.findByIdAndHostId(sessionId, hostId)
                .map(session -> freeSeat(session, participantId, removedAt))
                .orElse(RemoveResult.NO_SESSION);
    }

    private RemoveResult freeSeat(GameSession session, long participantId, Instant removedAt) {
        if (session.state() != SessionState.LOBBY) {
            return RemoveResult.NOT_IN_LOBBY;
        }
        for (int i = 0; i < seats.size(); i++) {
            Seat seat = seats.get(i);
            Participant participant = seat.participant();
            if (seat.isActive() && participant.id() == participantId && participant.sessionId() == session.id()) {
                seats.set(i, new Seat(participant, seat.digest(), removedAt));
                return RemoveResult.REMOVED;
            }
        }
        return RemoveResult.NO_PLAYER;
    }

    /** When the seat was removed; empty while the player is in the game. */
    public Optional<Instant> removedAt(long participantId) {
        return seats.stream().filter(seat -> seat.participant().id() == participantId).findFirst()
                .map(Seat::removedAt);
    }

    private List<Participant> activeIn(long sessionId) {
        return seats.stream()
                .filter(seat -> seat.isActive() && seat.participant().sessionId() == sessionId)
                .map(Seat::participant)
                .toList();
    }

    /** One stored seat; removedAt is null while the player is in the game. */
    private record Seat(Participant participant, SeatTokenDigest digest, Instant removedAt) {
        boolean isActive() {
            return removedAt == null;
        }
    }
}
