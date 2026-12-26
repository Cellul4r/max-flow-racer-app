package io.github.cellul4r.max_flow_racer.config;

import java.io.IOException;
import java.util.List;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.web.filter.OncePerRequestFilter;

import io.github.cellul4r.max_flow_racer.account.application.PrepareDevelopmentHostUseCase;
import io.github.cellul4r.max_flow_racer.shared.presentation.DevelopmentHost;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Lets a request without a login act as the {@link DevelopmentHost} it names.
 * It counts for this one request and is saved nowhere. A real login comes
 * first. The URLs about one's own account and login don't know it, because it
 * has no password and no end.
 */
final class DevelopmentHostFilter extends OncePerRequestFilter {
    private final DevelopmentHost developmentHost;
    private final PrepareDevelopmentHostUseCase prepareHost;

    DevelopmentHostFilter(DevelopmentHost developmentHost, PrepareDevelopmentHostUseCase prepareHost) {
        this.developmentHost = developmentHost;
        this.prepareHost = prepareHost;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return request.getRequestURI().matches("/api/(accounts|login)(/.*)?");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain next)
            throws ServletException, IOException {
        if (SecurityContextHolder.getContext().getAuthentication() == null) {
            developmentHost.accountFrom(request.getHeader(DevelopmentHost.HEADER)).ifPresent(this::actAs);
        }
        next.doFilter(request, response);
    }

    private void actAs(long accountId) {
        prepareHost.execute(accountId);
        var host = UsernamePasswordAuthenticationToken.authenticated(Long.toString(accountId), null, List.of());
        SecurityContextHolder.setContext(new SecurityContextImpl(host));
    }
}
