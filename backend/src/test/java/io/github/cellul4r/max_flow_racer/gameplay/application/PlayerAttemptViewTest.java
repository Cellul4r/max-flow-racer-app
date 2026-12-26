package io.github.cellul4r.max_flow_racer.gameplay.application;

import static io.github.cellul4r.max_flow_racer.gameplay.application.AttemptUseCaseFixtures.A;
import static io.github.cellul4r.max_flow_racer.gameplay.domain.GameplayFixtures.network;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptStatus;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history.HistoryEntry;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history.StepId;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.PlayerSnapshot;

/** The reload view is complete and cannot be changed once made. */
class PlayerAttemptViewTest {
    private static final PlayerSnapshot START = PlayerSnapshot.initial(network());
    private static final HistoryEntry FIRST = new HistoryEntry(1, new StepId(1), A, true, false);

    @Test
    void rejectsMissingParts() {
        assertThrows(IllegalArgumentException.class, () -> new PlayerAttemptView(1, AttemptStatus.SOLVING,
                GameMode.GUIDED, null, Optional.empty(), START, List.of(), 0, Optional.empty(), false));
        assertThrows(IllegalArgumentException.class, () -> view(null, GameMode.GUIDED, Optional.empty(), START,
                List.of()));
        assertThrows(IllegalArgumentException.class, () -> view(AttemptStatus.SOLVING, null, Optional.empty(),
                START, List.of()));
        assertThrows(IllegalArgumentException.class, () -> view(AttemptStatus.SOLVING, GameMode.GUIDED, null,
                START, List.of()));
        assertThrows(IllegalArgumentException.class, () -> view(AttemptStatus.SOLVING, GameMode.GUIDED,
                Optional.empty(), null, List.of()));
        assertThrows(IllegalArgumentException.class, () -> view(AttemptStatus.SOLVING, GameMode.GUIDED,
                Optional.empty(), START, null));
        assertThrows(IllegalArgumentException.class, () -> new PlayerAttemptView(1, AttemptStatus.SOLVING,
                GameMode.GUIDED, network(), Optional.empty(), START, List.of(), 0, null, false));
    }

    @Test
    void rejectsANegativeRevisionOrCount() {
        assertThrows(IllegalArgumentException.class, () -> new PlayerAttemptView(-1, AttemptStatus.SOLVING,
                GameMode.GUIDED, network(), Optional.empty(), START, List.of(), 0, Optional.empty(), false));
        assertThrows(IllegalArgumentException.class, () -> new PlayerAttemptView(0, AttemptStatus.SOLVING,
                GameMode.GUIDED, network(), Optional.empty(), START, List.of(), -1, Optional.empty(), false));
    }

    @Test
    void keepsItsOwnCopyOfTheHistory() {
        List<HistoryEntry> history = new ArrayList<>(List.of(FIRST));
        PlayerAttemptView view = view(AttemptStatus.SOLVING, GameMode.GUIDED, Optional.of(new StepId(1)), START,
                history);

        history.clear();

        assertEquals(List.of(FIRST), view.history());
        assertThrows(UnsupportedOperationException.class, () -> view.history().clear());
    }

    private static PlayerAttemptView view(AttemptStatus status, GameMode mode, Optional<StepId> head,
            PlayerSnapshot snapshot, List<HistoryEntry> history) {
        return new PlayerAttemptView(1, status, mode, network(), head, snapshot, history, 0, Optional.empty(),
                false);
    }
}
