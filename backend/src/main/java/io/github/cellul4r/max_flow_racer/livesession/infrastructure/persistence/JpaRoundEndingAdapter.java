package io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

import org.springframework.transaction.annotation.Transactional;

import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.AttemptClosing;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.RoundAttemptsGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.EndGameGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.EndedGame;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.round.EndRoundGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.round.RoundControlResult;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.round.RoundPlace;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.round.RoundPlaceGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.round.RoundTimerGateway;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.SessionState;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.AttemptSummary;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.RoundResults;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundControlRefusal;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundEndReason;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.SessionRound;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.entity.GameSessionEntity;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.entity.ParticipantEntity;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.entity.SessionRoundEntity;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.repository.GameSessionJpaRepository;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.repository.ParticipantJpaRepository;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.repository.SessionRoundJpaRepository;

/**
 * The one way a round ends, for the host's button, the deadline job, and
 * the last verified finish (FR-043 to FR-048). Each runs in one transaction
 * and follows the join's pattern: lock, ask the domain, write.
 *
 * <ol>
 * <li>Lock the game's row, so ends, starts, and joins of one game take turns
 * and whichever end comes second finds the round ended.</li>
 * <li>Shut the round's door: lock the round's row, which waits for the
 * attempt saves already inside (they hold it shared, see
 * {@code JpaRoundDoorAdapter}); saves arriving later find the round ended.</li>
 * <li>Only then read the attempts, so a finish saved just before is seen.</li>
 * <li>Ask the domain: {@code GameSession#endRound} and {@link RoundResults}.</li>
 * <li>Write the round, the game, and every attempt's closing in one commit.</li>
 * </ol>
 *
 * <p>Locks are always taken game first, then round. Starts take only the
 * game, and saves only the round, so no two transactions wait for each other
 * in a circle.
 *
 * <p>The host's end of the whole game (LS-8d) goes the same way: it ends the
 * running round, if there is one, and closes the game in the same commit.
 *
 * <p>Not component-scanned: {@code LiveSessionConfiguration} registers it as
 * the single {@code EndRoundGateway}, {@code EndGameGateway}, and
 * {@code RoundTimerGateway} bean, like every adapter in this project.
 */
public class JpaRoundEndingAdapter implements EndRoundGateway, EndGameGateway, RoundTimerGateway, RoundPlaceGateway {

    private final GameSessionJpaRepository sessions;
    private final SessionRoundJpaRepository rounds;
    private final ParticipantJpaRepository participants;
    private final RoundAttemptsGateway attempts;

    public JpaRoundEndingAdapter(GameSessionJpaRepository sessions, SessionRoundJpaRepository rounds,
            ParticipantJpaRepository participants, RoundAttemptsGateway attempts) {
        if (sessions == null || rounds == null || participants == null || attempts == null) {
            throw new IllegalArgumentException("Round ending dependencies must not be null");
        }
        this.sessions = sessions;
        this.rounds = rounds;
        this.participants = participants;
        this.attempts = attempts;
    }

    /** A plain read; the place of a round never changes. */
    @Override
    public Optional<RoundPlace> findPlace(long roundId) {
        return rounds.findPlaceById(roundId);
    }

    @Override
    @Transactional
    public RoundControlResult endByHost(long sessionId, long hostId, int roundNumber, Instant now) {
        Optional<GameSessionEntity> locked = sessions.findLockedByIdAndHostUserId(sessionId, hostId);
        if (locked.isEmpty()) {
            return new RoundControlResult.NoSession();
        }
        GameSessionEntity entity = locked.get();
        GameSession game = GameSessionEntityMapper.toDomain(entity);
        Optional<RoundControlRefusal> refusal = game.refusalToEnd(roundNumber);
        if (refusal.isPresent()) {
            return new RoundControlResult.Refused(refusal.get());
        }
        ShutRound shut = shutTheDoor(entity, roundNumber);
        return new RoundControlResult.Done(end(game, entity, shut, RoundEndReason.HOST, now));
    }

    @Override
    @Transactional
    public Optional<EndedGame> endGameByHost(long sessionId, long hostId, Instant now) {
        return sessions.findLockedByIdAndHostUserId(sessionId, hostId).map(entity -> endGame(entity, now));
    }

    /** Ends the running round first, if there is one; after the last round nothing is left to close. */
    private EndedGame endGame(GameSessionEntity entity, Instant now) {
        GameSession game = GameSessionEntityMapper.toDomain(entity);
        OptionalInt running = game.rounds().stream()
                .filter(SessionRound::isRunning)
                .mapToInt(SessionRound::roundNumber)
                .findFirst();
        if (running.isPresent()) {
            game = end(game, entity, shutTheDoor(entity, running.getAsInt()), RoundEndReason.HOST, now);
        }
        if (game.state() == SessionState.FINISHED) {
            return new EndedGame(game, running, false);
        }
        GameSession closed = game.closeByHost(now);
        GameSessionEntityMapper.writeProgress(closed, entity);
        return new EndedGame(closed, running, true);
    }

    @Override
    @Transactional
    public boolean endIfOverdue(long sessionId, int roundNumber, Instant now) {
        Optional<GameSessionEntity> locked = sessions.findLockedById(sessionId);
        if (locked.isEmpty()) {
            return false;
        }
        GameSessionEntity entity = locked.get();
        GameSession game = GameSessionEntityMapper.toDomain(entity);
        if (!roundOf(game, roundNumber).map(round -> round.isOverdueAt(now)).orElse(false)) {
            return false;
        }
        end(game, entity, shutTheDoor(entity, roundNumber), RoundEndReason.TIME_UP, now);
        return true;
    }

    @Override
    @Transactional
    public Optional<RoundPlace> endIfAllFinished(long roundId, Instant now) {
        Optional<RoundPlace> place = rounds.findPlaceById(roundId);
        if (place.isEmpty()) {
            return Optional.empty();
        }
        int roundNumber = place.get().roundNumber();
        GameSessionEntity entity = sessions.findLockedById(place.get().sessionId()).orElseThrow();
        GameSession game = GameSessionEntityMapper.toDomain(entity);
        if (!roundOf(game, roundNumber).map(SessionRound::isRunning).orElse(false)) {
            return Optional.empty();
        }
        ShutRound shut = shutTheDoor(entity, roundNumber);
        if (!RoundResults.everyoneFinished(shut.players(), shut.attempts())) {
            return Optional.empty();
        }
        end(game, entity, shut, RoundEndReason.ALL_FINISHED, now);
        return place;
    }

    @Override
    @Transactional(readOnly = true)
    public List<RoundPlace> findOverdueRounds(Instant now) {
        return rounds.findOverdue(now);
    }

    @Override
    @Transactional
    public int activateStartedRounds(Instant now) {
        return rounds.activateStarted(now);
    }

    /** The round with its door shut, its game's active players in join order, and their attempts. */
    private record ShutRound(long roundId, int roundNumber, List<Long> players, List<AttemptSummary> attempts) {

        /** Who has an attempt row to close; players who never acted have none. */
        Set<Long> playersWithAttempts() {
            return Set.copyOf(attempts.stream().map(AttemptSummary::participantId).toList());
        }
    }

    private ShutRound shutTheDoor(GameSessionEntity game, int roundNumber) {
        SessionRoundEntity round = game.getRounds().stream()
                .filter(row -> row.getRoundNumber() == roundNumber)
                .findFirst()
                .orElseThrow();
        rounds.findLockedById(round.getId());
        List<Long> players = participants.findBySessionIdAndRemovedAtIsNullOrderByJoinedAtAscIdAsc(game.getId())
                .stream()
                .map(ParticipantEntity::getId)
                .toList();
        return new ShutRound(round.getId(), roundNumber, players, AttemptSummaries.inRound(attempts, round.getId()));
    }

    /** Ends the round in the domain, scores it, and writes the round, the game, and the attempts. */
    private GameSession end(GameSession game, GameSessionEntity entity, ShutRound shut, RoundEndReason reason,
            Instant now) {
        GameSession ended = game.endRound(shut.roundNumber(), reason, now);
        RoundResults results = RoundResults.of(roundOf(ended, shut.roundNumber()).orElseThrow(),
                game.settings().penaltiesEnabled(), shut.players(), shut.attempts());
        Set<Long> withAttempts = shut.playersWithAttempts();
        List<AttemptClosing> closings = results.rows().stream()
                .filter(row -> withAttempts.contains(row.participantId()))
                .map(row -> new AttemptClosing(row.participantId(), row.status(), row.points()))
                .toList();
        attempts.close(shut.roundId(), closings, now);
        GameSessionEntityMapper.writeProgress(ended, entity);
        return ended;
    }

    private static Optional<SessionRound> roundOf(GameSession game, int roundNumber) {
        return game.rounds().stream().filter(round -> round.roundNumber() == roundNumber).findFirst();
    }
}
