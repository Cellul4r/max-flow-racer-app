package io.github.cellul4r.max_flow_racer.livesession.application.live;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.livesession.application.support.RecordingLiveUpdates;
import io.github.cellul4r.max_flow_racer.livesession.application.support.RecordingLiveUpdates.PlayerConnectionChanged;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.live.InMemoryPlayerConnections;

/** LS-6e: the host hears when a player's first connection opens and their last one closes. */
class TrackPlayerConnectionUseCaseTest {
    private static final LiveViewer.Player ALEX = new LiveViewer.Player(7, 3);

    private final InMemoryPlayerConnections connections = new InMemoryPlayerConnections();
    private final RecordingLiveUpdates live = new RecordingLiveUpdates();
    private final TrackPlayerConnectionUseCase track = new TrackPlayerConnectionUseCase(connections, live);

    @Test
    void aPlayersFirstConnectionIsAnnounced() {
        track.connected(ALEX, "tab-1");

        assertEquals(List.of(new PlayerConnectionChanged(3, 7, true)), live.announced());
        assertEquals(true, connections.isConnected(7));
    }

    @Test
    void aSecondTabIsNotAnnounced() {
        track.connected(ALEX, "tab-1");
        track.connected(ALEX, "tab-2");

        assertEquals(List.of(new PlayerConnectionChanged(3, 7, true)), live.announced());
    }

    @Test
    void onlyTheLastClosedTabIsAnnounced() {
        track.connected(ALEX, "tab-1");
        track.connected(ALEX, "tab-2");

        track.disconnected(ALEX, "tab-1");
        assertEquals(List.of(new PlayerConnectionChanged(3, 7, true)), live.announced());

        track.disconnected(ALEX, "tab-2");
        assertEquals(List.of(new PlayerConnectionChanged(3, 7, true), new PlayerConnectionChanged(3, 7, false)),
                live.announced());
    }

    @Test
    void closingAConnectionItNeverSawIsNotAnnounced() {
        track.disconnected(ALEX, "tab-1");

        assertEquals(List.of(), live.announced());
    }

    @Test
    void rejectsMissingInputs() {
        assertThrows(IllegalArgumentException.class, () -> track.connected(null, "tab-1"));
        assertThrows(IllegalArgumentException.class, () -> track.connected(ALEX, null));
        assertThrows(IllegalArgumentException.class, () -> track.connected(ALEX, " "));
        assertThrows(IllegalArgumentException.class, () -> track.disconnected(null, "tab-1"));
        assertThrows(IllegalArgumentException.class, () -> track.disconnected(ALEX, ""));
        assertEquals(List.of(), live.announced());
    }

    @Test
    void rejectsMissingGateways() {
        assertThrows(IllegalArgumentException.class, () -> new TrackPlayerConnectionUseCase(null, live));
        assertThrows(IllegalArgumentException.class, () -> new TrackPlayerConnectionUseCase(connections, null));
    }
}
