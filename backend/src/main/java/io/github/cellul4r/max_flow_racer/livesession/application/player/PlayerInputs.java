package io.github.cellul4r.max_flow_racer.livesession.application.player;

import java.util.Optional;

import io.github.cellul4r.max_flow_racer.livesession.application.error.player.InvalidPlayerInputException;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.JoinCode;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Avatar;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Nickname;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.SeatToken;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.SeatTokenDigest;

/**
 * Turns what a player sent into domain values, shared by the player use
 * cases. Bad input becomes an {@link InvalidPlayerInputException} with the
 * sentence for that input; a broken seat cookie simply means "no seat", so a
 * player with a corrupted cookie can still join.
 */
public final class PlayerInputs {
    private PlayerInputs() {
    }

    static JoinCode joinCode(String raw) {
        try {
            return new JoinCode(raw);
        } catch (IllegalArgumentException invalid) {
            throw InvalidPlayerInputException.joinCode();
        }
    }

    static Nickname nickname(String raw) {
        Nickname.problemWith(raw).ifPresent(problem -> {
            throw InvalidPlayerInputException.nickname(problem);
        });
        return Nickname.of(raw);
    }

    static Avatar avatar(Avatar avatar) {
        if (avatar == null) {
            throw InvalidPlayerInputException.avatarMissing();
        }
        return avatar;
    }

    /** The digest of a well-formed seat cookie; empty when there is none or it is malformed. */
    public static Optional<SeatTokenDigest> seatDigest(Optional<String> cookie) {
        try {
            return cookie.map(SeatToken::new).map(SeatToken::digest);
        } catch (IllegalArgumentException malformed) {
            return Optional.empty();
        }
    }
}
