package io.github.cellul4r.max_flow_racer.account.infrastructure;

import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * What the log says about a failure in the background: the names of the
 * exceptions, such as "MailSendException, ConnectException". Never their
 * messages, because those can quote an email address.
 */
public final class FailureNames {
    private FailureNames() {
    }

    public static String of(Throwable failure) {
        return Stream.iterate(failure, cause -> cause != null, Throwable::getCause)
                .map(cause -> cause.getClass().getSimpleName())
                .collect(Collectors.joining(", "));
    }
}
