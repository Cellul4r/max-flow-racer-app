package io.github.cellul4r.max_flow_racer.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import tools.jackson.databind.json.JsonMapper;

/** Which requests may change something: ours, and never one that another website sends (SEC-1). */
class OtherWebsitesFilterTest {
    private static final String WEBSITE = "Sec-Fetch-Site";

    private final MockHttpServletResponse response = new MockHttpServletResponse();
    private final MockFilterChain next = new MockFilterChain();

    @Test
    void refusesAChangeThatAnotherWebsiteSends() throws Exception {
        MockHttpServletRequest endGame = request("POST");
        endGame.addHeader(WEBSITE, "cross-site");

        send(endGame);

        assertNull(next.getRequest(), "nothing after the filter may see the request");
        assertEquals(403, response.getStatus());
        assertEquals("application/json", response.getContentType());
        assertEquals("{\"message\":\"This request came from another website, so nothing was changed.\"}",
                response.getContentAsString());
    }

    /** A subdomain or another port of our own address counts too: SameSite cookies trust those. */
    @ParameterizedTest
    @ValueSource(strings = {"same-site", "cross-site", "something-new", ""})
    void refusesEveryoneButUs(String website) throws Exception {
        MockHttpServletRequest endGame = request("POST");
        endGame.addHeader(WEBSITE, website);

        assertRefused(endGame);
    }

    /** "none" is the person themselves, without any website. */
    @ParameterizedTest
    @ValueSource(strings = {"same-origin", "none"})
    void letsOurPagesAndThePersonThrough(String website) throws Exception {
        MockHttpServletRequest endGame = request("POST");
        endGame.addHeader(WEBSITE, website);

        assertGoesThrough(endGame);
    }

    /** Links to us and the way back from Google come from other websites, and only read. */
    @ParameterizedTest
    @ValueSource(strings = {"GET", "HEAD", "OPTIONS"})
    void letsEveryoneRead(String method) throws Exception {
        MockHttpServletRequest link = request(method);
        link.addHeader(WEBSITE, "cross-site");

        assertGoesThrough(link);
    }

    @ParameterizedTest
    @ValueSource(strings = {"PUT", "PATCH", "DELETE"})
    void refusesEveryKindOfChange(String method) throws Exception {
        MockHttpServletRequest change = request(method);
        change.addHeader(WEBSITE, "cross-site");

        assertRefused(change);
    }

    /** Browsers from before 2023 only say the page's address. Without one that they want to tell, it is "null". */
    @ParameterizedTest
    @ValueSource(strings = {"https://evil.example", "https://race.example.com.evil.example",
            "https://sub.race.example.com", "https://race.example.com:9999", "null", ""})
    void refusesAnotherWebsiteInAnOlderBrowser(String origin) throws Exception {
        MockHttpServletRequest endGame = request("POST");
        endGame.addHeader("Host", "race.example.com");
        endGame.addHeader("Origin", origin);

        assertRefused(endGame);
    }

    @ParameterizedTest
    @CsvSource({"https://race.example.com, race.example.com", "http://localhost:5173, localhost:5173",
            "https://race.example.com, Race.Example.COM"})
    void letsOurPagesInAnOlderBrowserThrough(String origin, String host) throws Exception {
        MockHttpServletRequest endGame = request("POST");
        endGame.addHeader("Host", host);
        endGame.addHeader("Origin", origin);

        assertGoesThrough(endGame);
    }

    /** What the newer header says counts, also when the older one looks like us. */
    @Test
    void believesTheNewerHeaderFirst() throws Exception {
        MockHttpServletRequest endGame = request("POST");
        endGame.addHeader(WEBSITE, "same-site");
        endGame.addHeader("Host", "race.example.com");
        endGame.addHeader("Origin", "https://race.example.com");

        assertRefused(endGame);
    }

    /** Without the address that was asked for, there is nothing to compare with. */
    @Test
    void refusesAnOlderBrowserWhenOurOwnAddressIsMissing() throws Exception {
        MockHttpServletRequest endGame = request("POST");
        endGame.addHeader("Origin", "https://race.example.com");

        assertRefused(endGame);
    }

    /** Not a browser, such as curl: it has nobody else's cookies to misuse. */
    @Test
    void letsProgramsThatAreNoBrowserThrough() throws Exception {
        assertGoesThrough(request("POST"));
    }

    private void assertRefused(MockHttpServletRequest request) throws Exception {
        send(request);

        assertNull(next.getRequest(), "nothing after the filter may see the request");
        assertEquals(403, response.getStatus());
    }

    private void assertGoesThrough(MockHttpServletRequest request) throws Exception {
        send(request);

        assertSame(request, next.getRequest());
        assertEquals(200, response.getStatus());
    }

    private void send(MockHttpServletRequest request) throws Exception {
        new OtherWebsitesFilter(new JsonMapper()).doFilter(request, response, next);
    }

    private static MockHttpServletRequest request(String method) {
        return new MockHttpServletRequest(method, "/api/sessions/42/end");
    }
}
