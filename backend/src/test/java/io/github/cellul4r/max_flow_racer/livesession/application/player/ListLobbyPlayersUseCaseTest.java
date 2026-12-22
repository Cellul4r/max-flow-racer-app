package io.github.cellul4r.max_flow_racer.livesession.application.player;

import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.HOST;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.NOW;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.OTHER_HOST;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.clock;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LobbyUseCaseFixtures.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.cellul4r.max_flow_racer.livesession.application.error.game.GameSessionNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.game.InvalidSessionRequestException;
import io.github.cellul4r.max_flow_racer.livesession.application.support.InMemoryGameSessionRepository;
import io.github.cellul4r.max_flow_racer.livesession.application.support.InMemoryParticipantRepository;
import io.github.cellul4r.max_flow_racer.livesession.application.support.RecordingLiveUpdates;
import io.github.cellul4r.max_flow_racer.livesession.application.support.ScriptedAvatarPicker;
import io.github.cellul4r.max_flow_racer.livesession.application.support.ScriptedSeatTokenGenerator;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.live.InMemoryPlayerConnections;

/** The host sees the players in their game's lobby, in join order, and whether each is connected (LS-6e). */
class ListLobbyPlayersUseCaseTest {
    private final InMemoryGameSessionRepository sessions = new InMemoryGameSessionRepository();
    private final InMemoryParticipantRepository participants = new InMemoryParticipantRepository(sessions);
    private final JoinSessionUseCase join = new JoinSessionUseCase(participants, participants,
            new ScriptedSeatTokenGenerator(), new ScriptedAvatarPicker(), clock(), new RecordingLiveUpdates());
    private final InMemoryPlayerConnections connections = new InMemoryPlayerConnections();
    private final ListLobbyPlayersUseCase useCase = new ListLobbyPlayersUseCase(sessions, participants, connections);
    private final GameSession game = launch(sessions, PIN);

    @Test
    void listsTheActivePlayersInJoinOrder() {
        var alex = join.execute(PIN, "Alex", Optional.empty()).participant();
        var ben = join.execute(PIN, "Ben", Optional.empty()).participant();
        var cara = join.execute(PIN, "Cara", Optional.empty()).participant();
        participants.removeFromLobby(game.id(), HOST, ben.id(), NOW);

        assertEquals(List.of(alex, cara), useCase.execute(HOST, game.id()).stream().map(HostLobbyPlayer::player).toList());
    }

    @Test
    void eachPlayerSaysWhetherTheyAreConnected() {
        var alex = join.execute(PIN, "Alex", Optional.empty()).participant();
        var bo = join.execute(PIN, "Bo", Optional.empty()).participant();
        connections.opened(alex.id(), "alex-tab");

        assertEquals(List.of(new HostLobbyPlayer(alex, true), new HostLobbyPlayer(bo, false)),
                useCase.execute(HOST, game.id()));
    }

    @Test
    void anEmptyLobbyHasNoPlayers() {
        assertEquals(List.of(), useCase.execute(HOST, game.id()));
    }

    @Test
    void anotherHostsGameLooksMissing() {
        var unowned = assertThrows(GameSessionNotFoundException.class, () -> useCase.execute(OTHER_HOST, game.id()));
        var missing = assertThrows(GameSessionNotFoundException.class, () -> useCase.execute(HOST, 999));

        assertEquals("We couldn't find that game session.", unowned.getMessage());
        assertEquals(unowned.getMessage(), missing.getMessage());
    }

    @ParameterizedTest
    @ValueSource(longs = { 0, -1 })
    void rejectsInvalidIds(long invalid) {
        assertThrows(InvalidSessionRequestException.class, () -> useCase.execute(invalid, game.id()));
        assertThrows(InvalidSessionRequestException.class, () -> useCase.execute(HOST, invalid));
    }

    @Test
    void rejectsMissingGateways() {
        assertThrows(IllegalArgumentException.class, () -> new ListLobbyPlayersUseCase(null, participants, connections));
        assertThrows(IllegalArgumentException.class, () -> new ListLobbyPlayersUseCase(sessions, null, connections));
        assertThrows(IllegalArgumentException.class, () -> new ListLobbyPlayersUseCase(sessions, participants, null));
    }
}
