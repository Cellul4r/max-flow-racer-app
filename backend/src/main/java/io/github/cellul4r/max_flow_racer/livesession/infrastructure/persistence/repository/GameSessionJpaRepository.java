package io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import io.github.cellul4r.max_flow_racer.livesession.domain.SessionState;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.entity.GameSessionEntity;

/** Spring Data access to live sessions and their rounds. Callers own the surrounding transaction. */
public interface GameSessionJpaRepository extends JpaRepository<GameSessionEntity, Long> {

    /** Whether a session in any state other than {@code state} holds the code. */
    boolean existsByJoinCodeAndStateNot(String joinCode, SessionState state);

    /** Empty for both missing sessions and sessions hosted by someone else. Rounds come in the same query. */
    @EntityGraph(attributePaths = "rounds")
    Optional<GameSessionEntity> findByIdAndHostUserId(long id, long hostUserId);
}
