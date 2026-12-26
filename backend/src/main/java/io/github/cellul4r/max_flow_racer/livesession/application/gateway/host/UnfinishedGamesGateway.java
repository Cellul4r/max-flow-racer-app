package io.github.cellul4r.max_flow_racer.livesession.application.gateway.host;

import java.util.Set;

/** Tells games that are over from games that go on. */
public interface UnfinishedGamesGateway {

    /** Whether at least one of these games has not finished. */
    boolean anyUnfinished(Set<Long> sessionIds);
}
