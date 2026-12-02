package io.github.cellul4r.max_flow_racer.gameplay.application.gateway;

/**
 * The single repository of the PlayerAttempt aggregate. It combines the role
 * interfaces so one adapter implements the whole persistence contract, while
 * each use case depends only on the roles it calls (interface segregation).
 *
 * <p>Shared contract for every implementation:
 * <ul>
 * <li>Each load returns a new {@code PlayerAttempt} rebuilt from storage, so
 * two requests never change the same object.</li>
 * <li>Each save runs in one adapter-owned transaction covering the attempt,
 * its new steps, and the new command receipt. A rejected save leaves every row
 * unchanged.</li>
 * <li>Saved steps and receipts are never modified, including abandoned
 * steps (NFR-017).</li>
 * </ul>
 */
public interface PlayerAttemptRepository extends LoadPlayerAttemptGateway, SavePlayerAttemptGateway {
}
