package io.github.cellul4r.max_flow_racer.livesession.domain.results;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;

/**
 * Ranks for a list already sorted best first, where tied neighbours share a
 * rank and the next one skips the shared places: 1, 2, 2, 4 (owner,
 * 2026-12-15).
 */
final class SharedRanking {

    private SharedRanking() {
    }

    static <T> List<Integer> ranks(List<T> sorted, BiPredicate<T, T> tied) {
        List<Integer> ranks = new ArrayList<>(sorted.size());
        for (int place = 0; place < sorted.size(); place++) {
            boolean tiedWithPrevious = place > 0 && tied.test(sorted.get(place - 1), sorted.get(place));
            ranks.add(tiedWithPrevious ? ranks.get(place - 1) : place + 1);
        }
        return ranks;
    }
}
