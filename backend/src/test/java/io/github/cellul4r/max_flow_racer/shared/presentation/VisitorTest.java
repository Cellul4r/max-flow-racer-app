package io.github.cellul4r.max_flow_racer.shared.presentation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;

/** Whose requests are counted together (SEC-4). */
class VisitorTest {

    @Test
    void twoAddressesAreTwoVisitors() {
        assertNotEquals(visitorAt("203.0.113.7"), visitorAt("203.0.113.8"));
        assertEquals(visitorAt("203.0.113.7"), visitorAt("203.0.113.7"));
    }

    /**
     * One home or phone gets a whole network of them, 2 to the power of 64, and
     * could use a new one each time. Behind a proxy Spring writes them in brackets.
     */
    @ParameterizedTest
    @CsvSource({"2001:db8:1:2::1, 2001:db8:1:2:ffff:ffff:ffff:ffff", "2001:db8:1:2::1, 2001:0DB8:0001:0002:0:0:0:9",
            "fe80::1%eth0, fe80::2", "[2001:db8:1:2::1], [2001:db8:1:2::9]", "[2001:db8:1:2::1], 2001:db8:1:2::9"})
    void oneIpv6NetworkIsOneVisitor(String one, String another) {
        assertEquals(visitorAt(one), visitorAt(another));
    }

    @Test
    void twoIpv6NetworksAreTwoVisitors() {
        assertNotEquals(visitorAt("2001:db8:1:2::1"), visitorAt("2001:db8:1:3::1"));
    }

    /** Some servers write an IPv4 address this way. All of them start alike, so they would be one visitor. */
    @Test
    void anIpv4AddressInsideAnIpv6OneIsStillItself() {
        assertEquals(visitorAt("203.0.113.7"), visitorAt("::ffff:203.0.113.7"));
        assertNotEquals(visitorAt("::ffff:203.0.113.7"), visitorAt("::ffff:203.0.113.8"));
    }

    /** A proxy could pass on anything. It is never looked up as the name of a computer, which would be slow. */
    @ParameterizedTest
    @ValueSource(strings = {"evil.example", "unknown", "12345:", "", "g::1"})
    void whatIsNoAddressStaysAsItIs(String text) {
        assertEquals(text, visitorAt(text));
    }

    /** The server no longer knows it when the browser has already gone. */
    @Test
    void withoutAnAddressItIsStillSomeone() {
        assertEquals("", visitorAt(null));
    }

    private static String visitorAt(String address) {
        var request = new MockHttpServletRequest();
        request.setRemoteAddr(address);
        return Visitor.of(request);
    }
}
