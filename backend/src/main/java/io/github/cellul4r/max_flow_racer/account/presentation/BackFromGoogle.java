package io.github.cellul4r.max_flow_racer.account.presentation;

import java.io.IOException;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.util.StringUtils;

import io.github.cellul4r.max_flow_racer.account.application.LogInWithGoogleUseCase;
import io.github.cellul4r.max_flow_racer.account.application.error.GoogleEmailNotConfirmedException;
import io.github.cellul4r.max_flow_racer.account.application.error.GoogleLoginRefusedException;
import io.github.cellul4r.max_flow_racer.account.domain.Account;
import io.github.cellul4r.max_flow_racer.account.domain.Email;
import io.github.cellul4r.max_flow_racer.account.domain.GoogleIdentity;
import io.github.cellul4r.max_flow_racer.shared.FailureNames;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * What happens when the browser comes back from Google. Spring Security has
 * checked by then that it left from here and that Google signed the note about
 * the person. The browser goes on to the host's games, or to the login page
 * with the reason. It is a person's browser and not a script, so it always
 * gets a page and never JSON.
 */
public final class BackFromGoogle implements AuthenticationSuccessHandler, AuthenticationFailureHandler {
    private static final Logger LOG = LoggerFactory.getLogger(BackFromGoogle.class);

    private static final String MY_GAMES = "/host/games";
    private static final String LOGIN_WITH_REASON = "/login?google=";
    private static final String CANCELLED = "cancelled";
    private static final String USE_PASSWORD = "use-password";
    private static final String EMAIL_NOT_CONFIRMED = "email-not-confirmed";
    private static final String FAILED = "failed";

    /**
     * An old, repeated or made-up address. Anybody can cause these, so they
     * would only fill the log. Another attempt may still be on its way, after
     * a second click, so it is kept.
     */
    private static final Set<String> NO_ATTEMPT =
            Set.of("authorization_request_not_found", OAuth2ErrorCodes.INVALID_REQUEST);

    private final LogInWithGoogleUseCase logIn;
    private final LoginSession loginSession;
    private final String site;

    /** {@code site} is the address of our site, from the settings and never from the request. */
    public BackFromGoogle(LogInWithGoogleUseCase logIn, LoginSession loginSession, String site) {
        if (logIn == null || loginSession == null || site == null) {
            throw new IllegalArgumentException("Coming back from Google needs all its parts");
        }
        this.logIn = logIn;
        this.loginSession = loginSession;
        this.site = site;
    }

    /** From here on it is a login like any other: only our number of the account is remembered. */
    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
            Authentication authentication) throws IOException {
        try {
            Account account = logIn.execute(identityOf((OidcUser) authentication.getPrincipal()));
            loginSession.start(account.id(), request, response);
            response.sendRedirect(site + MY_GAMES);
        } catch (GoogleLoginRefusedException refused) {
            backToLogin(USE_PASSWORD, request, response);
        } catch (GoogleEmailNotConfirmedException unconfirmed) {
            backToLogin(EMAIL_NOT_CONFIRMED, request, response);
        } catch (RuntimeException unexpected) {
            LOG.error("Logging in with Google failed: {}", FailureNames.of(unexpected));
            backToLogin(FAILED, request, response);
        }
    }

    @Override
    public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
            AuthenticationException failure) throws IOException {
        String problem = nameOf(failure);
        if (NO_ATTEMPT.contains(problem)) {
            showLogin(FAILED, response);
        } else if (OAuth2ErrorCodes.ACCESS_DENIED.equals(problem)) {
            backToLogin(CANCELLED, request, response);
        } else {
            LOG.warn("Logging in with Google failed: {} ({})", problem, FailureNames.of(failure));
            backToLogin(FAILED, request, response);
        }
    }

    private void backToLogin(String reason, HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        loginSession.endUnlessLoggedIn(request);
        showLogin(reason, response);
    }

    private void showLogin(String reason, HttpServletResponse response) throws IOException {
        response.sendRedirect(site + LOGIN_WITH_REASON + reason);
    }

    /** {@code hd} is the domain of the school or company that manages the address at Google. */
    private static GoogleIdentity identityOf(OidcUser person) {
        return new GoogleIdentity(person.getSubject(), Email.of(person.getEmail()),
                Boolean.TRUE.equals(person.getEmailVerified()), StringUtils.hasText(person.getClaimAsString("hd")));
    }

    /** The browser can bring any text as the name of an error, so only one that looks like a name is used. */
    private static String nameOf(AuthenticationException failure) {
        return failure instanceof OAuth2AuthenticationException google
                && google.getError().getErrorCode().matches("[a-z_]{1,50}") ? google.getError().getErrorCode()
                : "unknown";
    }
}
