package io.github.cellul4r.max_flow_racer.support;

import static org.junit.jupiter.api.Assertions.fail;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

import org.testcontainers.containers.GenericContainer;

import com.jayway.jsonpath.JsonPath;

/**
 * A real email service for tests, Mailpit, the same one as in development. It
 * takes every email and sends none on. One serves the whole test run, so each
 * test uses its own receivers.
 */
public final class TestInbox {
    private static final int SMTP = 1025;
    private static final int WEB = 8025;
    private static final Duration PATIENCE = Duration.ofSeconds(10);
    private static final TestInbox SHARED = new TestInbox();

    private final GenericContainer<?> mailpit = new GenericContainer<>("axllent/mailpit:v1.35.1")
            .withEnv("MP_DISABLE_VERSION_CHECK", "true").withExposedPorts(SMTP, WEB);
    private final HttpClient http = HttpClient.newHttpClient();

    private TestInbox() {
        mailpit.start();
    }

    public static TestInbox shared() {
        return SHARED;
    }

    public String host() {
        return mailpit.getHost();
    }

    public int port() {
        return mailpit.getMappedPort(SMTP);
    }

    /** The newest email to this address with these words in its subject. It waits, because emails take a moment. */
    public ReceivedEmail await(String to, String subjectWords) {
        long until = System.nanoTime() + PATIENCE.toNanos();
        while (System.nanoTime() < until) {
            for (ReceivedEmail email : emailsTo(to)) {
                if (email.subject().contains(subjectWords)) {
                    return email;
                }
            }
            pause();
        }
        return fail("No email \"" + subjectWords + "\" to " + to + ", only " + emailsTo(to));
    }

    /** What has arrived until now, the newest first. */
    public List<ReceivedEmail> emailsTo(String to) {
        String query = URLEncoder.encode("to:\"" + to + "\"", StandardCharsets.UTF_8);
        List<String> ids = JsonPath.read(get("/api/v1/search?limit=50&query=" + query), "$.messages[*].ID");
        return ids.stream().map(id -> read(get("/api/v1/message/" + id))).toList();
    }

    private static ReceivedEmail read(String json) {
        return new ReceivedEmail(JsonPath.read(json, "$.From.Name"), JsonPath.read(json, "$.From.Address"),
                JsonPath.read(json, "$.To[*].Address"), JsonPath.read(json, "$.Subject"),
                JsonPath.<String>read(json, "$.Text").replace("\r\n", "\n"), JsonPath.read(json, "$.MessageID"));
    }

    private String get(String path) {
        var request = HttpRequest.newBuilder(
                URI.create("http://" + mailpit.getHost() + ":" + mailpit.getMappedPort(WEB) + path)).build();
        try {
            return http.send(request, BodyHandlers.ofString()).body();
        } catch (IOException failure) {
            throw new IllegalStateException(failure);
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(stopped);
        }
    }

    private static void pause() {
        try {
            Thread.sleep(50);
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(stopped);
        }
    }

    public record ReceivedEmail(String fromName, String from, List<String> to, String subject, String text,
            String messageId) {
    }
}
