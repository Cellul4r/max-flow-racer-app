package io.github.cellul4r.max_flow_racer.gameplay.application.gateway;

/**
 * Told after each wrong final answer, retries included, once it has been
 * counted and saved. Live-session implements it, so gameplay never depends on
 * live-session: the host's live board then shows the wrong answer (FR-081,
 * WEB-11a). Only the host hears it; other players do not.
 */
@FunctionalInterface
public interface WrongFinalAnswerGateway {
    void wrongFinalAnswer(long roundId);
}
