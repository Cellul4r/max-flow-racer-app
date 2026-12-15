package io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence;

import static io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.SessionPersistenceFixtures.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.OptionalLong;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.livesession.domain.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.NewGameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.RoundState;
import io.github.cellul4r.max_flow_racer.livesession.domain.SessionRound;
import io.github.cellul4r.max_flow_racer.livesession.domain.SessionState;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.entity.GameSessionEntity;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.entity.SessionRoundEntity;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.Difficulty;

/**
 * Pure mapping between the domain and the entities, without a database. The
 * database assigns IDs, so tests that need one set it the way Hibernate would.
 */
class GameSessionEntityMapperTest {

    @Test
    void toEntityCopiesEveryValueKeepsTheCodeAsTextAndOpensTheLobby() {
        NewGameSession session = launched(5, "012345", 41, 42);

        GameSessionEntity entity = GameSessionEntityMapper.toEntity(session);

        assertEquals(HOST, entity.getHostUserId());
        assertEquals(5L, entity.getSourceConfigurationId());
        assertEquals("012345", entity.getJoinCode());
        assertEquals("Friday race", entity.getTitle());
        assertEquals("Rounds before lunch", entity.getDescription());
        assertEquals(Difficulty.MEDIUM, entity.getDifficulty());
        assertEquals(GameMode.CHALLENGE, entity.getMode());
        assertTrue(entity.isPenaltiesEnabled());
        assertFalse(entity.isSpectatingEnabled());
        assertEquals(SessionState.LOBBY, entity.getState());
        assertEquals(NOW, entity.getLaunchedAt());
        assertEquals(List.of(List.of(1, 41L, 5, RoundState.PENDING), List.of(2, 42L, 10, RoundState.PENDING)),
                entity.getRounds().stream().map(GameSessionEntityMapperTest::values).toList());
        entity.getRounds().forEach(round -> assertSame(entity, round.getSession()));
    }

    @Test
    void savingAndLoadingGivesBackTheSavedSession() {
        NewGameSession session = launched(5, "012345", 41, 42, 43);
        GameSessionEntity entity = GameSessionEntityMapper.toEntity(session);
        withId(entity, 7);

        assertEquals(session.withId(7), GameSessionEntityMapper.toDomain(entity));
    }

    @Test
    void toDomainOrdersTheRoundsByNumber() {
        var entity = entity(5L, SessionState.LOBBY);
        entity.addRound(2, 42, 10, RoundState.PENDING);
        entity.addRound(1, 41, 5, RoundState.PENDING);

        assertEquals(List.of(1, 2), GameSessionEntityMapper.toDomain(entity).rounds().stream()
                .map(SessionRound::roundNumber).toList());
    }

    @Test
    void toDomainShowsADeletedSourceConfigurationAsEmpty() {
        var entity = entity(null, SessionState.LOBBY);
        entity.addRound(1, 41, 5, RoundState.PENDING);

        assertEquals(OptionalLong.empty(), GameSessionEntityMapper.toDomain(entity).sourceConfigurationId());
    }

    @Test
    void toDomainKeepsTheStoredSessionAndRoundStates() {
        // Started and ended rounds need the round time columns, which LS-4d maps.
        var entity = entity(5L, SessionState.BETWEEN_ROUNDS);
        entity.addRound(1, 41, 5, RoundState.PENDING);
        entity.addRound(2, 42, 10, RoundState.PENDING);

        GameSession session = GameSessionEntityMapper.toDomain(entity);

        assertEquals(SessionState.BETWEEN_ROUNDS, session.state());
        assertEquals(List.of(SessionRound.pending(1, 41, 5), SessionRound.pending(2, 42, 10)), session.rounds());
    }

    private static GameSessionEntity entity(Long sourceConfigurationId, SessionState state) {
        var entity = new GameSessionEntity(HOST, sourceConfigurationId, "482915", "Friday race",
                "Rounds before lunch", Difficulty.MEDIUM, GameMode.CHALLENGE, true, false, state, NOW);
        return withId(entity, 7);
    }

    private static GameSessionEntity withId(GameSessionEntity entity, long id) {
        ReflectionTestUtils.setField(entity, "id", id);
        return entity;
    }

    private static List<Object> values(SessionRoundEntity round) {
        return List.of(round.getRoundNumber(), round.getProblemId(), round.getTimeLimitMinutes(), round.getState());
    }
}
