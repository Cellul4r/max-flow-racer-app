package io.github.cellul4r.max_flow_racer.account.presentation;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import jakarta.servlet.FilterChain;

class LoginTimeLimitFilterTest {

    /** Afterwards would be too late: the controller would still answer someone whose login is over. */
    @Test
    void endsALoginThatIsOverBeforeAnythingElseSeesTheRequest() throws Exception {
        var loginSession = mock(LoginSession.class);
        var next = mock(FilterChain.class);
        var request = new MockHttpServletRequest();
        var response = new MockHttpServletResponse();

        new LoginTimeLimitFilter(loginSession).doFilter(request, response, next);

        var order = inOrder(loginSession, next);
        order.verify(loginSession).endIfOver(request);
        order.verify(next).doFilter(request, response);
    }

    @Test
    void theyNeedTheirParts() {
        assertThrows(IllegalArgumentException.class, () -> new LoginTimeLimitFilter(null));
        assertThrows(IllegalArgumentException.class, () -> new LoginSession(null));
    }
}
