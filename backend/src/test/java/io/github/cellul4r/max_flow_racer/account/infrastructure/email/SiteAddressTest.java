package io.github.cellul4r.max_flow_racer.account.infrastructure.email;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/** Where the links in the emails lead. */
class SiteAddressTest {
    @ParameterizedTest
    @ValueSource(strings = {"https://maxflow.example", "https://maxflow.example/", " https://maxflow.example "})
    void linksLeadToThePagesOfTheSite(String typed) {
        assertEquals("https://maxflow.example/forgot-password", new SiteAddress(typed).forgotPassword());
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://localhost:5173", "http://127.0.0.1:5173"})
    void aDevelopersOwnComputerNeedsNoEncryption(String typed) {
        assertEquals(typed + "/forgot-password", new SiteAddress(typed).forgotPassword());
    }

    /** Over http, everyone on the same Wi-Fi could read a secret link. */
    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"http://maxflow.example", "maxflow.example", "https://", "ftp://maxflow.example",
            "https://maxflow.example/app?a=b", "https://maxflow.example/#top", "not an address",
            "http://localhost.maxflow.example"})
    void anythingElseIsRefused(String typed) {
        var refused = assertThrows(IllegalArgumentException.class, () -> new SiteAddress(typed));

        assertTrue(refused.getMessage().contains("SITE_URL"), refused.getMessage());
    }
}
