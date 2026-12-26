package io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence;

import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.AwayHost;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.transaction.annotation.Transactional;

import io.github.cellul4r.max_flow_racer.livesession.application.gateway.game.GameSessionRepository;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.round.RoundControlResult;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.HostAbsence;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.NewGameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.SessionState;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.entity.GameSessionEntity;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.repository.GameSessionJpaRepository;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.repository.ParticipantJpaRepository;

/**
 * JPA implementation of the session gateways. Each method runs in one
 * adapter-owned transaction covering the session and its rounds, so a failure
 * leaves no rows behind.
 *
 * <p>Two launches that draw the same free code at the same moment both pass
 * the check below; the partial unique index on unfinished sessions' codes then
 * rejects the second insert, which fails with nothing saved. With 1,000,000
 * codes this is extremely rare.
 *
 * <p>{@link #startRound} follows the join's pattern: lock the game's row,
 * ask the domain ({@code GameSession#refusalToStart}) with the active players
 * counted under the lock, and write only what it allows. Joins and removals
 * lock the same row, so they take turns with the start. {@link #skipCountdown}
 * does the same without the players. The host leaving and
 * returning (LS-7c), and the closing for an absent host (LS-7d) or after too
 * long (LS-8c), lock it the same way, so whichever comes second sees what the
 * first did.
 *
 * <p>Not component-scanned: {@code LiveSessionConfiguration} registers it as
 * the single {@code GameSessionRepository} bean, like every adapter in this
 * project.
 */
public class JpaGameSessionPersistenceAdapter implements GameSessionRepository {

    private final GameSessionJpaRepository sessions;
    private final ParticipantJpaRepository participants;

    public JpaGameSessionPersistenceAdapter(GameSessionJpaRepository sessions, ParticipantJpaRepository participants) {
        if (sessions == null || participants == null) {
            throw new IllegalArgumentException("Repositories must not be null");
        }
        this.sessions = sessions;
        this.participants = participants;
    }

    @Override
    @Transactional
    public Optional<GameSession> createIfJoinCodeFree(NewGameSession session) {
        if (sessions.existsByJoinCodeAndStateNot(session.joinCode().value(), SessionState.FINISHED)) {
            return Optional.empty();
        }
        GameSessionEntity saved = sessions.saveAndFlush(GameSessionEntityMapper.toEntity(session));
        return Optional.of(session.withId(saved.getId()));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<GameSession> findByIdAndHostId(long id, long hostId) {
        return sessions.findByIdAndHostUserId(id, hostId).map(GameSessionEntityMapper::toDomain);
    }

    @Override
    @Transactional
    public RoundControlResult startRound(long sessionId, long hostId, int roundNumber, Instant now) {
        Optional<GameSessionEntity> locked = sessions.findLockedByIdAndHostUserId(sessionId, hostId);
        if (locked.isEmpty()) {
            return new RoundControlResult.NoSession();
        }
        GameSessionEntity entity = locked.get();
        GameSession game = GameSessionEntityMapper.toDomain(entity);
        int players = participants.countBySessionIdAndRemovedAtIsNull(sessionId);
        return game.refusalToStart(roundNumber, players)
                .<RoundControlResult>map(RoundControlResult.Refused::new)
                .orElseGet(() -> saved(game.startRound(roundNumber, players, now), entity));
    }

    @Override
    @Transactional
    public RoundControlResult skipCountdown(long sessionId, long hostId, int roundNumber, Instant now) {
        Optional<GameSessionEntity> locked = sessions.findLockedByIdAndHostUserId(sessionId, hostId);
        if (locked.isEmpty()) {
            return new RoundControlResult.NoSession();
        }
        GameSessionEntity entity = locked.get();
        GameSession game = GameSessionEntityMapper.toDomain(entity);
        return game.refusalToSkipCountdown(roundNumber)
                .<RoundControlResult>map(RoundControlResult.Refused::new)
                .orElseGet(() -> saved(game.skipCountdown(roundNumber, now), entity));
    }

    @Override
    @Transactional
    public void hostLeft(long sessionId, long hostId, Instant now) {
        sessions.findLockedByIdAndHostUserId(sessionId, hostId).ifPresent(entity -> {
            GameSession game = GameSessionEntityMapper.toDomain(entity);
            GameSessionEntityMapper.writeProgress(game.hostLeft(now), entity);
        });
    }

    @Override
    @Transactional
    public Optional<HostAbsence> hostReturned(long sessionId, long hostId) {
        return sessions.findLockedByIdAndHostUserId(sessionId, hostId).flatMap(entity -> {
            GameSession game = GameSessionEntityMapper.toDomain(entity);
            GameSession back = game.hostReturned();
            if (back.hostAbsence().equals(game.hostAbsence())) {
                return Optional.empty();
            }
            GameSessionEntityMapper.writeProgress(back, entity);
            return Optional.of(game.hostAbsence());
        });
    }

    @Override
    @Transactional
    public int markHostsAwayAt(Instant now) {
        if (now == null) {
            throw new IllegalArgumentException("Time must not be null");
        }
        return sessions.markHostsAwayAt(now);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean anyUnfinished(Set<Long> sessionIds) {
        return !sessionIds.isEmpty() && sessions.existsByIdInAndStateNot(sessionIds, SessionState.FINISHED);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AwayHost> findHostsAwaySince(Instant latest) {
        return sessions.findHostsAwaySince(latest);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isStillAway(AwayHost host) {
        return sessions.existsByIdAndHostDisconnectedAtAndStateNot(host.gameId(), host.since(), SessionState.FINISHED);
    }

    @Override
    @Transactional
    public boolean closeIfDue(long gameId, Instant now) {
        Optional<GameSessionEntity> locked = sessions.findLockedById(gameId);
        if (locked.isEmpty()) {
            return false;
        }
        GameSessionEntity entity = locked.get();
        GameSession game = GameSessionEntityMapper.toDomain(entity);
        if (!game.isDueToCloseAt(now)) {
            return false;
        }
        GameSessionEntityMapper.writeProgress(game.closeForAbsentHost(now), entity);
        return true;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Long> findGamesIdleSince(Instant latest) {
        return sessions.findIdleSince(latest);
    }

    @Override
    @Transactional
    public boolean closeIfOpenTooLong(long gameId, Instant now) {
        Optional<GameSessionEntity> locked = sessions.findLockedById(gameId);
        if (locked.isEmpty()) {
            return false;
        }
        GameSessionEntity entity = locked.get();
        GameSession game = GameSessionEntityMapper.toDomain(entity);
        if (!game.isOpenTooLongAt(now)) {
            return false;
        }
        GameSessionEntityMapper.writeProgress(game.closeAfterTooLong(now), entity);
        return true;
    }

    /** Copies the started round into the locked entity; the commit writes it. */
    private static RoundControlResult saved(GameSession game, GameSessionEntity entity) {
        GameSessionEntityMapper.writeProgress(game, entity);
        return new RoundControlResult.Done(game);
    }
}
