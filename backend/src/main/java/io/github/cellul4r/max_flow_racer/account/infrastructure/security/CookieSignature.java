package io.github.cellul4r.max_flow_racer.account.infrastructure.security;

import static java.nio.charset.StandardCharsets.UTF_8;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Optional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Signs a cookie's value with a secret that only the server knows
 * (HMAC-SHA256), as {@code value.signature}. Spring Session keeps the IDs of
 * the logins readable in the database, so without a signature anyone who can
 * read the database, or a backup of it, could use them to be logged in.
 */
public final class CookieSignature {
    private static final int SHORTEST_SECRET = 32;
    private static final String ALGORITHM = "HmacSHA256";
    private static final char SEPARATOR = '.';

    private final SecretKeySpec key;

    /**
     * @throws IllegalArgumentException when the secret is missing or short
     *         enough to guess, so the server does not start with it
     */
    public CookieSignature(String secret) {
        if (secret == null || secret.strip().length() < SHORTEST_SECRET) {
            throw new IllegalArgumentException("Set LOGIN_COOKIE_SECRET to at least " + SHORTEST_SECRET
                    + " random characters, for example with: openssl rand -hex 32");
        }
        this.key = new SecretKeySpec(secret.getBytes(UTF_8), ALGORITHM);
    }

    /** The value with its signature behind it. */
    public String sign(String value) {
        return value + SEPARATOR + signatureOf(value);
    }

    /** The value inside a signed one, or empty when this server did not sign it. */
    public Optional<String> read(String signed) {
        int separator = signed.lastIndexOf(SEPARATOR);
        if (separator < 0) {
            return Optional.empty();
        }
        String value = signed.substring(0, separator);
        return isSame(sign(value), signed) ? Optional.of(value) : Optional.empty();
    }

    /** Takes equally long wherever the difference is, so the time never helps to guess a signature. */
    private static boolean isSame(String expected, String actual) {
        return MessageDigest.isEqual(expected.getBytes(UTF_8), actual.getBytes(UTF_8));
    }

    private String signatureOf(String value) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(key);
            return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(value.getBytes(UTF_8)));
        } catch (GeneralSecurityException missing) {
            throw new IllegalStateException("Every Java has " + ALGORITHM, missing);
        }
    }
}
