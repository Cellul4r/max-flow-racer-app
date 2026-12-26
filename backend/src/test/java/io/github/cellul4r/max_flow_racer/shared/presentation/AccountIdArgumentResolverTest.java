package io.github.cellul4r.max_flow_racer.shared.presentation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.ServletWebRequest;

class AccountIdArgumentResolverTest {
    private final AccountIdArgumentResolver resolver = new AccountIdArgumentResolver();
    private final MockHttpServletRequest request = new MockHttpServletRequest();

    @Test
    void theAccountIsTheOneThatIsLoggedIn() {
        request.setUserPrincipal(() -> "42");

        assertEquals(42L, resolve());
    }

    /** What the browser typed never counts: neither a header nor a parameter with the same name. */
    @Test
    void whatTheBrowserSendsNeverCounts() {
        request.setUserPrincipal(() -> "42");
        request.addHeader("X-Owner-Id", "7");
        request.addParameter("hostId", "7");

        assertEquals(42L, resolve());
    }

    /** Asking for the account at an open URL is a mistake in the program, and nobody gets through by it. */
    @Test
    void withoutALoginThereIsNoAccount() {
        assertThrows(IllegalStateException.class, this::resolve);
    }

    @Test
    void onlyTheMarkedParameterIsFilledIn() throws Exception {
        assertTrue(resolver.supportsParameter(parameter(0)));
        assertFalse(resolver.supportsParameter(parameter(1)));
    }

    private Object resolve() {
        try {
            return resolver.resolveArgument(parameter(0), null, new ServletWebRequest(request), null);
        } catch (NoSuchMethodException missing) {
            throw new AssertionError(missing);
        }
    }

    private static MethodParameter parameter(int position) throws NoSuchMethodException {
        return new MethodParameter(
                AccountIdArgumentResolverTest.class.getDeclaredMethod("read", long.class, long.class), position);
    }

    @SuppressWarnings("unused")
    private static void read(@AccountId long hostId, long sessionId) {
        // Only its parameters matter.
    }
}
