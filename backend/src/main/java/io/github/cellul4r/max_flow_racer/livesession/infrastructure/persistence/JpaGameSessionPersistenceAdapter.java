package io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence;

import java.util.Optional;

import org.springframework.transaction.annotation.Transactional;

import io.github.cellul4r.max_flow_racer.livesession.application.gateway.GameSessionRepository;
import io.github.cellul4r.max_flow_racer.livesession.domain.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.NewGameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.SessionState;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.entity.GameSessionEntity;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.repository.GameSessionJpaRepository;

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
 * <p>Not component-scanned: {@code LiveSessionConfiguration} registers it as
 * the single {@code GameSessionRepository} bean, like every adapter in this
 * project.
 */
public class JpaGameSessionPersistenceAdapter implements GameSessionRepository {

    private final GameSessionJpaRepository sessions;

    public JpaGameSessionPersistenceAdapter(GameSessionJpaRepository sessions) {
        if (sessions == null) {
            throw new IllegalArgumentException("Repository must not be null");
        }
        this.sessions = sessions;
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
}
