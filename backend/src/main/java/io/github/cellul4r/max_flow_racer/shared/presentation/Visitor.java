package io.github.cellul4r.max_flow_racer.shared.presentation;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Objects;
import java.util.regex.Pattern;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Whose requests are counted together (SEC-4): everyone who comes from one
 * internet address, so a whole school is one visitor. We can't tell them
 * apart by anything that they send themselves, such as a cookie, because
 * whoever wants to get around a limit leaves it out.
 *
 * <p>On our real server every request comes from nginx, and Spring puts the
 * address that nginx saw in its place (SEC-4a, application-production.properties).
 */
public final class Visitor {
    private static final Pattern IPV6 = Pattern.compile("[0-9a-fA-F:]+:[0-9a-fA-F:.]*");
    private static final int NETWORK_BYTES = 8;

    private Visitor() {
    }

    public static String of(HttpServletRequest request) {
        String address = Objects.requireNonNullElse(request.getRemoteAddr(), "");
        String bare = withoutBrackets(address).split("%", 2)[0];
        return IPV6.matcher(bare).matches() ? networkOf(bare) : address;
    }

    /** Spring writes an IPv6 address from the proxy's header like in a URL: {@code [2001:db8::1]}. */
    private static String withoutBrackets(String address) {
        return address.startsWith("[") && address.endsWith("]") ? address.substring(1, address.length() - 1) : address;
    }

    /** One home or phone gets a whole IPv6 network, so all its addresses count as one. */
    private static String networkOf(String address) {
        try {
            InetAddress read = InetAddress.getByName(address);
            return read instanceof Inet6Address
                    ? HexFormat.of().formatHex(Arrays.copyOf(read.getAddress(), NETWORK_BYTES))
                    : read.getHostAddress();
        } catch (UnknownHostException notAnAddress) {
            return address;
        }
    }
}
