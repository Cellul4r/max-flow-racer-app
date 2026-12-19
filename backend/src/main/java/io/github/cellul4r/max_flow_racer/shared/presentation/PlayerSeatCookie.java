package io.github.cellul4r.max_flow_racer.shared.presentation;

/**
 * The player's seat cookie as every module that reads it knows it: its name
 * and the note each operation shows in the contract. Live-session's
 * {@code SeatCookie} alone issues it, with its flags; gameplay reads it from
 * here, so it never depends on live-session.
 */
public final class PlayerSeatCookie {
    public static final String NAME = "mfr_seat";
    public static final String DESCRIPTION = "Uses the player's seat cookie, which the browser sends by itself.";

    private PlayerSeatCookie() {
    }
}
