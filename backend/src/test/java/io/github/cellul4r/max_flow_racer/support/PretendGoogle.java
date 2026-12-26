package io.github.cellul4r.max_flow_racer.support;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.web.util.UriComponentsBuilder;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSSigner;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Google for tests, on this computer. It checks what the real one checks: our
 * ID and secret, the address to come back to, and that whoever swaps the code
 * also started the login. Then it answers with a signed note about the person.
 * A test can make it answer something wrong, or nothing at all.
 */
public final class PretendGoogle {
    public static final String CLIENT_ID = "our-id.apps.googleusercontent.com";
    public static final String CLIENT_SECRET = "our-secret";
    public static final String COME_BACK_TO = "http://localhost:5173/api/login/google/callback";

    private final Map<String, SignIn> codes = new ConcurrentHashMap<>();
    private final HttpServer server;

    private RSAKey key;
    private Consumer<JWTClaimsSet.Builder> change;
    private JWSSigner signer;
    private JWSAlgorithm algorithm;
    private int strangeStatus;
    private String strangeAnswer;
    private String silentPath;

    /** Somebody with a Google account. {@code workspace} is the domain of their school, or null. */
    public record Person(String id, String email, boolean emailChecked, String workspace) {
        public static Person atSchool(String id, String email) {
            return new Person(id, email, true, email.substring(email.indexOf('@') + 1));
        }
    }

    private record SignIn(Person person, String nonce, String challenge) {
    }

    public PretendGoogle() {
        try {
            server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        } catch (IOException noPort) {
            throw new IllegalStateException(noPort);
        }
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.createContext("/token", this::swapCode);
        server.createContext("/certs", exchange ->
                answer(exchange, 200, new JWKSet(key.toPublicJWK()).toString()));
        server.start();
        changeKey();
    }

    /** Google signs with another key every few weeks, so our site has to ask for it. */
    public void changeKey() {
        key = newKey();
        behaveWell();
    }

    public void behaveWell() {
        change = claims -> {
        };
        try {
            signer = new RSASSASigner(key);
        } catch (JOSEException unusableKey) {
            throw new IllegalStateException(unusableKey);
        }
        algorithm = JWSAlgorithm.RS256;
        strangeAnswer = null;
        silentPath = "";
    }

    /** The real Google's settings, but at the addresses of this one. */
    public ClientRegistration.Builder addresses() {
        return CommonOAuth2Provider.GOOGLE.getBuilder("google").tokenUri(url("/token")).jwkSetUri(url("/certs"));
    }

    /**
     * The person picks their account on Google's page, which our site sent the
     * browser to. Returns where Google sends the browser then, without the
     * address of the site.
     */
    public URI signIn(String page, Person person) {
        Map<String, String> asked = UriComponentsBuilder.fromUriString(page).build().getQueryParams()
                .toSingleValueMap();
        assertEquals(CLIENT_ID, asked.get("client_id"));
        assertEquals(COME_BACK_TO, decoded(asked.get("redirect_uri")));
        assertEquals("code", asked.get("response_type"));
        String code = "4/" + UUID.randomUUID();
        codes.put(code, new SignIn(person, asked.get("nonce"), asked.get("code_challenge")));
        return comeBack(asked.get("state"), "code", code);
    }

    /** The person clicks "Cancel" on Google's page. */
    public URI cancel(String page) {
        String state = UriComponentsBuilder.fromUriString(page).build().getQueryParams().getFirst("state");
        return comeBack(state, "error", "access_denied");
    }

    public static URI comeBack(String state, String name, String value) {
        return URI.create("/api/login/google/callback?state=" + state + "&" + name + "=" + value);
    }

    /** From now on the note says something else. */
    public void lie(Consumer<JWTClaimsSet.Builder> lie) {
        change = lie;
    }

    /** From now on somebody else signs the notes, under Google's name. */
    public void signWith(JWSAlgorithm otherAlgorithm, JWSSigner stranger) {
        algorithm = otherAlgorithm;
        signer = stranger;
    }

    /** From now on this is all it says when our site wants to swap a code. */
    public void answerStrangely(int status, String answer) {
        strangeStatus = status;
        strangeAnswer = answer;
    }

    /** From now on it takes the question at /token or /certs and never answers. */
    public void neverAnswer(String path) {
        silentPath = path;
    }

    public static RSAKey newKey() {
        try {
            return new RSAKeyGenerator(2048).keyID(UUID.randomUUID().toString()).generate();
        } catch (JOSEException noKey) {
            throw new IllegalStateException(noKey);
        }
    }

    private void swapCode(HttpExchange exchange) throws IOException {
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        Map<String, String> sent = UriComponentsBuilder.fromUriString("?" + body).build().getQueryParams()
                .toSingleValueMap();
        String ourLogin = "Basic " + Base64.getEncoder().encodeToString(
                (CLIENT_ID + ":" + CLIENT_SECRET).getBytes(StandardCharsets.UTF_8));
        if (strangeAnswer != null) {
            answer(exchange, strangeStatus, strangeAnswer);
            return;
        }
        SignIn signIn = codes.remove(decoded(sent.get("code")));
        if (signIn == null || !ourLogin.equals(exchange.getRequestHeaders().getFirst("Authorization"))
                || !COME_BACK_TO.equals(decoded(sent.get("redirect_uri")))
                || !signIn.challenge().equals(challengeOf(sent.get("code_verifier")))) {
            answer(exchange, 400, "{\"error\": \"invalid_grant\"}");
            return;
        }
        answer(exchange, 200, """
                {"access_token": "googles-key", "expires_in": 3599, "scope": "openid email", "token_type": "Bearer",
                 "id_token": "%s"}
                """.formatted(note(signIn)));
    }

    /** What the real note says: https://developers.google.com/identity/openid-connect/openid-connect. */
    private String note(SignIn signIn) {
        Instant now = Instant.now();
        var claims = new JWTClaimsSet.Builder().issuer("https://accounts.google.com").audience(CLIENT_ID)
                .claim("azp", CLIENT_ID).subject(signIn.person().id()).claim("email", signIn.person().email())
                .claim("email_verified", signIn.person().emailChecked()).claim("nonce", signIn.nonce())
                .issueTime(Date.from(now)).expirationTime(Date.from(now.plusSeconds(3600)));
        if (signIn.person().workspace() != null) {
            claims.claim("hd", signIn.person().workspace());
        }
        change.accept(claims);
        var note = new SignedJWT(new JWSHeader.Builder(algorithm).keyID(key.getKeyID()).build(), claims.build());
        try {
            note.sign(signer);
        } catch (JOSEException unusableKey) {
            throw new IllegalStateException(unusableKey);
        }
        return note.serialize();
    }

    private void answer(HttpExchange exchange, int status, String json) throws IOException {
        if (exchange.getRequestURI().getPath().equals(silentPath)) {
            return;
        }
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, body.length);
        exchange.getResponseBody().write(body);
        exchange.close();
    }

    private String url(String path) {
        return "http://127.0.0.1:" + server.getAddress().getPort() + path;
    }

    private static String decoded(String value) {
        return value == null ? "" : URLDecoder.decode(value, StandardCharsets.UTF_8);
    }

    private static String challengeOf(String verifier) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(String.valueOf(verifier).getBytes(StandardCharsets.US_ASCII));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
