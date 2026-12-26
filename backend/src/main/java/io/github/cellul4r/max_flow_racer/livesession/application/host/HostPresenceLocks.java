package io.github.cellul4r.max_flow_racer.livesession.application.host;

/**
 * Lets everything about one game's host happen one at a time (LS-7c, LS-7d):
 * a watcher coming or leaving with the write and "back" it leads to, and the
 * job telling players the host is away. So players always hear "away" and
 * "back" in the order they happened, and are never left waiting for a host
 * who is there.
 *
 * <p>Games share 64 locks by their ID (lock striping), so another game rarely
 * waits, and only for a moment, and no lock has to be created or cleaned up
 * per game.
 *
 * <p>The locks are in memory, which fits the one backend instance the
 * architecture runs, like the watchers themselves. Closing a game and saving
 * its host's return do not rely on them: those lock the game's database row.
 */
public final class HostPresenceLocks {
    private static final int LOCKS = 64;

    private final Object[] locks = new Object[LOCKS];

    public HostPresenceLocks() {
        for (int index = 0; index < LOCKS; index++) {
            locks[index] = new Object();
        }
    }

    /** Runs the action while holding this game's lock. */
    public void withLock(long gameId, Runnable action) {
        synchronized (locks[(int) Math.floorMod(gameId, (long) LOCKS)]) {
            action.run();
        }
    }
}
