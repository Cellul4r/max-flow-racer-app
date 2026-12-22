package io.github.cellul4r.max_flow_racer.livesession.application;

import static io.github.cellul4r.max_flow_racer.livesession.application.LiveSessionUseCaseFixtures.NOW;
import static io.github.cellul4r.max_flow_racer.livesession.application.LobbyUseCaseFixtures.PIN;
import static io.github.cellul4r.max_flow_racer.livesession.application.LobbyUseCaseFixtures.launch;

import java.time.Instant;
import java.util.Optional;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptStatus;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Participant;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.AttemptSummary;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundEndReason;

/**
 * The host's two-round Challenge game (penalties on) with Ana, Ben, and Cam
 * joined in that order, for the results use-case tests. Rounds start at
 * {@link LiveSessionUseCaseFixtures#NOW} and open 5 s later.
 */
final class ResultsGame {
    static final Instant GO = NOW.plusSeconds(5);

    final InMemoryGameSessionRepository sessions = new InMemoryGameSessionRepository();
    final InMemoryParticipantRepository participants = new InMemoryParticipantRepository(sessions);
    final InMemoryEndedRounds endedRounds = new InMemoryEndedRounds(sessions);
    final GameSession game = launch(sessions, PIN);
    private final JoinSessionUseCase joining = new JoinSessionUseCase(participants, participants,
            new ScriptedSeatTokenGenerator(), new ScriptedAvatarPicker(), LiveSessionUseCaseFixtures.clock(), new RecordingLiveUpdates());
    /** Their seat cookies are {@code cookie(1)}, {@code cookie(2)}, and {@code cookie(3)}. */
    final Participant ana = join("Ana");
    final Participant ben = join("Ben");
    final Participant cam = join("Cam");

    private Participant join(String nickname) {
        return joining.execute(PIN, nickname, Optional.empty()).participant();
    }

    /** Starts the round at NOW. */
    void start(int roundNumber) {
        store(current().startRound(roundNumber, 3, NOW));
    }

    /** Starts the round at NOW and ends it {@code secondsAfterGo} after it opened. */
    void play(int roundNumber, RoundEndReason reason, long secondsAfterGo) {
        start(roundNumber);
        store(current().endRound(roundNumber, reason, GO.plusSeconds(secondsAfterGo)));
    }

    GameSession current() {
        return sessions.byId(game.id()).orElseThrow();
    }

    private void store(GameSession session) {
        sessions.store(session);
    }

    static AttemptSummary finished(Participant player, long secondsAfterGo, int wrongFinals) {
        return new AttemptSummary(player.id(), AttemptStatus.VERIFIED_FINISHED, wrongFinals,
                Optional.of(GO.plusSeconds(secondsAfterGo)));
    }

    static AttemptSummary closed(Participant player, AttemptStatus status, int wrongFinals) {
        return new AttemptSummary(player.id(), status, wrongFinals, Optional.empty());
    }
}
