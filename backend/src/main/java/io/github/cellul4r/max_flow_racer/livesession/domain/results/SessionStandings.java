package io.github.cellul4r.max_flow_racer.livesession.domain.results;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * The game's standings: each active player's points added up over the ended
 * rounds (FR-082), most points first. Equal totals share a rank and stay in
 * join order (owner, 2026-12-15).
 */
public record SessionStandings(List<PlayerStanding> rows) {

    public SessionStandings {
        if (rows == null || rows.stream().anyMatch(line -> line == null)) {
            throw new IllegalArgumentException("Standing lines must not be null");
        }
        requireEachOnce(rows.stream().map(PlayerStanding::participantId).toList(), "player");
        rows = List.copyOf(rows);
    }

    /**
     * Adds up the ended rounds' results.
     *
     * @param activePlayerIds the game's active players in join order; anyone else is left out
     */
    public static SessionStandings of(List<Long> activePlayerIds, List<RoundResults> endedRounds) {
        requireNonNull(activePlayerIds);
        requireNonNull(endedRounds);
        requireEachOnce(activePlayerIds, "player");
        requireEachOnce(endedRounds.stream().map(RoundResults::roundNumber).toList(), "round");
        Map<Long, Integer> totals = totalsByPlayer(endedRounds);
        List<Long> sorted = activePlayerIds.stream()
                .sorted((first, second) -> Integer.compare(totalOf(totals, second), totalOf(totals, first)))
                .toList();
        List<Integer> ranks = SharedRanking.ranks(sorted,
                (first, second) -> totalOf(totals, first) == totalOf(totals, second));
        return new SessionStandings(IntStream.range(0, sorted.size())
                .mapToObj(place -> new PlayerStanding(sorted.get(place), totalOf(totals, sorted.get(place)),
                        ranks.get(place)))
                .toList());
    }

    private static Map<Long, Integer> totalsByPlayer(List<RoundResults> endedRounds) {
        return endedRounds.stream()
                .flatMap(round -> round.rows().stream())
                .collect(Collectors.groupingBy(PlayerRoundResult::participantId,
                        Collectors.summingInt(PlayerRoundResult::points)));
    }

    /** A player missing from every round has 0. */
    private static int totalOf(Map<Long, Integer> totals, long player) {
        return totals.getOrDefault(player, 0);
    }

    private static void requireNonNull(List<?> values) {
        if (values == null || values.stream().anyMatch(value -> value == null)) {
            throw new IllegalArgumentException("Players and rounds must not be null");
        }
    }

    private static void requireEachOnce(List<?> values, String what) {
        if (new HashSet<>(values).size() != values.size()) {
            throw new IllegalArgumentException("Each " + what + " may appear only once");
        }
    }
}
