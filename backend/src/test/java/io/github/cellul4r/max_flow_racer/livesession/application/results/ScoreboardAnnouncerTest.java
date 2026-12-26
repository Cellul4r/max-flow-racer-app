package io.github.cellul4r.max_flow_racer.livesession.application.results;

import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.HOST;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.ResultsGame.finished;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.livesession.application.support.RecordingLiveUpdates;
import io.github.cellul4r.max_flow_racer.livesession.application.support.ResultsGame;

/**
 * LS-6d: after a finish, the host hears the round's board, exactly what a
 * reload of the board shows. Announcing never fails the finish.
 */
class ScoreboardAnnouncerTest {
    private final ResultsGame race = new ResultsGame();
    private final RecordingLiveUpdates live = new RecordingLiveUpdates();
    private final ScoreboardAnnouncer announcer = new ScoreboardAnnouncer(race.endedRounds, race.participants, live);

    @Test
    void announcesTheBoardTheHostWouldRead() {
        race.start(1);
        race.endedRounds.attempts(1, finished(race.ana, 45, 0));

        announcer.announce(race.game.id(), 1);

        ScoreboardView expected = new GetScoreboardUseCase(race.endedRounds, race.participants)
                .forHost(HOST, race.game.id(), 1);
        assertEquals(List.of(new RecordingLiveUpdates.ScoreboardChanged(expected)), live.announced());
    }

    @Test
    void aBoardThatCannotBeReadIsLoggedNotThrown() {
        announcer.announce(race.game.id(), 1);
        announcer.announce(race.game.id() + 9, 1);

        assertEquals(List.of(), live.announced());
    }

    @Test
    void needsItsCollaborators() {
        assertThrows(IllegalArgumentException.class, () -> new ScoreboardAnnouncer(null, race.participants, live));
        assertThrows(IllegalArgumentException.class, () -> new ScoreboardAnnouncer(race.endedRounds, null, live));
        assertThrows(IllegalArgumentException.class,
                () -> new ScoreboardAnnouncer(race.endedRounds, race.participants, null));
    }
}
