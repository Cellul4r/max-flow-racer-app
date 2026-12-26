package io.github.cellul4r.max_flow_racer.livesession.presentation.live;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Optional;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.livesession.application.live.LiveChannel;

/** LS-6a: the two topics of a game, and reading them back from a SUBSCRIBE destination. */
class LiveTopicsTest {

    @Test
    void namesTheGameAndHostTopics() {
        assertEquals("/topic/games/42", LiveTopics.game(42));
        assertEquals("/topic/games/42/host", LiveTopics.host(42));
    }

    @Test
    void readsTheChannelBack() {
        assertEquals(Optional.of(LiveChannel.everyone(42)), LiveTopics.parse("/topic/games/42"));
        assertEquals(Optional.of(LiveChannel.hostOnly(42)), LiveTopics.parse("/topic/games/42/host"));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "/topic/games", "/topic/games/", "/topic/games/0", "/topic/games/-1",
            "/topic/games/abc", "/topic/games/42/", "/topic/games/42/hosts", "/topic/games/42/host/x",
            "/topic/games/042", "/topic/games/99999999999999999999", "/queue/games/42", "/user/queue/seat",
            "/topic/games/42/../43"})
    void anythingElseIsNoChannel(String destination) {
        assertEquals(Optional.empty(), LiveTopics.parse(destination));
    }

    @Test
    void topicsNeedAPositiveGame() {
        assertThrows(IllegalArgumentException.class, () -> LiveTopics.game(0));
        assertThrows(IllegalArgumentException.class, () -> LiveTopics.host(-1));
    }
}
