package io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.transaction.annotation.Transactional;

import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.JoinResult;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.ParticipantRepository;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.PlayerSeat;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.RemoveResult;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.JoinCode;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.SessionState;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Avatar;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Lobby;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.NewParticipant;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Nickname;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Participant;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.SeatLifetime;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.SeatTokenDigest;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.entity.GameSessionEntity;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.entity.ParticipantEntity;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.repository.GameSessionJpaRepository;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.repository.ParticipantJpaRepository;

/**
 * JPA implementation of the seat gateways. Each method runs in its own
 * adapter-owned transaction.
 *
 * <p>{@link #join} locks the session's row first, so joins of one game take
 * turns: each one counts the players and checks the nickname only after the
 * previous join has committed. The join rule itself is {@link Lobby}'s, the
 * same one the in-memory test double uses; this class only gathers its
 * inputs and saves the seat it allows.
 *
 * <p>{@link #removeFromLobby} and {@link #leaveLobby} lock the same row
 * before they check that the game is still in LOBBY, so they and the start of
 * the first round take turns too.
 *
 * <p>Known edge: {@link Lobby} compares nicknames with Java's lowercasing and
 * the unique index with PostgreSQL's {@code lower()}. For a few unusual
 * letters the two can differ; the index then rejects the insert, and the
 * join fails as an error instead of a "nickname taken" refusal. The database
 * still never holds a duplicate.
 *
 * <p>Not component-scanned: {@code LiveSessionConfiguration} registers it as
 * the single {@code ParticipantRepository} bean, like every adapter in this
 * project.
 */
public class JpaParticipantPersistenceAdapter implements ParticipantRepository {

    private final ParticipantJpaRepository participants;
    private final GameSessionJpaRepository sessions;
    private final Clock clock;

    public JpaParticipantPersistenceAdapter(ParticipantJpaRepository participants, GameSessionJpaRepository sessions,
            Clock clock) {
        if (participants == null || sessions == null || clock == null) {
            throw new IllegalArgumentException("Repositories and clock must not be null");
        }
        this.participants = participants;
        this.sessions = sessions;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Lobby> findOpenLobby(JoinCode code) {
        return sessions.findByJoinCodeAndStateNot(code.value(), SessionState.FINISHED).map(this::lobbyOf);
    }

    @Override
    @Transactional
    public JoinResult join(JoinCode code, NewParticipant seat) {
        Optional<GameSessionEntity> locked = sessions.findLockedByJoinCodeAndStateNot(code.value(),
                SessionState.FINISHED);
        if (locked.isEmpty()) {
            return new JoinResult.NoOpenSession();
        }
        GameSessionEntity session = locked.get();
        return lobbyOf(session).refusalFor(seat.nickname())
                .<JoinResult>map(JoinResult.Refused::new)
                .orElseGet(() -> save(seat, session.getId()));
    }

    @Override
    @Transactional
    public boolean leaveLobby(long sessionId, long participantId, Instant leftAt) {
        return sessions.findLockedById(sessionId)
                .map(session -> freeSeat(session, participantId, leftAt) == RemoveResult.REMOVED)
                .orElse(false);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PlayerSeat> findActiveSeat(SeatTokenDigest digest) {
        return participants.findWorkingSeat(digest.value(), SeatLifetime.endedAfter(clock.instant()))
                .map(this::seatOf);
    }

    @Override
    @Transactional
    public void changeAvatar(long participantId, Avatar avatar) {
        participants.changeActiveAvatar(participantId, avatar);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Participant> findActiveBySession(long sessionId) {
        return activeSeats(sessionId).stream().map(ParticipantEntityMapper::toDomain).toList();
    }

    @Override
    @Transactional
    public RemoveResult removeFromLobby(long sessionId, long hostId, long participantId, Instant removedAt) {
        return sessions.findLockedByIdAndHostUserId(sessionId, hostId)
                .map(session -> freeSeat(session, participantId, removedAt))
                .orElse(RemoveResult.NO_SESSION);
    }

    /** Players leave a locked game, by themselves or by the host's hand, only while it is in LOBBY. */
    private RemoveResult freeSeat(GameSessionEntity locked, long participantId, Instant removedAt) {
        if (locked.getState() != SessionState.LOBBY) {
            return RemoveResult.NOT_IN_LOBBY;
        }
        return participants.markRemoved(locked.getId(), participantId, removedAt) == 1
                ? RemoveResult.REMOVED
                : RemoveResult.NO_PLAYER;
    }

    /** The only place this class touches the join rule: the session's state and its active players' nicknames. */
    private Lobby lobbyOf(GameSessionEntity session) {
        List<Nickname> nicknames = activeSeats(session.getId()).stream()
                .map(seat -> new Nickname(seat.getNickname()))
                .toList();
        return new Lobby(session.getId(), session.getState(), nicknames);
    }

    private JoinResult save(NewParticipant seat, long sessionId) {
        ParticipantEntity saved = participants.saveAndFlush(ParticipantEntityMapper.toEntity(seat, sessionId));
        return new JoinResult.Joined(seat.withIds(saved.getId(), sessionId));
    }

    /** The foreign key guarantees the session exists, so a missing one is a broken database, not a player error. */
    private PlayerSeat seatOf(ParticipantEntity seat) {
        GameSessionEntity session = sessions.findById(seat.getSessionId())
                .orElseThrow(() -> new IllegalStateException("Seat " + seat.getId() + " has no session"));
        return new PlayerSeat(ParticipantEntityMapper.toDomain(seat), session.getTitle(), session.getState(),
                session.getRounds().stream().map(GameSessionEntityMapper::toDomain).toList(),
                GameSessionEntityMapper.hostAbsenceOf(session), Optional.ofNullable(session.getEndReason()));
    }

    private List<ParticipantEntity> activeSeats(long sessionId) {
        return participants.findBySessionIdAndRemovedAtIsNullOrderByJoinedAtAscIdAsc(sessionId);
    }
}
