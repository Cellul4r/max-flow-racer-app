package io.github.cellul4r.max_flow_racer.livesession.application.support;

import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.NOW;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LobbyUseCaseFixtures.PIN;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LobbyUseCaseFixtures.launch;

import java.time.Instant;
import java.util.Optional;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptStatus;
import io.github.cellul4r.max_flow_racer.livesession.application.player.JoinSessionUseCase;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Participant;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.AttemptSummary;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundEndReason;

/**
 * The host's two-round Challenge game (penalties on) with Ana, Ben, and Cam
 * joined in that order, for the results use-case tests. Rounds start at
 * {@link LiveSessionUseCaseFixtures#NOW} and open 5 s later.
 */
public final class ResultsGame {
    public static final Instant GO = NOW.plusSeconds(5);

    public final InMemoryGameSessionRepository sessions = new InMemoryGameSessionRepository();
    public final InMemoryParticipantRepository participants = new InMemoryParticipantRepository(sessions);
    public final InMemoryEndedRounds endedRounds = new InMemoryEndedRounds(sessions);
    public final GameSession game = launch(sessions, PIN);
    private final JoinSessionUseCase joining = new JoinSessionUseCase(participants, participants,
            new ScriptedSeatTokenGenerator(), new ScriptedAvatarPicker(), LiveSessionUseCaseFixtures.clock(), new RecordingLiveUpdates());
    /** Their seat cookies are {@code cookie(1)}, {@code cookie(2)}, and {@code cookie(3)}. */
    public final Participant ana = join("Ana");
    public final Participant ben = join("Ben");
    public final Participant cam = join("Cam");

    private Participant join(String nickname) {
        return joining.execute(PIN, nickname, Optional.empty()).participant();
    }

    /** Starts the round at NOW. */
    public void start(int roundNumber) {
        store(current().startRound(roundNumber, 3, NOW));
    }

    /** Starts the round at NOW and ends it {@code secondsAfterGo} after it opened. */
    public void play(int roundNumber, RoundEndReason reason, long secondsAfterGo) {
        start(roundNumber);
        store(current().endRound(roundNumber, reason, GO.plusSeconds(secondsAfterGo)));
    }

    public GameSession current() {
        return sessions.byId(game.id()).orElseThrow();
    }

    private void store(GameSession session) {
        sessions.store(session);
    }

    public static AttemptSummary finished(Participant player, long secondsAfterGo, int wrongFinals) {
        return new AttemptSummary(player.id(), AttemptStatus.VERIFIED_FINISHED, wrongFinals,
                Optional.of(GO.plusSeconds(secondsAfterGo)));
    }

    public static AttemptSummary closed(Participant player, AttemptStatus status, int wrongFinals) {
        return new AttemptSummary(player.id(), status, wrongFinals, Optional.empty());
    }
}
