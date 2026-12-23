package io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence;

import static io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.SessionPersistenceFixtures.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.OptionalLong;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameEndReason;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.HostAbsence;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.NewGameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.SessionState;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundEndReason;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundState;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.SessionRound;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.entity.GameSessionEntity;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.entity.SessionRoundEntity;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.Difficulty;

/**
 * Pure mapping between the domain and the entities, without a database. The
 * database assigns IDs, so tests that need one set it the way Hibernate would.
 */
class GameSessionEntityMapperTest {
    /** Round 1 (5 minutes) started by the host. */
    private static final Instant WHISTLE = Instant.parse("2026-12-07T10:00:00Z");
    private static final Instant GO = WHISTLE.plusSeconds(5);
    private static final Instant DEADLINE = GO.plusSeconds(300);
    /** The host's last connection closes during round 1; the game closes once the 7 minutes have passed. */
    private static final Instant HOST_LEFT = WHISTLE.plusSeconds(60);
    private static final Instant CLOSED = HOST_LEFT.plusSeconds(7 * 60);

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
        var entity = entity(5L, SessionState.BETWEEN_ROUNDS);
        entity.addRound(1, 41, 5, RoundState.PENDING);
        entity.addRound(2, 42, 10, RoundState.PENDING);

        GameSession session = GameSessionEntityMapper.toDomain(entity);

        assertEquals(SessionState.BETWEEN_ROUNDS, session.state());
        assertEquals(List.of(SessionRound.pending(1, 41, 5), SessionRound.pending(2, 42, 10)), session.rounds());
    }

    @Test
    void writingARunningRoundBackStoresItsTimesAndLoadsTheSameGame() {
        GameSessionEntity entity = savedEntity(41, 42);
        GameSession started = GameSessionEntityMapper.toDomain(entity).startRound(1, 3, WHISTLE);

        GameSessionEntityMapper.writeProgress(started, entity);

        SessionRoundEntity round = entity.getRounds().get(0);
        assertEquals(RoundState.COUNTDOWN, round.getState());
        assertEquals(List.of(WHISTLE, GO, DEADLINE), List.of(round.getCountdownStartedAt(), round.getStartedAt(),
                round.getDeadlineAt()));
        assertNull(round.getEndedAt());
        assertNull(round.getEndReason());
        assertEquals(SessionState.IN_ROUND, entity.getState());
        assertNull(entity.getEndedAt());
        assertEquals(started, GameSessionEntityMapper.toDomain(entity));
    }

    @Test
    void writingAnEndedRoundBackStoresItsEndAndLoadsTheSameGame() {
        GameSessionEntity entity = savedEntity(41, 42);
        GameSession betweenRounds = GameSessionEntityMapper.toDomain(entity).startRound(1, 3, WHISTLE)
                .endRound(1, RoundEndReason.HOST, GO.plusSeconds(60));

        GameSessionEntityMapper.writeProgress(betweenRounds, entity);

        SessionRoundEntity round = entity.getRounds().get(0);
        assertEquals(RoundState.ENDED, round.getState());
        assertEquals(GO.plusSeconds(60), round.getEndedAt());
        assertEquals(RoundEndReason.HOST, round.getEndReason());
        assertEquals(RoundState.PENDING, entity.getRounds().get(1).getState());
        assertEquals(SessionState.BETWEEN_ROUNDS, entity.getState());
        assertEquals(betweenRounds, GameSessionEntityMapper.toDomain(entity));
    }

    @Test
    void writingAFinishedGameBackStoresWhenItEnded() {
        GameSessionEntity entity = savedEntity(41);
        GameSession finished = GameSessionEntityMapper.toDomain(entity).startRound(1, 3, WHISTLE)
                .endRound(1, RoundEndReason.TIME_UP, DEADLINE);

        GameSessionEntityMapper.writeProgress(finished, entity);

        assertEquals(SessionState.FINISHED, entity.getState());
        assertEquals(DEADLINE, entity.getEndedAt());
        assertEquals(finished, GameSessionEntityMapper.toDomain(entity));
    }

    @Test
    void writingAFinishedGameBackStoresThatItCompleted() {
        GameSessionEntity entity = savedEntity(41);
        GameSession finished = GameSessionEntityMapper.toDomain(entity).startRound(1, 3, WHISTLE)
                .endRound(1, RoundEndReason.TIME_UP, DEADLINE);

        GameSessionEntityMapper.writeProgress(finished, entity);

        assertEquals(GameEndReason.COMPLETED, entity.getEndReason());
    }

    @Test
    void aNewGameStoresItsHostAsAwaySinceTheLaunchAndNoEndReason() {
        GameSessionEntity entity = savedEntity(41, 42);

        assertEquals(NOW, entity.getHostDisconnectedAt());
        assertNull(entity.getEndedAt());
        assertNull(entity.getEndReason());
        assertEquals(HostAbsence.since(NOW), GameSessionEntityMapper.toDomain(entity).hostAbsence());
    }

    @Test
    void writingBackAHostWhoLeftStoresWhenAndLoadsTheSameGame() {
        GameSessionEntity entity = savedEntity(41, 42);
        GameSession away = GameSessionEntityMapper.toDomain(entity).hostReturned().startRound(1, 3, WHISTLE)
                .hostLeft(HOST_LEFT);

        GameSessionEntityMapper.writeProgress(away, entity);

        assertEquals(HOST_LEFT, entity.getHostDisconnectedAt());
        assertNull(entity.getEndReason());
        assertEquals(away, GameSessionEntityMapper.toDomain(entity));
    }

    @Test
    void writingBackAHostWhoReturnedClearsTheirAbsence() {
        GameSessionEntity entity = savedEntity(41, 42);
        GameSession away = GameSessionEntityMapper.toDomain(entity).hostReturned().hostLeft(HOST_LEFT);
        GameSessionEntityMapper.writeProgress(away, entity);

        GameSessionEntityMapper.writeProgress(away.hostReturned(), entity);

        assertNull(entity.getHostDisconnectedAt());
        assertEquals(away.hostReturned(), GameSessionEntityMapper.toDomain(entity));
    }

    @Test
    void writingBackAClosedGameStoresHostLeftAndWhenItClosed() {
        GameSessionEntity entity = savedEntity(41, 42);
        GameSession closed = GameSessionEntityMapper.toDomain(entity).startRound(1, 3, WHISTLE)
                .endRound(1, RoundEndReason.TIME_UP, DEADLINE)
                .hostReturned()
                .hostLeft(HOST_LEFT)
                .closeForAbsentHost(CLOSED);

        GameSessionEntityMapper.writeProgress(closed, entity);

        assertEquals(SessionState.FINISHED, entity.getState());
        assertEquals(CLOSED, entity.getEndedAt());
        assertEquals(GameEndReason.HOST_LEFT, entity.getEndReason());
        assertEquals(HOST_LEFT, entity.getHostDisconnectedAt());
        assertEquals(closed, GameSessionEntityMapper.toDomain(entity));
    }

    /** Each reason comes back as it was stored; it can't be worked out from the rounds (LS-8b). */
    @Test
    void writingBackAGameTheHostEndedOrNobodyPlayedStoresThatReason() {
        Instant muchLater = DEADLINE.plus(GameSession.IDLE_LIMIT);
        GameSessionEntity ended = savedEntity(41, 42);
        GameSession endedByHost = GameSessionEntityMapper.toDomain(ended).closeByHost(CLOSED);
        GameSessionEntityMapper.writeProgress(endedByHost, ended);
        GameSessionEntity forgotten = savedEntity(41, 42);
        GameSession openTooLong = GameSessionEntityMapper.toDomain(forgotten).startRound(1, 3, WHISTLE)
                .endRound(1, RoundEndReason.TIME_UP, DEADLINE)
                .closeAfterTooLong(muchLater);
        GameSessionEntityMapper.writeProgress(openTooLong, forgotten);

        assertEquals(GameEndReason.ENDED_BY_HOST, ended.getEndReason());
        assertEquals(CLOSED, ended.getEndedAt());
        assertEquals(endedByHost, GameSessionEntityMapper.toDomain(ended));
        assertEquals(GameEndReason.OPEN_TOO_LONG, forgotten.getEndReason());
        assertEquals(muchLater, forgotten.getEndedAt());
        assertEquals(openTooLong, GameSessionEntityMapper.toDomain(forgotten));
    }

    @Test
    void aStoredReasonThatContradictsTheRoundsIsRefusedOnLoad() {
        GameSessionEntity playedEveryRound = savedEntity(41);
        GameSession finished = GameSessionEntityMapper.toDomain(playedEveryRound).startRound(1, 3, WHISTLE)
                .endRound(1, RoundEndReason.TIME_UP, DEADLINE);
        GameSessionEntityMapper.writeProgress(finished, playedEveryRound);
        playedEveryRound.recordProgress(SessionState.FINISHED, DEADLINE, GameEndReason.HOST_LEFT, WHISTLE);

        GameSessionEntity unplayedRounds = savedEntity(41, 42);
        unplayedRounds.recordProgress(SessionState.FINISHED, CLOSED, GameEndReason.COMPLETED, null);

        assertThrows(IllegalArgumentException.class, () -> GameSessionEntityMapper.toDomain(playedEveryRound));
        assertThrows(IllegalArgumentException.class, () -> GameSessionEntityMapper.toDomain(unplayedRounds));
    }

    @Test
    void writingBackKeepsTheFrozenValues() {
        GameSessionEntity entity = savedEntity(41, 42);
        GameSession before = GameSessionEntityMapper.toDomain(entity);

        GameSessionEntityMapper.writeProgress(before.startRound(1, 3, WHISTLE), entity);

        assertEquals(List.of(List.of(1, 41L, 5, RoundState.COUNTDOWN), List.of(2, 42L, 10, RoundState.PENDING)),
                entity.getRounds().stream().map(GameSessionEntityMapperTest::values).toList());
        assertEquals(before.settings(), GameSessionEntityMapper.toDomain(entity).settings());
        assertEquals(before.joinCode(), GameSessionEntityMapper.toDomain(entity).joinCode());
    }

    @Test
    void writingBackAnotherGameIsRefused() {
        GameSessionEntity entity = savedEntity(41, 42);
        GameSession otherId = GameSessionEntityMapper.toDomain(withId(GameSessionEntityMapper.toEntity(
                launched(5, "482915", 41, 42)), 8));
        GameSession otherRounds = GameSessionEntityMapper.toDomain(savedEntity(41));

        assertThrows(IllegalArgumentException.class, () -> GameSessionEntityMapper.writeProgress(otherId, entity));
        assertThrows(IllegalArgumentException.class,
                () -> GameSessionEntityMapper.writeProgress(otherRounds, entity));
    }

    /** A launched game as it is loaded: ID 7, round n using the given problem for 5 * n minutes. */
    private static GameSessionEntity savedEntity(long... problemIds) {
        return withId(GameSessionEntityMapper.toEntity(launched(5, "482915", problemIds)), 7);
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
