package io.github.cellul4r.max_flow_racer.livesession.presentation.live;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.cellul4r.max_flow_racer.livesession.application.live.LiveChannel;

/**
 * The STOMP topics of a game (LS-6a): {@code /topic/games/{id}} for everybody
 * in it and {@code /topic/games/{id}/host} for its host. {@link #parse} reads
 * a SUBSCRIBE destination back, and anything that is not exactly one of them
 * is no channel.
 */
public final class LiveTopics {
    public static final String PREFIX = "/topic";
    private static final Pattern GAME_TOPIC = Pattern.compile("/topic/games/([1-9][0-9]{0,17})(/host)?");

    private LiveTopics() {
    }

    public static String game(long sessionId) {
        return PREFIX + "/games/" + requirePositive(sessionId);
    }

    public static String host(long sessionId) {
        return game(sessionId) + "/host";
    }

    public static Optional<LiveChannel> parse(String destination) {
        if (destination == null) {
            return Optional.empty();
        }
        Matcher topic = GAME_TOPIC.matcher(destination);
        if (!topic.matches()) {
            return Optional.empty();
        }
        long sessionId = Long.parseLong(topic.group(1));
        return Optional.of(topic.group(2) == null ? LiveChannel.everyone(sessionId) : LiveChannel.hostOnly(sessionId));
    }

    private static long requirePositive(long sessionId) {
        if (sessionId <= 0) {
            throw new IllegalArgumentException("Game ID must be positive");
        }
        return sessionId;
    }
}
