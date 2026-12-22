package io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence;

import static io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.SessionPersistenceFixtures.NOW;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.JoinResult;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.JoinCode;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.SessionState;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Avatar;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.JoinRefusal;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.NewParticipant;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Nickname;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.SeatTokenDigest;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.entity.GameSessionEntity;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.entity.ParticipantEntity;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.repository.GameSessionJpaRepository;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.repository.ParticipantJpaRepository;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.Difficulty;

/**
 * The adapter's own decisions, with Spring Data replaced by mocks: which
 * query it uses and when it writes. Real SQL, locks, and transactions are
 * covered by JpaParticipantPersistenceAdapterTest.
 */
class JpaParticipantPersistenceAdapterUnitTest {
    private static final JoinCode PIN = new JoinCode("482915");
    private static final long SESSION = 5;

    private final ParticipantJpaRepository participants = mock(ParticipantJpaRepository.class);
    private final GameSessionJpaRepository sessions = mock(GameSessionJpaRepository.class);
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final JpaParticipantPersistenceAdapter adapter = new JpaParticipantPersistenceAdapter(participants,
            sessions, clock);
    private final NewParticipant alex = new NewParticipant(new Nickname("Alex"), Avatar.STAR,
            new SeatTokenDigest("ab".repeat(32)), NOW);

    @Test
    void aJoinWithNoOpenSessionNeverTouchesTheSeats() {
        when(sessions.findLockedByJoinCodeAndStateNot("482915", SessionState.FINISHED)).thenReturn(Optional.empty());

        assertEquals(new JoinResult.NoOpenSession(), adapter.join(PIN, alex));
        verifyNoInteractions(participants);
    }

    @Test
    void aRefusedJoinSavesNothing() {
        when(sessions.findLockedByJoinCodeAndStateNot("482915", SessionState.FINISHED))
                .thenReturn(Optional.of(session(SessionState.IN_ROUND)));

        assertEquals(new JoinResult.Refused(JoinRefusal.ALREADY_STARTED), adapter.join(PIN, alex));
        verify(participants, never()).saveAndFlush(any());
    }

    @Test
    void anAllowedJoinSavesTheSeatInTheLockedSession() {
        when(sessions.findLockedByJoinCodeAndStateNot("482915", SessionState.FINISHED))
                .thenReturn(Optional.of(session(SessionState.LOBBY)));
        when(participants.findBySessionIdAndRemovedAtIsNullOrderByJoinedAtAscIdAsc(SESSION)).thenReturn(List.of());
        when(participants.saveAndFlush(any())).thenAnswer(call -> {
            ParticipantEntity entity = call.getArgument(0);
            ReflectionTestUtils.setField(entity, "id", 7L);
            return entity;
        });

        assertEquals(new JoinResult.Joined(alex.withIds(7, SESSION)), adapter.join(PIN, alex));
        var saved = ArgumentCaptor.forClass(ParticipantEntity.class);
        verify(participants).saveAndFlush(saved.capture());
        assertEquals(SESSION, saved.getValue().getSessionId());
    }

    @Test
    void checkingTheDoorIsAPlainReadWithoutTheLock() {
        when(sessions.findByJoinCodeAndStateNot("482915", SessionState.FINISHED))
                .thenReturn(Optional.of(session(SessionState.LOBBY)));

        assertEquals(SESSION, adapter.findOpenLobby(PIN).orElseThrow().sessionId());
        verify(sessions, never()).findLockedByJoinCodeAndStateNot(any(), any());
    }

    @Test
    void rejectsMissingDependencies() {
        assertThrows(IllegalArgumentException.class,
                () -> new JpaParticipantPersistenceAdapter(null, sessions, clock));
        assertThrows(IllegalArgumentException.class,
                () -> new JpaParticipantPersistenceAdapter(participants, null, clock));
        assertThrows(IllegalArgumentException.class,
                () -> new JpaParticipantPersistenceAdapter(participants, sessions, null));
    }

    private static GameSessionEntity session(SessionState state) {
        var entity = new GameSessionEntity(42, null, "482915", "Friday race", null, Difficulty.MEDIUM,
                GameMode.CHALLENGE, true, false, state, NOW);
        ReflectionTestUtils.setField(entity, "id", SESSION);
        return entity;
    }
}
