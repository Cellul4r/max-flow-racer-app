package io.github.cellul4r.max_flow_racer.account.application;

import io.github.cellul4r.max_flow_racer.account.application.error.WrongCurrentPasswordException;
import io.github.cellul4r.max_flow_racer.account.application.gateway.PasswordHasher;
import io.github.cellul4r.max_flow_racer.account.domain.Password;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordHash;

/** The password that someone who is logged in types again, so nobody at a computer left open can take over. */
final class CurrentPassword {
    private CurrentPassword() {
    }

    /** @throws WrongCurrentPasswordException when the typed password isn't the saved one */
    static void require(String typed, PasswordHash saved, PasswordHasher hasher) {
        if (Password.validate(typed).isPresent() || !hasher.matches(Password.of(typed), saved)) {
            throw new WrongCurrentPasswordException();
        }
    }
}
