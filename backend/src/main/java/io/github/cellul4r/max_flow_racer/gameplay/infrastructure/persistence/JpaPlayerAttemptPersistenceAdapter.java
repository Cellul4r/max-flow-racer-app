package io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import io.github.cellul4r.max_flow_racer.gameplay.application.exception.RoundClosedException;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.AttemptKey;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.PlayerAttemptRepository;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.RoundDoorGateway;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.RoundProblem;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.RoundProblemGateway;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptReply;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.CommandReceipt;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.PlayerAttempt;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.SubmitAugmentation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history.AttemptHistory;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history.AugmentationStep;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history.SavedStep;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history.StepId;
import io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence.entity.AugmentationStepEntity;
import io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence.entity.PlayerAttemptEntity;
import io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence.repository.AttemptCommandJpaRepository;
import io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence.repository.AugmentationStepJpaRepository;
import io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence.repository.PlayerAttemptJpaRepository;

/**
 * JPA implementation of the attempt repository, in the three V4 tables. Each
 * method runs in one adapter-owned transaction.
 *
 * <p>
 * A save first goes through the round door ({@link RoundDoorGateway}), which
 * keeps the round from ending until the save commits; a save into an ended
 * round throws {@link RoundClosedException} and writes nothing (FR-049,
 * FR-112). Saves in one round go through the door together.
 *
 * <p>
 * The save then writes the attempt row with one statement that also checks
 * it: an insert that does nothing when the player already has an attempt in
 * the round (expected revision 0), or an update only from the expected
 * revision. When two saves race, PostgreSQL makes the second wait for the
 * first to commit and then checks again, so the second changes no row and
 * returns false before writing anything else (FR-111, NFR-016). Only then are
 * the new rows inserted: a command row for each action accepted after the
 * expected revision and a step row for each new Submit. Earlier rows are never
 * touched (NFR-017). The keys between the three tables are checked at commit
 * (V4), so their insert order does not matter.
 *
 * <p>
 * A load reads every row in one snapshot (REPEATABLE READ), so a save that
 * commits in between cannot mix two revisions. It rebuilds the attempt through
 * the domain's restore factories, with the round's graph and mode from
 * {@link RoundProblemGateway}. Rows they refuse mean a broken database, not a
 * player error, so the load fails with {@link IllegalStateException}.
 *
 * <p>
 * Not component-scanned: {@code GameplayConfiguration} registers it as the
 * single {@code PlayerAttemptRepository} bean, like every adapter in this
 * project.
 */
public class JpaPlayerAttemptPersistenceAdapter implements PlayerAttemptRepository {

    private final PlayerAttemptJpaRepository attempts;
    private final AugmentationStepJpaRepository steps;
    private final AttemptCommandJpaRepository commands;
    private final RoundProblemGateway roundProblems;
    private final RoundDoorGateway roundDoor;
    private final Clock clock;

    public JpaPlayerAttemptPersistenceAdapter(PlayerAttemptJpaRepository attempts, AugmentationStepJpaRepository steps,
            AttemptCommandJpaRepository commands, RoundProblemGateway roundProblems, RoundDoorGateway roundDoor,
            Clock clock) {
        if (attempts == null || steps == null || commands == null || roundProblems == null || roundDoor == null
                || clock == null) {
            throw new IllegalArgumentException("Repositories, round problems, round door, and clock must not be null");
        }
        this.attempts = attempts;
        this.steps = steps;
        this.commands = commands;
        this.roundProblems = roundProblems;
        this.roundDoor = roundDoor;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Optional<PlayerAttempt> findByKey(AttemptKey key) {
        if (key == null) {
            throw new IllegalArgumentException("Attempt key must not be null");
        }
        return attempts.findByRoundIdAndParticipantId(key.roundId(), key.participantId()).map(this::rebuild);
    }

    @Override
    @Transactional
    public boolean saveIfRevisionMatches(AttemptKey key, long expectedRevision, PlayerAttempt attempt) {
        if (key == null || attempt == null) {
            throw new IllegalArgumentException("Attempt key and attempt must not be null");
        }
        if (expectedRevision < 0 || attempt.revision() <= expectedRevision) {
            throw new IllegalArgumentException("Nothing new to save: the attempt is at revision "
                    + attempt.revision() + ", expected " + expectedRevision + " or before");
        }
        if (!roundDoor.enterIfNotEnded(key.roundId())) {
            throw new RoundClosedException();
        }
        Instant now = clock.instant();
        if (!writeAttemptRow(key, expectedRevision, attempt, now)) {
            return false;
        }
        long attemptId = attempts.findByRoundIdAndParticipantId(key.roundId(), key.participantId())
                .orElseThrow().getId();
        Map<StepId, AugmentationStep> stepsById = attempt.allSteps().stream()
                .collect(Collectors.toMap(AugmentationStep::id, Function.identity()));
        for (CommandReceipt receipt : attempt.receipts()) {
            if (receipt.reply().revision() > expectedRevision) {
                insertRows(attemptId, receipt, stepsById, now);
            }
        }
        return true;
    }

    /**
     * Inserts or moves the attempt row in one checking statement; false when
     * another save got there first.
     */
    private boolean writeAttemptRow(AttemptKey key, long expectedRevision, PlayerAttempt attempt, Instant now) {
        Integer head = AttemptRowMapper.number(attempt.head());
        Integer tail = AttemptRowMapper.number(attempt.tail());
        Instant finishedAt = attempt.finishedAt().orElse(null);
        int changed = expectedRevision == 0
                ? attempts.insertIfAbsent(key.roundId(), key.participantId(), attempt.revision(), head, tail,
                        attempt.status().name(), attempt.incorrectFinalSubmissions(), finishedAt, now)
                : attempts.updateIfRevision(key.roundId(), key.participantId(), expectedRevision, attempt.revision(),
                        head, tail, attempt.status(), attempt.incorrectFinalSubmissions(), finishedAt, now);
        return changed == 1;
    }

    /**
     * The action's command row, and for a Submit the step it made, which its reply
     * names as the new head.
     */
    private void insertRows(long attemptId, CommandReceipt receipt, Map<StepId, AugmentationStep> stepsById,
            Instant now) {
        commands.save(AttemptRowMapper.commandRow(attemptId, receipt, now));
        if (receipt.command() instanceof SubmitAugmentation && receipt.reply() instanceof AttemptReply reply) {
            AugmentationStep made = stepsById.get(reply.head().orElseThrow());
            steps.save(AttemptRowMapper.stepRow(attemptId, made, receipt.command().clientActionId()));
        }
    }

    private PlayerAttempt rebuild(PlayerAttemptEntity row) {
        try {
            // get the round's graph and mode.
            RoundProblem problem = roundProblems.find(row.getRoundId())
                    .orElseThrow(() -> new IllegalStateException("The round has no problem"));

            // map between key and step of augmentation steps
            Map<UUID, SavedStep> stepsByAction = new LinkedHashMap<>();
            for (AugmentationStepEntity step : steps.findByAttemptIdOrderByStepNumber(row.getId())) {
                stepsByAction.put(step.getClientActionId(), AttemptRowMapper.savedStep(step));
            }

            // rebuild the attempt history from the steps and the head/tail step numbers
            // it can redo/undo to get the full history of the attempt
            AttemptHistory history = AttemptHistory.restore(problem.network(), List.copyOf(stepsByAction.values()),
                    AttemptRowMapper.step(row.getHeadStepNumber()), AttemptRowMapper.step(row.getTailStepNumber()));

            // convert from attempt command entity to domain command receipt, and the final
            // resulting revision of the attempt
            List<CommandReceipt> receipts = commands.findByAttemptIdOrderByResultingRevision(row.getId()).stream()
                    .map(command -> AttemptRowMapper.receipt(command, stepsByAction, history))
                    .toList();
            // rebuild the current player attempt from the round's problem, the history, and
            // the command receipts
            return PlayerAttempt.restore(problem.network(), problem.mode(), history, AttemptRowMapper.progress(row),
                    receipts);
        } catch (IllegalArgumentException | IllegalStateException damaged) {
            throw new IllegalStateException("Saved attempt " + row.getId() + " (round " + row.getRoundId()
                    + ", player " + row.getParticipantId() + ") could not be loaded", damaged);
        }
    }
}
