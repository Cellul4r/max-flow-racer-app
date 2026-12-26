package io.github.cellul4r.max_flow_racer.livesession.application.gateway.live;

import java.util.List;

import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.HostAbsence;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Participant;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.RoundResults;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.RoundScoreboard;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.SessionStandings;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.SessionRound;

/**
 * Announces what just happened in a game to everyone listening live (LS-6).
 * Use cases call it after their gateway has returned, so the change is
 * already committed and an announcement never reports something that rolled
 * back. Announcements are notifications, not the record: a browser that
 * misses one reads the state again over HTTP. Implementations therefore log
 * a failed send and never throw, because the command has already succeeded.
 */
public interface LiveUpdatesGateway {

    /** A new player took a seat in the lobby (FR-033). */
    void playerJoined(Participant player);

    /** A player in the lobby chose another avatar. */
    void avatarChanged(Participant player);

    /**
     * A player is out of the lobby: the host removed them (FR-034), or they
     * joined another game. Their connections to this game are told too.
     */
    void playerRemoved(long sessionId, long participantId);

    /**
     * A player left the lobby by themselves (FR-113). Everyone else hears the
     * same as for a removal; the player's own connections are told that they
     * left, so their other tabs don't blame the host.
     */
    void playerLeft(long sessionId, long participantId);

    /**
     * The host started a round's countdown (FR-038, FR-039). The round carries
     * its countdown, start, and deadline times, so every browser counts down
     * to the same instant by itself.
     */
    void countdownStarted(long sessionId, SessionRound round);

    /**
     * The host skipped the rest of a round's countdown, so the round has
     * started. It carries its new start and deadline times.
     */
    void countdownSkipped(long sessionId, SessionRound round);

    /**
     * A round ended, by the host, its deadline, or everyone finishing; with
     * its ranked results and the game's players for their names and avatars.
     */
    void roundEnded(GameSession game, SessionRound round, RoundResults results, List<Participant> players);

    /**
     * The last round ended, so the game is over; with each round's results and
     * the ranked totals, the final results (FR-047).
     */
    void gameFinished(GameSession game, List<RoundResults> rounds, SessionStandings standings,
            List<Participant> players);

    /**
     * A player finished, so the round's live board changed (FR-081, LS-6d):
     * the round's ranking so far and the game's totals with it. Only the host
     * hears it; players see the ranking when the round ends (owner, 2026-12-20).
     */
    void scoreboardChanged(GameSession game, RoundScoreboard scoreboard, List<Participant> players);

    /**
     * A player's first live connection opened, or their last one closed
     * (FR-095, LS-6e). Only the host hears it (owner, 2026-12-21).
     */
    void playerConnectionChanged(long sessionId, long participantId, boolean connected);

    /**
     * The host is watching the game again after players were told to wait
     * for them (LS-7c, FR-105): the absence had passed its 2-minute grace.
     * The host and the players hear it.
     */
    void hostBack(long sessionId);

    /**
     * The host has been away for the 2-minute grace, so players are told to
     * wait for them (LS-7d, FR-106). A running round goes on.
     */
    void hostAway(long sessionId, HostAbsence absence);

    /**
     * The game closed before its last round: its host never came back (LS-7d,
     * FR-106), its host ended it (LS-8d, FR-101), or no round started for too
     * long (LS-8c); with the results of the rounds played and the standings so
     * far (FR-108).
     */
    void gameClosed(GameSession game, List<RoundResults> rounds, SessionStandings standings,
            List<Participant> players);
}
