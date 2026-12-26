package io.github.cellul4r.max_flow_racer.gameplay.presentation;

import static io.github.cellul4r.max_flow_racer.gameplay.domain.GameplayFixtures.*;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.InOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.gameplay.application.FindPlayerRoundUseCase;
import io.github.cellul4r.max_flow_racer.gameplay.application.GetPlayerAttemptUseCase;
import io.github.cellul4r.max_flow_racer.gameplay.application.MoveToStepUseCase;
import io.github.cellul4r.max_flow_racer.gameplay.application.PlayerAttemptView;
import io.github.cellul4r.max_flow_racer.gameplay.application.RedoAugmentationUseCase;
import io.github.cellul4r.max_flow_racer.gameplay.application.RestartAttemptUseCase;
import io.github.cellul4r.max_flow_racer.gameplay.application.SubmitAugmentationUseCase;
import io.github.cellul4r.max_flow_racer.gameplay.application.SubmitFinalAnswerUseCase;
import io.github.cellul4r.max_flow_racer.gameplay.application.UndoAugmentationUseCase;
import io.github.cellul4r.max_flow_racer.gameplay.application.exception.AttemptNotFoundException;
import io.github.cellul4r.max_flow_racer.gameplay.application.exception.InvalidAttemptRequestException;
import io.github.cellul4r.max_flow_racer.gameplay.application.exception.NotInGameException;
import io.github.cellul4r.max_flow_racer.gameplay.application.exception.RoundClosedException;
import io.github.cellul4r.max_flow_racer.gameplay.application.exception.RoundNotStartedException;
import io.github.cellul4r.max_flow_racer.gameplay.application.exception.UnknownRoundException;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.AttemptKey;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptNotSolvingException;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptReply;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptStatus;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.ClientActionIdReusedException;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.FinalAnswerReply;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.StaleAttemptException;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.ClientActionId;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.MoveToStep;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.RedoAugmentation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.RestartAttempt;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.SubmitAugmentation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.SubmitFinalAnswer;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.UndoAugmentation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history.HistoryActionRejectedException;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history.HistoryEntry;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history.StepId;
import io.github.cellul4r.max_flow_racer.gameplay.domain.finalanswer.FinalAnswer;
import io.github.cellul4r.max_flow_racer.gameplay.domain.finalanswer.FinalAnswerFailure;
import io.github.cellul4r.max_flow_racer.gameplay.domain.finalanswer.InvalidFinalAnswerException;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.AugmentationMove;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.PlayerSnapshot;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.ResidualEdit;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.guided.IncorrectMove;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.guided.IncorrectMoveException;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.guided.MoveStage;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.structure.InvalidMoveException;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.EdgeId;
import io.github.cellul4r.max_flow_racer.shared.presentation.error.ApiExceptionHandler;
import jakarta.servlet.http.Cookie;

/**
 * Web layer only: the use cases are mocks, so no rules or database run here.
 * Every endpoint finds the player's round from the seat cookie first, turns
 * its JSON into the domain command, and answers with the reply; every gameplay
 * error is an ApiErrorResponse with its own status, never a 500.
 */
@WebMvcTest(GameplayController.class)
@Import({ ApiExceptionHandler.class, GameplayExceptionHandler.class })
class GameplayControllerTest {
    private static final String TOKEN = "A".repeat(43);
    private static final Cookie SEAT = new Cookie("mfr_seat", TOKEN);
    private static final String ATTEMPT = "/api/seats/me/rounds/2/attempt";
    private static final AttemptKey MINE = new AttemptKey(15, 7);
    private static final UUID ID = UUID.fromString("0b7a6c1e-4f53-4d5e-9a61-2c8f3e0d9b47");
    private static final ClientActionId ACTION = new ClientActionId(ID);
    private static final String INVALID_FIELDS = "One or more request fields are invalid.";

    /** S->2->T with bottleneck 2: the first move of the fixture's solution. */
    private static final AugmentationMove FIRST_MOVE = solution().get(0);
    private static final PlayerSnapshot AFTER_FIRST_MOVE = PlayerSnapshot.initial(network())
            .withEdits(FIRST_MOVE.edits());
    private static final String FIRST_MOVE_JSON = """
            {"path": [{"edge": 1, "direction": "FORWARD"}, {"edge": 4, "direction": "FORWARD"}],
             "bottleneck": 2,
             "edits": [{"edge": 1, "direction": "FORWARD", "capacity": 1},
                       {"edge": 1, "direction": "BACKWARD", "capacity": 2},
                       {"edge": 4, "direction": "FORWARD", "capacity": 0},
                       {"edge": 4, "direction": "BACKWARD", "capacity": 2}]}""";
    private static final String AFTER_FIRST_MOVE_JSON = """
            [{"edge": 1, "direction": "FORWARD", "capacity": 1}, {"edge": 1, "direction": "BACKWARD", "capacity": 2},
             {"edge": 2, "direction": "FORWARD", "capacity": 2}, {"edge": 2, "direction": "BACKWARD", "capacity": 0},
             {"edge": 3, "direction": "FORWARD", "capacity": 1}, {"edge": 3, "direction": "BACKWARD", "capacity": 0},
             {"edge": 4, "direction": "FORWARD", "capacity": 0}, {"edge": 4, "direction": "BACKWARD", "capacity": 2},
             {"edge": 5, "direction": "FORWARD", "capacity": 3}, {"edge": 5, "direction": "BACKWARD", "capacity": 0}]""";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private FindPlayerRoundUseCase findPlayerRound;
    @MockitoBean
    private GetPlayerAttemptUseCase getAttempt;
    @MockitoBean
    private SubmitAugmentationUseCase submit;
    @MockitoBean
    private UndoAugmentationUseCase undo;
    @MockitoBean
    private RedoAugmentationUseCase redo;
    @MockitoBean
    private MoveToStepUseCase moveToStep;
    @MockitoBean
    private RestartAttemptUseCase restart;
    @MockitoBean
    private SubmitFinalAnswerUseCase finalAnswer;

    @Test
    void submittingAMoveFindsTheSeatFirstThenAnswersWithTheNewPosition() throws Exception {
        seated();
        var command = new SubmitAugmentation(ACTION, 3, Optional.of(new StepId(1)), FIRST_MOVE);
        when(submit.execute(7, 15, command)).thenReturn(new AttemptReply(4, Optional.of(new StepId(2)),
                AFTER_FIRST_MOVE));

        send("/moves", """
                {"clientActionId": "%s", "expectedRevision": 3, "expectedHead": 1, "move": %s}
                """.formatted(ID, FIRST_MOVE_JSON))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {"revision": 4, "head": 2, "snapshot": %s}
                        """.formatted(AFTER_FIRST_MOVE_JSON), JsonCompareMode.STRICT));

        InOrder order = inOrder(findPlayerRound, submit);
        order.verify(findPlayerRound).execute(Optional.of(TOKEN), 2);
        order.verify(submit).execute(7, 15, command);
    }

    @Test
    void aMoveWithoutAHeadIsMadeFromStartAndKeepsBackwardEdges() throws Exception {
        seated();
        var move = new AugmentationMove(List.of(forward(1), forward(4)), 1,
                List.of(new ResidualEdit(backward(1), 99)));
        var command = new SubmitAugmentation(ACTION, 0, Optional.empty(), move);
        when(submit.execute(7, 15, command)).thenReturn(new AttemptReply(1, Optional.of(new StepId(1)),
                AFTER_FIRST_MOVE));

        send("/moves", """
                {"clientActionId": "%s", "expectedRevision": 0,
                 "move": {"path": [{"edge": 1, "direction": "FORWARD"}, {"edge": 4, "direction": "FORWARD"}],
                          "bottleneck": 1, "edits": [{"edge": 1, "direction": "BACKWARD", "capacity": 99}]}}
                """.formatted(ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.head").value(1));

        verify(submit).execute(7, 15, command);
    }

    @Test
    void undoRedoAndRestartEachSendTheirOwnAction() throws Exception {
        seated();
        var back = new AttemptReply(5, Optional.empty(), PlayerSnapshot.initial(network()));
        when(undo.execute(7, 15, new UndoAugmentation(ACTION, 4))).thenReturn(back);
        when(redo.execute(7, 15, new RedoAugmentation(ACTION, 4))).thenReturn(back);
        when(restart.execute(7, 15, new RestartAttempt(ACTION, 4))).thenReturn(back);
        String body = """
                {"clientActionId": "%s", "expectedRevision": 4}
                """.formatted(ID);

        for (String action : List.of("/undo", "/redo", "/restart")) {
            send(action, body)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.revision").value(5))
                    .andExpect(jsonPath("$.head").isEmpty())
                    .andExpect(jsonPath("$.snapshot.length()").value(10));
        }

        verify(undo).execute(7, 15, new UndoAugmentation(ACTION, 4));
        verify(redo).execute(7, 15, new RedoAugmentation(ACTION, 4));
        verify(restart).execute(7, 15, new RestartAttempt(ACTION, 4));
    }

    @Test
    void movingToAStepOrBackToStartNamesTheTarget() throws Exception {
        seated();
        var reply = new AttemptReply(6, Optional.of(new StepId(1)), AFTER_FIRST_MOVE);
        when(moveToStep.execute(7, 15, new MoveToStep(ACTION, 5, Optional.of(new StepId(1))))).thenReturn(reply);
        var start = new ClientActionId(UUID.fromString("5d0c2a8e-1b6f-4c3a-8e7d-9f0a1b2c3d4e"));
        when(moveToStep.execute(7, 15, new MoveToStep(start, 6, Optional.empty()))).thenReturn(reply);

        send("/move-to-step", """
                {"clientActionId": "%s", "expectedRevision": 5, "target": 1}
                """.formatted(ID)).andExpect(status().isOk()).andExpect(jsonPath("$.revision").value(6));
        send("/move-to-step", """
                {"clientActionId": "%s", "expectedRevision": 6, "target": null}
                """.formatted(start.value())).andExpect(status().isOk());

        verify(moveToStep).execute(7, 15, new MoveToStep(start, 6, Optional.empty()));
    }

    @Test
    void aWrongFinalAnswerIsAcceptedWithTheFirstFailingPart() throws Exception {
        seated();
        var answer = new FinalAnswer(4, Set.of(S), Set.of(new EdgeId(1), new EdgeId(2)));
        var command = new SubmitFinalAnswer(ACTION, 3, Optional.of(new StepId(3)), answer);
        when(finalAnswer.execute(7, 15, command)).thenReturn(new FinalAnswerReply(4, AttemptStatus.SOLVING,
                Optional.of(FinalAnswerFailure.FLOW)));

        send("/final-answer", """
                {"clientActionId": "%s", "expectedRevision": 3, "expectedHead": 3,
                 "flow": 4, "sourceSide": [1], "cutEdges": [1, 2]}
                """.formatted(ID))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {"revision": 4, "status": "SOLVING", "failure": "FLOW",
                         "message": "The flow is not maximum."}
                        """, JsonCompareMode.STRICT));
    }

    @Test
    void aRightFinalAnswerFinishesWithNoFailure() throws Exception {
        seated();
        when(finalAnswer.execute(anyLong(), anyLong(), any())).thenReturn(new FinalAnswerReply(4,
                AttemptStatus.VERIFIED_FINISHED, Optional.empty()));

        send("/final-answer", """
                {"clientActionId": "%s", "expectedRevision": 3, "flow": 5, "sourceSide": [1], "cutEdges": [1, 2]}
                """.formatted(ID))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {"revision": 4, "status": "VERIFIED_FINISHED", "failure": null, "message": null}
                        """, JsonCompareMode.STRICT));

        verify(finalAnswer).execute(7, 15, new SubmitFinalAnswer(ACTION, 3, Optional.empty(),
                new FinalAnswer(5, Set.of(S), Set.of(new EdgeId(1), new EdgeId(2)))));
    }

    @Test
    void readingTheAttemptGivesTheGraphAndThePlayersPosition() throws Exception {
        seated();
        var history = List.of(
                new HistoryEntry(1, new StepId(1), FIRST_MOVE, true, false),
                new HistoryEntry(2, new StepId(2), solution().get(1), false, true));
        when(getAttempt.execute(7, 15)).thenReturn(new PlayerAttemptView(3, AttemptStatus.SOLVING,
                GameMode.GUIDED, network(), Optional.of(new StepId(1)), AFTER_FIRST_MOVE, history, 2,
                Optional.empty(), true));

        mvc.perform(get(ATTEMPT).cookie(SEAT))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {"revision": 3, "status": "SOLVING", "mode": "GUIDED", "head": 1,
                         "graph": {"nodes": [{"id": 1, "label": "S"}, {"id": 2, "label": "2"},
                                             {"id": 3, "label": "3"}, {"id": 4, "label": "T"}],
                                   "edges": [{"id": 1, "from": 1, "to": 2, "capacity": 3},
                                             {"id": 2, "from": 1, "to": 3, "capacity": 2},
                                             {"id": 3, "from": 2, "to": 3, "capacity": 1},
                                             {"id": 4, "from": 2, "to": 4, "capacity": 2},
                                             {"id": 5, "from": 3, "to": 4, "capacity": 3}],
                                   "source": 1, "sink": 4},
                         "snapshot": %s,
                         "history": [
                           {"number": 1, "step": 1, "move": %s, "current": true, "undone": false},
                           {"number": 2, "step": 2, "current": false, "undone": true,
                            "move": {"path": [{"edge": 2, "direction": "FORWARD"}, {"edge": 5, "direction": "FORWARD"}],
                                     "bottleneck": 2,
                                     "edits": [{"edge": 2, "direction": "FORWARD", "capacity": 0},
                                               {"edge": 2, "direction": "BACKWARD", "capacity": 2},
                                               {"edge": 5, "direction": "FORWARD", "capacity": 1},
                                               {"edge": 5, "direction": "BACKWARD", "capacity": 2}]}}],
                         "incorrectFinalSubmissions": 2, "finishedAt": null, "penaltiesEnabled": true}
                        """.formatted(AFTER_FIRST_MOVE_JSON, FIRST_MOVE_JSON), JsonCompareMode.STRICT));

        InOrder order = inOrder(findPlayerRound, getAttempt);
        order.verify(findPlayerRound).execute(Optional.of(TOKEN), 2);
        order.verify(getAttempt).execute(7, 15);
    }

    /** WEB-7g: after a reload "You finished!" still knows the time. */
    @Test
    void aFinishedAttemptSaysWhenThePlayerFinished() throws Exception {
        seated();
        when(getAttempt.execute(7, 15)).thenReturn(new PlayerAttemptView(4, AttemptStatus.VERIFIED_FINISHED,
                GameMode.GUIDED, network(), Optional.of(new StepId(1)), AFTER_FIRST_MOVE, List.of(), 0,
                Optional.of(Instant.parse("2026-12-26T09:03:41.250Z")), false));

        mvc.perform(get(ATTEMPT).cookie(SEAT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VERIFIED_FINISHED"))
                .andExpect(jsonPath("$.finishedAt").value("2026-12-26T09:03:41.250Z"))
                .andExpect(jsonPath("$.penaltiesEnabled").value(false));
    }

    @Test
    void withoutASeatCookieThePlayerIsNotInTheGameAndNothingRuns() throws Exception {
        when(findPlayerRound.execute(Optional.empty(), 2)).thenThrow(new NotInGameException());

        mvc.perform(post(ATTEMPT + "/undo").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"clientActionId": "%s", "expectedRevision": 0}
                                """.formatted(ID)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("You're not in this game. Enter the game PIN to join."))
                .andExpect(jsonPath("$.errors").doesNotExist());
        mvc.perform(get(ATTEMPT)).andExpect(status().isUnauthorized());

        verifyNoInteractions(undo, getAttempt);
    }

    @ParameterizedTest(name = "{0} {2}")
    @MethodSource
    void rejectsMalformedRequestsBeforeLookingAnythingUp(String action, String body, String field)
            throws Exception {
        send(action, body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(INVALID_FIELDS))
                .andExpect(jsonPath("$.errors[0].field").value(startsWith(field)));

        verifyNoInteractions(findPlayerRound, submit, undo, moveToStep, finalAnswer);
    }

    static Stream<Arguments> rejectsMalformedRequestsBeforeLookingAnythingUp() {
        String path = "[{\"edge\": 1, \"direction\": \"FORWARD\"}]";
        return Stream.of(
                Arguments.of("/undo", "{\"expectedRevision\": 0}", "clientActionId"),
                Arguments.of("/undo", "{\"clientActionId\": \"%s\"}".formatted(ID), "expectedRevision"),
                Arguments.of("/undo", "{\"clientActionId\": \"%s\", \"expectedRevision\": -1}".formatted(ID),
                        "expectedRevision"),
                Arguments.of("/moves", "{\"clientActionId\": \"%s\", \"expectedRevision\": 0}".formatted(ID),
                        "move"),
                Arguments.of("/moves", ("{\"clientActionId\": \"%s\", \"expectedRevision\": 0, \"expectedHead\": 0,"
                        + " \"move\": {\"path\": %s, \"bottleneck\": 1, \"edits\": []}}").formatted(ID, path),
                        "expectedHead"),
                Arguments.of("/moves", ("{\"clientActionId\": \"%s\", \"expectedRevision\": 0, \"move\": {\"path\":"
                        + " [{\"edge\": 0, \"direction\": \"FORWARD\"}], \"bottleneck\": 1, \"edits\": []}}")
                        .formatted(ID), "move.path[0].edge"),
                Arguments.of("/moves", ("{\"clientActionId\": \"%s\", \"expectedRevision\": 0, \"move\": {\"path\": %s,"
                        + " \"bottleneck\": 1, \"edits\": [{\"edge\": 1, \"capacity\": 2}]}}").formatted(ID, path),
                        "move.edits[0].direction"),
                Arguments.of("/moves", ("{\"clientActionId\": \"%s\", \"expectedRevision\": 0, \"move\":"
                        + " {\"path\": %s, \"edits\": []}}").formatted(ID, path), "move.bottleneck"),
                Arguments.of("/move-to-step", "{\"clientActionId\": \"%s\", \"expectedRevision\": 0, \"target\": 0}"
                        .formatted(ID), "target"),
                Arguments.of("/final-answer", ("{\"clientActionId\": \"%s\", \"expectedRevision\": 0,"
                        + " \"sourceSide\": [1], \"cutEdges\": [1]}").formatted(ID), "flow"),
                Arguments.of("/final-answer", ("{\"clientActionId\": \"%s\", \"expectedRevision\": 0, \"flow\": 5,"
                        + " \"sourceSide\": [0], \"cutEdges\": [1]}").formatted(ID), "sourceSide"),
                Arguments.of("/final-answer", ("{\"clientActionId\": \"%s\", \"expectedRevision\": 0, \"flow\": 5,"
                        + " \"sourceSide\": [1]}").formatted(ID), "cutEdges"));
    }

    @Test
    void anUnknownDirectionListsTheDirections() throws Exception {
        send("/moves", """
                {"clientActionId": "%s", "expectedRevision": 0,
                 "move": {"path": [{"edge": 1, "direction": "SIDEWAYS"}], "bottleneck": 1, "edits": []}}
                """.formatted(ID))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].message").value("Must be one of: FORWARD, BACKWARD."));

        verifyNoInteractions(findPlayerRound, submit);
    }

    @Test
    void aMalformedActionIdOrRoundNumberIsABadRequest() throws Exception {
        send("/undo", "{\"clientActionId\": \"not-a-uuid\", \"expectedRevision\": 0}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Provide a JSON request body with valid syntax and field types."));
        mvc.perform(get("/api/seats/me/rounds/first/attempt").cookie(SEAT))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").isString());

        verifyNoInteractions(findPlayerRound, undo, getAttempt);
    }

    @ParameterizedTest(name = "{1} for {0}")
    @MethodSource
    void everyGameplayErrorHasItsOwnStatusAndSentence(RuntimeException error, int status) throws Exception {
        when(findPlayerRound.execute(any(), anyInt())).thenReturn(MINE);
        when(undo.execute(anyLong(), anyLong(), any())).thenThrow(error);

        send("/undo", "{\"clientActionId\": \"%s\", \"expectedRevision\": 0}".formatted(ID))
                .andExpect(status().is(status))
                .andExpect(jsonPath("$.message").value(error.getMessage()))
                .andExpect(jsonPath("$.errors").doesNotExist());
    }

    static Stream<Arguments> everyGameplayErrorHasItsOwnStatusAndSentence() {
        return Stream.of(
                Arguments.of(new InvalidAttemptRequestException("Round number must be positive"), 400),
                Arguments.of(new InvalidMoveException("Select a path from S to T."), 400),
                Arguments.of(new InvalidFinalAnswerException("Node 9 is not in this problem."), 400),
                Arguments.of(new NotInGameException(), 401),
                Arguments.of(new UnknownRoundException(), 404),
                Arguments.of(new AttemptNotFoundException(), 404),
                Arguments.of(new StaleAttemptException(), 409),
                Arguments.of(new ClientActionIdReusedException(), 409),
                Arguments.of(new AttemptNotSolvingException(), 409),
                Arguments.of(new HistoryActionRejectedException("Nothing to undo."), 409),
                Arguments.of(new RoundClosedException(), 409),
                Arguments.of(new RoundNotStartedException(), 409));
    }

    @ParameterizedTest
    @EnumSource(MoveStage.class)
    void anIncorrectGuidedMovePointsAtTheStepToFix(MoveStage stage) throws Exception {
        seated();
        String message = "Bottleneck 3 is more than Edge S->2 can carry.";
        when(submit.execute(anyLong(), anyLong(), any())).thenThrow(new IncorrectMoveException(
                new IncorrectMove(stage, Optional.of(forward(1)), message)));

        send("/moves", """
                {"clientActionId": "%s", "expectedRevision": 0, "move": %s}
                """.formatted(ID, FIRST_MOVE_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(message))
                .andExpect(jsonPath("$.errors[0].field").value(switch (stage) {
                    case PATH -> "move.path";
                    case BOTTLENECK -> "move.bottleneck";
                    case RESIDUALS -> "move.edits";
                }))
                .andExpect(jsonPath("$.errors[0].message").value(message));
    }

    private void seated() {
        when(findPlayerRound.execute(Optional.of(TOKEN), 2)).thenReturn(MINE);
    }

    private ResultActions send(String action, String body) throws Exception {
        return mvc.perform(post(ATTEMPT + action).cookie(SEAT).contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }
}
