package io.github.cellul4r.max_flow_racer.gameplay.application.gateway;

/**
 * The single repository of the PlayerAttempt aggregate. It combines the role
 * interfaces so one adapter implements the whole persistence contract, while
 * each use case depends only on the roles it calls (interface segregation).
 *
 * <p>Shared contract for every implementation:
 * <ul>
 * <li>A player has at most one attempt per round, found by its
 * {@link AttemptKey}.</li>
 * <li>Each load returns a new {@code PlayerAttempt} rebuilt from storage, so
 * two requests never change the same object.</li>
 * <li>A save from revision 0 inserts the attempt, and fails when the player
 * already has one in that round; any other save updates it only from the
 * stored revision. A save that fails returns false and writes nothing.</li>
 * <li>Each save runs in one adapter-owned transaction covering the attempt,
 * its new steps, and the new command receipt. A rejected save leaves every row
 * unchanged.</li>
 * <li>Saved steps and receipts are never modified, including abandoned
 * steps (NFR-017).</li>
 * </ul>
 */
public interface PlayerAttemptRepository extends LoadPlayerAttemptGateway, SavePlayerAttemptGateway {
}
