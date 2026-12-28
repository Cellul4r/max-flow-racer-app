package io.github.cellul4r.max_flow_racer.config.limits;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import jakarta.servlet.ServletInputStream;
import tools.jackson.databind.json.JsonMapper;

/** What is too large is refused by its size alone, before anybody reads it (SEC-4). */
class TooLargeRequestsFilterTest {
    private static final int MOST = 65_536;

    private final AtomicInteger reachedTheServer = new AtomicInteger();
    private final TooLargeRequestsFilter filter = new TooLargeRequestsFilter(new JsonMapper());

    @ParameterizedTest
    @ValueSource(longs = {0, 1, 4_000, MOST})
    void whatFitsIsPassedOn(long size) throws Exception {
        assertEquals(200, send(ofSize(size)).getStatus());
        assertEquals(1, reachedTheServer.get());
    }

    /** The last one is larger than an int can say. */
    @ParameterizedTest
    @ValueSource(longs = {MOST + 1, 100_000_000, 5_000_000_000L})
    void whatIsTooLargeIsRefusedWithoutReadingIt(long size) throws Exception {
        MockHttpServletResponse refused = send(ofSize(size));

        assertEquals(413, refused.getStatus());
        assertEquals("application/json", refused.getContentType());
        assertEquals("{\"message\":\"This request is too large.\"}", refused.getContentAsString());
        assertEquals(0, reachedTheServer.get());
    }

    /** It comes in pieces, and nobody knows how many. */
    @ParameterizedTest
    @CsvSource({"chunked", "Chunked", "'gzip, chunked'"})
    void whoeverDoesNotSayTheSizeIsRefused(String encoding) throws Exception {
        MockHttpServletRequest inPieces = ofSize(-1);
        inPieces.addHeader("Transfer-Encoding", encoding);

        MockHttpServletResponse refused = send(inPieces);

        assertEquals(411, refused.getStatus());
        assertEquals("application/json", refused.getContentType());
        assertEquals("{\"message\":\"This request doesn't say how large it is.\"}", refused.getContentAsString());
        assertEquals(0, reachedTheServer.get());
    }

    /** Such as reading a page, or logging out. */
    @Test
    void aRequestWithoutContentIsPassedOn() throws Exception {
        assertEquals(200, send(ofSize(-1)).getStatus());
        assertEquals(1, reachedTheServer.get());
    }

    private MockHttpServletResponse send(MockHttpServletRequest request) throws Exception {
        var response = new MockHttpServletResponse();
        filter.doFilter(request, response, (seen, reply) -> reachedTheServer.incrementAndGet());
        return response;
    }

    /** A request that says this size, and that fails the test when somebody reads it. */
    private static MockHttpServletRequest ofSize(long size) {
        return new MockHttpServletRequest("POST", "/api/login") {
            @Override
            public long getContentLengthLong() {
                return size;
            }

            @Override
            public int getContentLength() {
                return size > Integer.MAX_VALUE ? -1 : (int) size;
            }

            @Override
            public ServletInputStream getInputStream() {
                throw new AssertionError("Somebody read the content");
            }
        };
    }
}
