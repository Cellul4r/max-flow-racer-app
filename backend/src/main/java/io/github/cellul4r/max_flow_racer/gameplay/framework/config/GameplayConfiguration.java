package io.github.cellul4r.max_flow_racer.gameplay.framework.config;

import java.time.Clock;
import java.util.Map;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.gameplay.application.AttemptActionRunner;
import io.github.cellul4r.max_flow_racer.gameplay.application.FindPlayerRoundUseCase;
import io.github.cellul4r.max_flow_racer.gameplay.application.GetPlayerAttemptUseCase;
import io.github.cellul4r.max_flow_racer.gameplay.application.MoveToStepUseCase;
import io.github.cellul4r.max_flow_racer.gameplay.application.RedoAugmentationUseCase;
import io.github.cellul4r.max_flow_racer.gameplay.application.RestartAttemptUseCase;
import io.github.cellul4r.max_flow_racer.gameplay.application.SubmitAugmentationUseCase;
import io.github.cellul4r.max_flow_racer.gameplay.application.SubmitFinalAnswerUseCase;
import io.github.cellul4r.max_flow_racer.gameplay.application.UndoAugmentationUseCase;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.ActiveRoundGateway;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.PlayerFinishedGateway;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.PlayerAttemptRepository;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.PlayerRoundGateway;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.RoundAttemptsGateway;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.RoundDoorGateway;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.RoundPenaltiesGateway;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.RoundProblemGateway;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.WrongFinalAnswerGateway;
import io.github.cellul4r.max_flow_racer.gameplay.domain.finalanswer.FinalAnswerChecker;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.ChallengeMoveValidation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.MoveValidations;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.guided.GuidedMoveValidation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.structure.MoveStructureChecker;
import io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence.JpaPlayerAttemptPersistenceAdapter;
import io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence.JpaRoundAttemptsAdapter;
import io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence.repository.AttemptCommandJpaRepository;
import io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence.repository.AugmentationStepJpaRepository;
import io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence.repository.PlayerAttemptJpaRepository;

/**
 * Picks the real class behind each gameplay port, builds the move rules once,
 * and hands them with the shared runner to the six player-action use cases,
 * next to the read of the player's attempt. The round lookup, the round door,
 * the round clock, the penalty setting, the all-finished check, and the seat
 * lookup come from live-session's configuration, so gameplay never depends on it;
 * live-session's end-round transaction uses the round's attempts from here.
 */
@Configuration
public class GameplayConfiguration {

    /**
     * One adapter serves loading and saving. Declared as the combined type, so
     * a bean that needs only one role finds it even when Spring creates that
     * bean first.
     */
    @Bean
    PlayerAttemptRepository playerAttemptRepository(PlayerAttemptJpaRepository attempts,
            AugmentationStepJpaRepository steps, AttemptCommandJpaRepository commands,
            RoundProblemGateway roundProblems, RoundDoorGateway roundDoor, Clock clock) {
        return new JpaPlayerAttemptPersistenceAdapter(attempts, steps, commands, roundProblems, roundDoor, clock);
    }

    /** Ending a round reads and closes its attempts through this port, inside live-session's transaction. */
    @Bean
    RoundAttemptsGateway roundAttemptsGateway(PlayerAttemptJpaRepository attempts) {
        return new JpaRoundAttemptsAdapter(attempts);
    }

    /** The well-formedness rules every move passes first, in either mode. */
    @Bean
    MoveStructureChecker moveStructureChecker() {
        return new MoveStructureChecker();
    }

    /** Guided Mode's exact-move rules; the final-answer checker replays the moves with the same rules. */
    @Bean
    GuidedMoveValidation guidedMoveValidation(MoveStructureChecker structure) {
        return new GuidedMoveValidation(structure);
    }

    /** One validation per game mode, so a use case asks for the round's mode instead of branching. */
    @Bean
    MoveValidations moveValidations(GuidedMoveValidation guided, MoveStructureChecker structure) {
        return new MoveValidations(Map.of(
                GameMode.GUIDED, guided,
                GameMode.CHALLENGE, new ChallengeMoveValidation(structure)));
    }

    /** Marks every final answer strictly, in either mode. */
    @Bean
    FinalAnswerChecker finalAnswerChecker(GuidedMoveValidation exactMoves) {
        return new FinalAnswerChecker(exactMoves);
    }

    /** The seat cookie and round number become the player's own attempt key, before any action. */
    @Bean
    FindPlayerRoundUseCase findPlayerRoundUseCase(PlayerRoundGateway players) {
        return new FindPlayerRoundUseCase(players);
    }

    /** The player's position after a reload, once the round has started; it only reads, so it gets no save role. */
    @Bean
    GetPlayerAttemptUseCase getPlayerAttemptUseCase(PlayerAttemptRepository attempts,
            RoundProblemGateway roundProblems, ActiveRoundGateway rounds, RoundPenaltiesGateway penalties,
            Clock clock) {
        return new GetPlayerAttemptUseCase(attempts, roundProblems, rounds, penalties, clock);
    }

    /** The steps every player action shares; one repository serves both the load and the save role. */
    @Bean
    AttemptActionRunner attemptActionRunner(PlayerAttemptRepository attempts, RoundProblemGateway roundProblems,
            ActiveRoundGateway rounds, Clock clock) {
        return new AttemptActionRunner(attempts, attempts, roundProblems, rounds, clock);
    }

    @Bean
    SubmitAugmentationUseCase submitAugmentationUseCase(AttemptActionRunner actions, MoveValidations validations) {
        return new SubmitAugmentationUseCase(actions, validations);
    }

    @Bean
    UndoAugmentationUseCase undoAugmentationUseCase(AttemptActionRunner actions) {
        return new UndoAugmentationUseCase(actions);
    }

    @Bean
    RedoAugmentationUseCase redoAugmentationUseCase(AttemptActionRunner actions) {
        return new RedoAugmentationUseCase(actions);
    }

    @Bean
    MoveToStepUseCase moveToStepUseCase(AttemptActionRunner actions) {
        return new MoveToStepUseCase(actions);
    }

    @Bean
    RestartAttemptUseCase restartAttemptUseCase(AttemptActionRunner actions) {
        return new RestartAttemptUseCase(actions);
    }

    @Bean
    SubmitFinalAnswerUseCase submitFinalAnswerUseCase(AttemptActionRunner actions, FinalAnswerChecker checker,
            PlayerFinishedGateway playerFinished, WrongFinalAnswerGateway wrongAnswers) {
        return new SubmitFinalAnswerUseCase(actions, checker, playerFinished, wrongAnswers);
    }
}
