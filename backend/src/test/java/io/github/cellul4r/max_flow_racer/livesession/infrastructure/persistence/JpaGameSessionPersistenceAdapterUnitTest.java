package io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence;

import static io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.SessionPersistenceFixtures.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import io.github.cellul4r.max_flow_racer.livesession.domain.game.NewGameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.SessionState;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.entity.GameSessionEntity;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.repository.GameSessionJpaRepository;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.repository.ParticipantJpaRepository;

/**
 * The adapter's own decisions, with Spring Data replaced by a mock: when to
 * write and what it returns. Real SQL, constraints, and transactions are
 * covered by JpaGameSessionPersistenceAdapterTest.
 */
class JpaGameSessionPersistenceAdapterUnitTest {
    private final GameSessionJpaRepository repository = mock(GameSessionJpaRepository.class);
    private final ParticipantJpaRepository participants = mock(ParticipantJpaRepository.class);
    private final JpaGameSessionPersistenceAdapter adapter = new JpaGameSessionPersistenceAdapter(repository,
            participants);
    private final NewGameSession session = launched(5, "012345", 41, 42);

    @Test
    void aCodeHeldByAnUnfinishedSessionSavesNothing() {
        when(repository.existsByJoinCodeAndStateNot("012345", SessionState.FINISHED)).thenReturn(true);

        assertEquals(Optional.empty(), adapter.createIfJoinCodeFree(session));
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void aFreeCodeSavesTheSessionAndReturnsItWithTheNewId() {
        when(repository.saveAndFlush(any())).thenAnswer(call -> {
            GameSessionEntity entity = call.getArgument(0);
            ReflectionTestUtils.setField(entity, "id", 7L);
            return entity;
        });

        var created = adapter.createIfJoinCodeFree(session);

        assertEquals(Optional.of(session.withId(7)), created);
        verify(repository).existsByJoinCodeAndStateNot("012345", SessionState.FINISHED);
        var saved = ArgumentCaptor.forClass(GameSessionEntity.class);
        verify(repository).saveAndFlush(saved.capture());
        assertEquals("012345", saved.getValue().getJoinCode());
        assertEquals(2, saved.getValue().getRounds().size());
    }

    @Test
    void findsOnlyThroughTheHostScopedQueryAndMapsTheResult() {
        GameSessionEntity entity = GameSessionEntityMapper.toEntity(session);
        ReflectionTestUtils.setField(entity, "id", 7L);
        when(repository.findByIdAndHostUserId(7, HOST)).thenReturn(Optional.of(entity));

        assertEquals(Optional.of(session.withId(7)), adapter.findByIdAndHostId(7, HOST));
        assertEquals(Optional.empty(), adapter.findByIdAndHostId(7, OTHER_HOST));
    }

    @Test
    void rejectsAMissingRepository() {
        assertThrows(IllegalArgumentException.class, () -> new JpaGameSessionPersistenceAdapter(null, participants));
        assertThrows(IllegalArgumentException.class, () -> new JpaGameSessionPersistenceAdapter(repository, null));
    }
}
