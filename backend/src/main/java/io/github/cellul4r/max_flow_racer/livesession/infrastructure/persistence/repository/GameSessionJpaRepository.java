package io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.repository;

import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.AwayHost;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import io.github.cellul4r.max_flow_racer.livesession.domain.game.SessionState;
import jakarta.persistence.LockModeType;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.entity.GameSessionEntity;

/** Spring Data access to live sessions and their rounds. Callers own the surrounding transaction. */
public interface GameSessionJpaRepository extends JpaRepository<GameSessionEntity, Long> {

    /** Whether a session in any state other than {@code state} holds the code. */
    boolean existsByJoinCodeAndStateNot(String joinCode, SessionState state);

    /** Empty for both missing sessions and sessions hosted by someone else. Rounds come in the same query. */
    @EntityGraph(attributePaths = "rounds")
    Optional<GameSessionEntity> findByIdAndHostUserId(long id, long hostUserId);

    /** The session with its rounds in the same query, whoever hosts it. A plain read, without a lock. */
    @EntityGraph(attributePaths = "rounds")
    Optional<GameSessionEntity> findWithRoundsById(long id);

    /** The session in any state other than {@code state} that holds the code. A plain read, without a lock. */
    Optional<GameSessionEntity> findByJoinCodeAndStateNot(String joinCode, SessionState state);

    /**
     * The same session, with its row locked until the transaction ends
     * (PostgreSQL: {@code SELECT ... FOR NO KEY UPDATE}). Another transaction
     * locking or updating this session waits, so joins of one game take turns
     * and a join never overlaps the game starting; joins of different games
     * never wait for each other. Inserting a seat that references the session
     * is not blocked by it.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<GameSessionEntity> findLockedByJoinCodeAndStateNot(String joinCode, SessionState state);

    /**
     * The host's session with its row locked until the transaction ends
     * (PostgreSQL: {@code SELECT ... FOR NO KEY UPDATE}), so the host's
     * actions on one game, and joins and removals, take turns; other games
     * never wait. Empty for both missing sessions and sessions hosted by
     * someone else. The rounds load in a second query of the same
     * transaction: PostgreSQL cannot lock the nullable side of the outer join
     * that fetching them together would need.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<GameSessionEntity> findLockedByIdAndHostUserId(long id, long hostUserId);

    /**
     * The session with its row locked like {@link #findLockedByIdAndHostUserId},
     * whoever hosts it: the deadline job and the last finish end rounds for
     * the game, not for a host.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<GameSessionEntity> findLockedById(long id);

    /**
     * Counts the host of every unfinished game whose host was present as away
     * from {@code now}, the rule {@code GameSession#hostLeft} applies to one
     * game, in one statement. Each row is locked while it changes, so it takes
     * turns with the host's actions like the locked finds.
     */
    @Modifying
    @Query("""
            UPDATE GameSessionEntity game SET game.hostDisconnectedAt = :now
            WHERE game.state <> io.github.cellul4r.max_flow_racer.livesession.domain.game.SessionState.FINISHED
              AND game.hostDisconnectedAt IS NULL
            """)
    int markHostsAwayAt(@Param("now") Instant now);

    /** Unfinished games whose host left at or before a time, the longest away first; V6's partial index serves it. */
    @Query("""
            SELECT new io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.AwayHost(
                       game.id, game.hostDisconnectedAt)
            FROM GameSessionEntity game
            WHERE game.state <> io.github.cellul4r.max_flow_racer.livesession.domain.game.SessionState.FINISHED
              AND game.hostDisconnectedAt <= :latest
            ORDER BY game.hostDisconnectedAt, game.id
            """)
    List<AwayHost> findHostsAwaySince(@Param("latest") Instant latest);

    /**
     * Games waiting for a round to start whose launch and every round's end
     * are at or before a time, in launch order; V7's partial index serves it.
     */
    @Query("""
            SELECT game.id
            FROM GameSessionEntity game
            WHERE game.state IN (io.github.cellul4r.max_flow_racer.livesession.domain.game.SessionState.LOBBY,
                                 io.github.cellul4r.max_flow_racer.livesession.domain.game.SessionState.BETWEEN_ROUNDS)
              AND game.launchedAt <= :latest
              AND NOT EXISTS (SELECT 1 FROM SessionRoundEntity round
                              WHERE round.session = game AND round.endedAt > :latest)
            ORDER BY game.launchedAt, game.id
            """)
    List<Long> findIdleSince(@Param("latest") Instant latest);

    /** Whether at least one of the games is in any state other than {@code state}. */
    boolean existsByIdInAndStateNot(Collection<Long> ids, SessionState state);

    /** Whether the game, in any state other than {@code state}, has its host away since exactly this time. */
    boolean existsByIdAndHostDisconnectedAtAndStateNot(long id, Instant hostDisconnectedAt, SessionState state);
}
