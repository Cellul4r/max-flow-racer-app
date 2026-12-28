package io.github.cellul4r.max_flow_racer.support;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * A live connection of somebody who doesn't use our pages (SEC-4): it sends
 * exactly these packets, and nothing by itself. {@link LiveTestClient} is the
 * one that behaves.
 */
public final class RawLivePage implements WebSocket.Listener, AutoCloseable {
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final long WAIT_SECONDS = 15;

    private final BlockingQueue<String> heard = new LinkedBlockingQueue<>();
    private final CompletableFuture<Integer> closed = new CompletableFuture<>();
    private WebSocket connection;

    private RawLivePage() {
    }

    /** Each header is a name and then its value. A refusal is thrown as {@code WebSocketHandshakeException}. */
    public static RawLivePage open(int port, String... headers) throws Exception {
        var page = new RawLivePage();
        WebSocket.Builder handshake = HTTP.newWebSocketBuilder();
        for (int i = 0; i < headers.length; i += 2) {
            handshake.header(headers[i], headers[i + 1]);
        }
        try {
            page.connection = handshake.buildAsync(URI.create("ws://localhost:" + port + "/api/live"), page).join();
        } catch (CompletionException refused) {
            throw (Exception) refused.getCause();
        }
        return page;
    }

    /** One packet. It may hold a part of a message, or many of them; each ends with the character 0. */
    public void send(String packet) {
        connection.sendText(packet, true).join();
    }

    public String nextMessage() throws InterruptedException {
        String message = heard.poll(WAIT_SECONDS, TimeUnit.SECONDS);
        if (message == null) {
            throw new AssertionError("The server said nothing");
        }
        return message;
    }

    /** Waits until the server closes it, and returns its reason as a number. */
    public int awaitClosed() throws Exception {
        return closed.get(WAIT_SECONDS, TimeUnit.SECONDS);
    }

    @Override
    public CompletionStage<?> onText(WebSocket socket, CharSequence text, boolean last) {
        heard.add(text.toString());
        socket.request(1);
        return null;
    }

    @Override
    public CompletionStage<?> onClose(WebSocket socket, int status, String reason) {
        closed.complete(status);
        return null;
    }

    @Override
    public void onError(WebSocket socket, Throwable error) {
        closed.completeExceptionally(error);
    }

    @Override
    public void close() {
        connection.abort();
    }
}
