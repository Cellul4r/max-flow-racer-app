package io.github.cellul4r.max_flow_racer.livesession.presentation;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import io.github.cellul4r.max_flow_racer.livesession.application.error.player.InvalidPlayerInputException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.player.JoinRefusedException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.player.NotInLobbyException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.player.SeatNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.PlayerSeat;
import io.github.cellul4r.max_flow_racer.livesession.application.player.ChangeAvatarUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.player.CheckJoinCodeUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.player.GetPlayerLobbyUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.player.JoinSessionUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.player.JoinedSeat;
import io.github.cellul4r.max_flow_racer.livesession.application.player.LeaveLobbyUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.player.PlayerLobby;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.HostAbsence;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.SessionState;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Avatar;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.JoinRefusal;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Nickname;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Participant;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.SeatToken;
import io.github.cellul4r.max_flow_racer.livesession.presentation.LiveSessionPresentationFixtures.ServerClock;
import io.github.cellul4r.max_flow_racer.shared.presentation.error.ApiExceptionHandler;
import jakarta.servlet.http.Cookie;

/** Web layer only: the use cases are mocks, so no database or rules run here. */
@WebMvcTest(PlayerSeatController.class)
@Import({ApiExceptionHandler.class, LiveSessionExceptionHandler.class, ServerClock.class})
class PlayerSeatControllerTest {

    private static final String PIN = "012345";
    private static final String TOKEN = "T".repeat(43);
    private static final String OLD_TOKEN = "O".repeat(43);
    private static final Instant JOINED = Instant.parse("2026-12-03T10:15:30Z");
    private static final Participant ALEX = new Participant(3, 9, new Nickname("Alex"), Avatar.STAR, JOINED);
    private static final Participant BO = new Participant(4, 9, new Nickname("Bo"), Avatar.CROSS, JOINED);
    private static final String ALEX_JSON = """
            {"playerId": 3, "sessionId": 9, "nickname": "Alex", "avatar": "STAR"}""";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CheckJoinCodeUseCase check;

    @MockitoBean
    private JoinSessionUseCase join;

    @MockitoBean
    private GetPlayerLobbyUseCase lobby;

    @MockitoBean
    private ChangeAvatarUseCase changeAvatar;

    @MockitoBean
    private LeaveLobbyUseCase leave;

    // --- the PIN check ---

    @Test
    void anOpenGamesPinAnswers204WithNoBody() throws Exception {
        mvc.perform(get("/api/join-codes/" + PIN))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));
        verify(check).execute(PIN);
    }

    @Test
    void aRefusedPinAnswersWithTheRefusalUnderTheJoinCodeInput() throws Exception {
        doThrow(new JoinRefusedException(JoinRefusal.FULL)).when(check).execute(PIN);

        mvc.perform(get("/api/join-codes/" + PIN))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("This game is full. It already has 50 players."))
                .andExpect(jsonPath("$.errors[0].field").value("joinCode"));
    }

    // --- joining ---

    @Test
    void aNewSeatAnswers201WithTheSeatCookieAndTheSeat() throws Exception {
        when(join.execute(PIN, "Alex", Optional.empty()))
                .thenReturn(new JoinedSeat(ALEX, Optional.of(new SeatToken(TOKEN))));

        String body = postJoin("{\"joinCode\": \"012345\", \"nickname\": \"Alex\"}")
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/seats/me")))
                .andExpect(header().string("Set-Cookie", startsWith("mfr_seat=" + TOKEN
                        + "; Path=/api; Max-Age=43200; Expires=")))
                .andExpect(header().string("Set-Cookie", endsWith("; Secure; HttpOnly; SameSite=Strict")))
                .andExpect(content().json(ALEX_JSON, JsonCompareMode.STRICT))
                .andReturn().getResponse().getContentAsString();
        assertFalse(body.contains(TOKEN), "the token travels only in the cookie");
    }

    @Test
    void theSameBrowserJoiningAgainAnswers200WithItsSeatAndNoNewCookie() throws Exception {
        when(join.execute(PIN, "Alex", Optional.of(OLD_TOKEN))).thenReturn(new JoinedSeat(ALEX, Optional.empty()));

        postJoin("{\"joinCode\": \"012345\", \"nickname\": \"Alex\"}", new Cookie("mfr_seat", OLD_TOKEN))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist("Set-Cookie"))
                .andExpect(header().doesNotExist("Location"))
                .andExpect(content().json(ALEX_JSON, JsonCompareMode.STRICT));
    }

    /** Missing fields reach the use case as null, so the player gets its sentences, not "must not be null". */
    @Test
    void missingFieldsReachTheUseCaseWhichNamesTheInput() throws Exception {
        when(join.execute(null, null, Optional.empty())).thenThrow(InvalidPlayerInputException.joinCode());

        postJoin("{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Enter the 6-digit game PIN."))
                .andExpect(jsonPath("$.errors[0].field").value("joinCode"));
    }

    @Test
    void aTakenNicknameAnswers409UnderTheNicknameInput() throws Exception {
        when(join.execute(PIN, "aLEX", Optional.empty()))
                .thenThrow(new JoinRefusedException(JoinRefusal.NICKNAME_TAKEN));

        postJoin("{\"joinCode\": \"012345\", \"nickname\": \"aLEX\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errors[0].field").value("nickname"))
                .andExpect(jsonPath("$.errors[0].message")
                        .value("Someone in this game already has that nickname. Try another one."));
    }

    @Test
    void aBrokenBodyNeverReachesTheUseCase() throws Exception {
        postJoin("{\"joinCode\": ").andExpect(status().isBadRequest());
        mvc.perform(post("/api/seats")).andExpect(status().is4xxClientError());

        verifyNoInteractions(join);
    }

    // --- the player's lobby ---

    /** Round 1 started 2 seconds before the server time, so it is counting down; no problem IDs (FR-027). */
    @Test
    void myGameShowsItsRoundsMySeatEveryoneInJoinOrderTheAwayHostAndTheServerTime() throws Exception {
        var rounds = LiveSessionPresentationFixtures.startedSession(9).rounds();
        when(lobby.execute(Optional.of(TOKEN)))
                .thenReturn(new PlayerLobby(new PlayerSeat(ALEX, "Friday race", SessionState.IN_ROUND, rounds,
                        HostAbsence.since(Instant.parse("2026-12-04T09:57:00Z")), Optional.empty()),
                        List.of(ALEX, BO)));

        mvc.perform(get("/api/seats/me").cookie(new Cookie("mfr_seat", TOKEN)))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {"sessionId": 9, "title": "Friday race", "state": "IN_ROUND",
                         "me": {"playerId": 3, "sessionId": 9, "nickname": "Alex", "avatar": "STAR"},
                         "players": [{"playerId": 3, "nickname": "Alex", "avatar": "STAR"},
                                     {"playerId": 4, "nickname": "Bo", "avatar": "CROSS"}],
                         "rounds": [{"roundNumber": 1, "timeLimitMinutes": 5, "state": "COUNTDOWN",
                                     "countdownStartedAt": "2026-12-04T09:59:58Z",
                                     "startedAt": "2026-12-04T10:00:03Z", "deadlineAt": "2026-12-04T10:05:03Z",
                                     "endedAt": null, "endReason": null},
                                    {"roundNumber": 2, "timeLimitMinutes": 10, "state": "PENDING",
                                     "countdownStartedAt": null, "startedAt": null, "deadlineAt": null,
                                     "endedAt": null, "endReason": null}],
                         "hostAwaySince": "2026-12-04T09:57:00Z", "closesAt": "2026-12-04T10:04:00Z",
                         "endReason": null, "serverTime": "2026-12-04T10:00:00Z"}
                        """, JsonCompareMode.STRICT))
                .andExpect(content().string(not(containsString(TOKEN))))
                .andExpect(content().string(not(containsString("problemId"))));
    }

    @Test
    void noSeatCookieAnswers401AskingThePlayerToJoin() throws Exception {
        when(lobby.execute(Optional.empty())).thenThrow(new SeatNotFoundException());

        mvc.perform(get("/api/seats/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("You're not in this game. Enter the game PIN to join."))
                .andExpect(jsonPath("$.errors").doesNotExist());
    }

    // --- changing the avatar ---

    @Test
    void changingTheAvatarAnswersWithTheUpdatedSeat() throws Exception {
        when(changeAvatar.execute(Optional.of(TOKEN), Avatar.CROSS)).thenReturn(ALEX.withAvatar(Avatar.CROSS));

        mvc.perform(put("/api/seats/me/avatar").cookie(new Cookie("mfr_seat", TOKEN))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"avatar\": \"CROSS\"}"))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {"playerId": 3, "sessionId": 9, "nickname": "Alex", "avatar": "CROSS"}
                        """, JsonCompareMode.STRICT));
    }

    @Test
    void anAvatarThatIsNotOneOfTheEightIsRefusedBeforeTheUseCase() throws Exception {
        mvc.perform(put("/api/seats/me/avatar").cookie(new Cookie("mfr_seat", TOKEN))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"avatar\": \"BANANA\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("avatar"));

        verifyNoInteractions(changeAvatar);
    }

    @Test
    void aMissingAvatarReachesTheUseCaseWhichAsksForOne() throws Exception {
        when(changeAvatar.execute(any(), any())).thenThrow(InvalidPlayerInputException.avatarMissing());

        mvc.perform(put("/api/seats/me/avatar").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Choose an avatar."))
                .andExpect(jsonPath("$.errors[0].field").value("avatar"));
        verify(changeAvatar).execute(Optional.empty(), null);
    }

    // --- leaving ---

    /** Page scripts can't touch the cookie, so the answer makes the browser forget it (FR-113). */
    @Test
    void leavingAnswers204AndTheBrowserForgetsItsSeat() throws Exception {
        mvc.perform(delete("/api/seats/me").cookie(new Cookie("mfr_seat", OLD_TOKEN)))
                .andExpect(status().isNoContent())
                .andExpect(header().string("Set-Cookie", startsWith("mfr_seat=; Path=/api; Max-Age=0; Expires=")))
                .andExpect(header().string("Set-Cookie", endsWith("; Secure; HttpOnly; SameSite=Strict")))
                .andExpect(content().string(""));
        verify(leave).execute(Optional.of(OLD_TOKEN));
    }

    @Test
    void leavingWithoutASeatAnswers204Too() throws Exception {
        mvc.perform(delete("/api/seats/me")).andExpect(status().isNoContent());
        verify(leave).execute(Optional.empty());
    }

    @Test
    void leavingAStartedGameAnswers409AndKeepsTheCookie() throws Exception {
        doThrow(NotInLobbyException.forLeaving()).when(leave).execute(Optional.of(OLD_TOKEN));

        mvc.perform(delete("/api/seats/me").cookie(new Cookie("mfr_seat", OLD_TOKEN)))
                .andExpect(status().isConflict())
                .andExpect(header().doesNotExist("Set-Cookie"))
                .andExpect(jsonPath("$.message").value("You can only leave before the first round starts."));
    }

    @Test
    void refusesMissingUseCases() {
        var c = mock(CheckJoinCodeUseCase.class);
        var j = mock(JoinSessionUseCase.class);
        var l = mock(GetPlayerLobbyUseCase.class);
        var a = mock(ChangeAvatarUseCase.class);
        var v = mock(LeaveLobbyUseCase.class);
        var clock = Clock.systemUTC();

        assertThrows(IllegalArgumentException.class, () -> new PlayerSeatController(null, j, l, a, v, clock));
        assertThrows(IllegalArgumentException.class, () -> new PlayerSeatController(c, null, l, a, v, clock));
        assertThrows(IllegalArgumentException.class, () -> new PlayerSeatController(c, j, null, a, v, clock));
        assertThrows(IllegalArgumentException.class, () -> new PlayerSeatController(c, j, l, null, v, clock));
        assertThrows(IllegalArgumentException.class, () -> new PlayerSeatController(c, j, l, a, null, clock));
        assertThrows(IllegalArgumentException.class, () -> new PlayerSeatController(c, j, l, a, v, null));
    }

    private ResultActions postJoin(String body, Cookie... cookies) throws Exception {
        var request = post("/api/seats").contentType(MediaType.APPLICATION_JSON).content(body);
        if (cookies.length > 0) {
            request.cookie(cookies);
        }
        return mvc.perform(request);
    }
}
