package io.github.cellul4r.max_flow_racer.account.infrastructure.email;

import java.net.URI;
import java.util.Set;

import io.github.cellul4r.max_flow_racer.account.domain.LinkToken;

/**
 * The address of our site, for the links in emails. It comes from the
 * settings and never from a request, because a request can name any site.
 */
public record SiteAddress(String value) {
    private static final Set<String> OWN_COMPUTER = Set.of("localhost", "127.0.0.1");

    public SiteAddress {
        value = value == null ? "" : value.strip().replaceFirst("/$", "");
        if (!isSafe(value)) {
            throw new IllegalArgumentException("Set SITE_URL to the address of the site, like https://example.com");
        }
    }

    /** The page where someone asks for a link to choose a new password. */
    String forgotPassword() {
        return value + "/forgot-password";
    }

    String newPassword(LinkToken link) {
        return withSecret("/new-password", link);
    }

    String confirmEmail(LinkToken link) {
        return withSecret("/confirm-email", link);
    }

    /** Browsers keep what stands after a # to themselves, so the secret never reaches a server's log. */
    private String withSecret(String page, LinkToken link) {
        return value + page + "#" + link.value();
    }

    /** Encrypted, unless it is the developer's own computer, and only the site itself, without a page. */
    private static boolean isSafe(String address) {
        URI uri;
        try {
            uri = URI.create(address);
        } catch (IllegalArgumentException noAddress) {
            return false;
        }
        boolean encrypted = "https".equals(uri.getScheme()) && uri.getHost() != null;
        boolean ownComputer = "http".equals(uri.getScheme()) && uri.getHost() != null
                && OWN_COMPUTER.contains(uri.getHost());
        return (encrypted || ownComputer) && address.equals(uri.getScheme() + "://" + uri.getRawAuthority());
    }
}
