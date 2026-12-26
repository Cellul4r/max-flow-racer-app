package io.github.cellul4r.max_flow_racer.livesession.domain.results;

import java.time.Instant;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptStatus;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundEndReason;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundEnding;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.SessionRound;

/**
 * The results of one ended round, one line per active player, best first
 * (FR-046, FR-077 to FR-080, FR-084). Ending a round (LS-4f) writes these
 * statuses and points, and the results pages (LS-4g) show them.
 *
 * <p>A player who did not finish, or never acted, is closed for the round's
 * end reason with 0 points: TIMEOUT when time ran out, ENDED_BY_HOST when the
 * host ended it. Every line keeps the attempt's wrong final answers, 0
 * without an attempt. Finishers come first, more points first, and equal points go
 * to the earlier server finish. Players with the same points and the same
 * finish, or both without one, share a rank and stay in join order (owner,
 * 2026-12-15).
 */
public record RoundResults(int roundNumber, List<PlayerRoundResult> rows) {

    public RoundResults {
        if (roundNumber < 1) {
            throw new IllegalArgumentException("Round number must be at least 1");
        }
        if (rows == null || rows.stream().anyMatch(line -> line == null)) {
            throw new IllegalArgumentException("Result lines must not be null");
        }
        requireEachPlayerOnce(rows.stream().map(PlayerRoundResult::participantId).toList());
        rows = List.copyOf(rows);
    }

    /**
     * Closes, scores, and ranks an ended round.
     *
     * @param activePlayerIds the game's active players in join order; attempts of anyone else are left out
     */
    public static RoundResults of(SessionRound endedRound, boolean penaltiesEnabled, List<Long> activePlayerIds,
            List<AttemptSummary> attempts) {
        RoundEnding ending = requireEnded(endedRound);
        requireEachPlayerOnce(requireNonNull(activePlayerIds));
        Map<Long, AttemptSummary> attemptByPlayer = byPlayer(requireNonNull(attempts));
        List<UnrankedLine> lines = activePlayerIds.stream()
                .map(player -> lineFor(player, attemptByPlayer.get(player), endedRound, ending, penaltiesEnabled))
                .toList();
        return new RoundResults(endedRound.roundNumber(), ranked(lines));
    }

    /**
     * The live board of a running round (FR-081, LS-6d): finishers scored now
     * with the same rule the round's end will use, so their points never
     * change; everyone else, still solving or yet to act, is SOLVING with 0
     * points and shares the last rank in join order.
     *
     * @param activePlayerIds the game's active players in join order; attempts of anyone else are left out
     */
    public static RoundResults running(SessionRound runningRound, boolean penaltiesEnabled,
            List<Long> activePlayerIds, List<AttemptSummary> attempts) {
        if (runningRound == null || !runningRound.isRunning()) {
            throw new IllegalArgumentException("Only a running round has a live board");
        }
        requireEachPlayerOnce(requireNonNull(activePlayerIds));
        Map<Long, AttemptSummary> attemptByPlayer = byPlayer(requireNonNull(attempts));
        Instant deadline = runningRound.timing().orElseThrow().deadlineAt();
        List<UnrankedLine> lines = activePlayerIds.stream()
                .map(player -> liveLineFor(player, attemptByPlayer.get(player), runningRound, deadline,
                        penaltiesEnabled))
                .toList();
        return new RoundResults(runningRound.roundNumber(), ranked(lines));
    }

    /**
     * True when the round can end as ALL_FINISHED (FR-044): there is at least
     * one active player, and every one of them has a verified finish. A
     * player still solving or with no attempt yet keeps the round running,
     * connected or not; finishes of anyone else do not count.
     *
     * @param activePlayerIds the game's active players
     */
    public static boolean everyoneFinished(List<Long> activePlayerIds, List<AttemptSummary> attempts) {
        requireEachPlayerOnce(requireNonNull(activePlayerIds));
        Map<Long, AttemptSummary> attemptByPlayer = byPlayer(requireNonNull(attempts));
        return !activePlayerIds.isEmpty() && activePlayerIds.stream()
                .map(attemptByPlayer::get)
                .allMatch(attempt -> attempt != null && attempt.status() == AttemptStatus.VERIFIED_FINISHED);
    }

    /** A line scored but not yet ranked. */
    private record UnrankedLine(long participantId, AttemptStatus status, int points, Optional<Instant> finishedAt,
            int incorrectFinalSubmissions) {

        /** Best first: finishers, then more points, then the earlier finish. A stable sort keeps join order. */
        static final Comparator<UnrankedLine> BEST_FIRST = Comparator
                .comparing(UnrankedLine::finished).reversed()
                .thenComparing(Comparator.comparingInt(UnrankedLine::points).reversed())
                .thenComparing(line -> line.finishedAt().orElse(Instant.MAX));

        boolean finished() {
            return status == AttemptStatus.VERIFIED_FINISHED;
        }

        /** Same points and the same finish, or both without one. */
        boolean tiedWith(UnrankedLine other) {
            return points == other.points && finishedAt.equals(other.finishedAt);
        }

        PlayerRoundResult withRank(int rank) {
            return new PlayerRoundResult(participantId, status, points, finishedAt, incorrectFinalSubmissions, rank);
        }
    }

    private static RoundEnding requireEnded(SessionRound round) {
        if (round == null) {
            throw new IllegalArgumentException("Round must not be null");
        }
        return round.ending()
                .orElseThrow(() -> new IllegalArgumentException("Round " + round.roundNumber() + " has not ended"));
    }

    private static Map<Long, AttemptSummary> byPlayer(List<AttemptSummary> attempts) {
        requireEachPlayerOnce(attempts.stream().map(AttemptSummary::participantId).toList());
        return attempts.stream().collect(Collectors.toMap(AttemptSummary::participantId, Function.identity()));
    }

    /** A finisher is scored; anyone else is closed for the round's end reason with 0 points. */
    private static UnrankedLine lineFor(long player, AttemptSummary attempt, SessionRound round, RoundEnding ending,
            boolean penaltiesEnabled) {
        if (attempt != null && attempt.status() == AttemptStatus.VERIFIED_FINISHED) {
            return scored(attempt, round, ending.endedAt(), penaltiesEnabled);
        }
        AttemptStatus closedAs = closingStatus(ending.reason());
        if (attempt != null && attempt.status() != AttemptStatus.SOLVING && attempt.status() != closedAs) {
            throw new IllegalArgumentException("Player " + player + "'s attempt was closed as " + attempt.status()
                    + " in a round that ended for " + ending.reason());
        }
        int incorrectFinals = attempt == null ? 0 : attempt.incorrectFinalSubmissions();
        return new UnrankedLine(player, closedAs, 0, Optional.empty(), incorrectFinals);
    }

    /** A running round's line: a finisher is scored; anyone else is still racing. */
    private static UnrankedLine liveLineFor(long player, AttemptSummary attempt, SessionRound round,
            Instant deadline, boolean penaltiesEnabled) {
        if (attempt == null) {
            return new UnrankedLine(player, AttemptStatus.SOLVING, 0, Optional.empty(), 0);
        }
        return switch (attempt.status()) {
            case VERIFIED_FINISHED -> scored(attempt, round, deadline, penaltiesEnabled);
            case SOLVING -> new UnrankedLine(player, AttemptStatus.SOLVING, 0, Optional.empty(),
                    attempt.incorrectFinalSubmissions());
            default -> throw new IllegalArgumentException("Player " + player + "'s attempt was closed as "
                    + attempt.status() + " in a round still running");
        };
    }

    /** @param latest when the finish must have happened by: the round's end, or its deadline while it runs */
    private static UnrankedLine scored(AttemptSummary attempt, SessionRound round, Instant latest,
            boolean penaltiesEnabled) {
        Instant finishedAt = attempt.finishedAt().orElseThrow();
        if (finishedAt.isAfter(latest)) {
            throw new IllegalArgumentException("Player " + attempt.participantId() + " finished after the round ended");
        }
        int points = RoundScoring.points(round.timing().orElseThrow(), finishedAt,
                attempt.incorrectFinalSubmissions(), penaltiesEnabled);
        return new UnrankedLine(attempt.participantId(), attempt.status(), points, attempt.finishedAt(),
                attempt.incorrectFinalSubmissions());
    }

    /** How an unfinished attempt closes; a round where everyone finished has none. */
    private static AttemptStatus closingStatus(RoundEndReason reason) {
        return switch (reason) {
            case TIME_UP -> AttemptStatus.TIMEOUT;
            case HOST -> AttemptStatus.ENDED_BY_HOST;
            case ALL_FINISHED -> throw new IllegalArgumentException(
                    "A round that ended with everyone finished cannot have an unfinished player");
        };
    }

    private static List<PlayerRoundResult> ranked(List<UnrankedLine> lines) {
        List<UnrankedLine> sorted = lines.stream().sorted(UnrankedLine.BEST_FIRST).toList();
        List<Integer> ranks = SharedRanking.ranks(sorted, UnrankedLine::tiedWith);
        return IntStream.range(0, sorted.size())
                .mapToObj(place -> sorted.get(place).withRank(ranks.get(place)))
                .toList();
    }

    private static <T> List<T> requireNonNull(List<T> values) {
        if (values == null || values.stream().anyMatch(value -> value == null)) {
            throw new IllegalArgumentException("Players and attempts must not be null");
        }
        return values;
    }

    private static void requireEachPlayerOnce(List<Long> playerIds) {
        if (new HashSet<>(playerIds).size() != playerIds.size()) {
            throw new IllegalArgumentException("Each player may appear only once");
        }
    }
}
