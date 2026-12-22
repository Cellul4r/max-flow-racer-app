package io.github.cellul4r.max_flow_racer.livesession.presentation;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;

import io.github.cellul4r.max_flow_racer.livesession.application.error.game.GameSessionNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.player.NotInLobbyException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.player.ParticipantNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.player.HostLobbyPlayer;
import io.github.cellul4r.max_flow_racer.livesession.application.player.ListLobbyPlayersUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.player.RemovePlayerUseCase;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Avatar;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Nickname;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Participant;
import io.github.cellul4r.max_flow_racer.shared.presentation.error.ApiExceptionHandler;

/** Web layer only: the use cases are mocks, so no database or rules run here. */
@WebMvcTest(LobbyPlayersController.class)
@Import({ApiExceptionHandler.class, LiveSessionExceptionHandler.class})
class LobbyPlayersControllerTest {

    private static final String OWNER_HEADER = "X-Owner-Id";
    private static final long HOST = 42;
    private static final Instant JOINED = Instant.parse("2026-12-03T10:15:30Z");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ListLobbyPlayersUseCase list;

    @MockitoBean
    private RemovePlayerUseCase remove;

    @Test
    void theHostSeesTheLobbyPlayersInJoinOrderAndWhoIsConnected() throws Exception {
        when(list.execute(HOST, 9)).thenReturn(List.of(
                new HostLobbyPlayer(new Participant(3, 9, new Nickname("Alex"), Avatar.STAR, JOINED), true),
                new HostLobbyPlayer(new Participant(4, 9, new Nickname("Bo"), Avatar.CROSS, JOINED), false)));

        mvc.perform(get("/api/sessions/9/players").header(OWNER_HEADER, HOST))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        [{"playerId": 3, "nickname": "Alex", "avatar": "STAR", "connected": true},
                         {"playerId": 4, "nickname": "Bo", "avatar": "CROSS", "connected": false}]
                        """, JsonCompareMode.STRICT));
    }

    @Test
    void anotherHostsOrAMissingGameAnswers404() throws Exception {
        when(list.execute(HOST, 9)).thenThrow(new GameSessionNotFoundException());

        mvc.perform(get("/api/sessions/9/players").header(OWNER_HEADER, HOST))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("We couldn't find that game session."));
    }

    @Test
    void removingAPlayerAnswers204() throws Exception {
        mvc.perform(delete("/api/sessions/9/players/3").header(OWNER_HEADER, HOST))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));
        verify(remove).execute(HOST, 9, 3);
    }

    @Test
    void removingAPlayerWhoIsAlreadyGoneAnswers404() throws Exception {
        doThrow(new ParticipantNotFoundException()).when(remove).execute(HOST, 9, 3);

        mvc.perform(delete("/api/sessions/9/players/3").header(OWNER_HEADER, HOST))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("That player has already left or was removed."));
    }

    @Test
    void removingAPlayerAfterTheGameStartedAnswers409() throws Exception {
        doThrow(NotInLobbyException.forRemoval()).when(remove).execute(HOST, 9, 3);

        mvc.perform(delete("/api/sessions/9/players/3").header(OWNER_HEADER, HOST))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("You can only remove players before the first round starts."));
    }

    @Test
    void bothEndpointsRequireANumericOwnerHeader() throws Exception {
        mvc.perform(get("/api/sessions/9/players")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/sessions/9/players").header(OWNER_HEADER, "abc")).andExpect(status().isBadRequest());
        mvc.perform(delete("/api/sessions/9/players/3")).andExpect(status().isBadRequest());

        verifyNoInteractions(list, remove);
    }

    @Test
    void refusesMissingUseCases() {
        assertThrows(IllegalArgumentException.class,
                () -> new LobbyPlayersController(null, mock(RemovePlayerUseCase.class)));
        assertThrows(IllegalArgumentException.class,
                () -> new LobbyPlayersController(mock(ListLobbyPlayersUseCase.class), null));
    }
}
