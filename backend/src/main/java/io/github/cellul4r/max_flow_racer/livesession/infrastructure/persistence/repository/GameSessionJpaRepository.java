package io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import io.github.cellul4r.max_flow_racer.livesession.domain.SessionState;
import jakarta.persistence.LockModeType;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.entity.GameSessionEntity;

/** Spring Data access to live sessions and their rounds. Callers own the surrounding transaction. */
public interface GameSessionJpaRepository extends JpaRepository<GameSessionEntity, Long> {

    /** Whether a session in any state other than {@code state} holds the code. */
    boolean existsByJoinCodeAndStateNot(String joinCode, SessionState state);

    /** Empty for both missing sessions and sessions hosted by someone else. Rounds come in the same query. */
    @EntityGraph(attributePaths = "rounds")
    Optional<GameSessionEntity> findByIdAndHostUserId(long id, long hostUserId);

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
}
