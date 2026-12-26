package io.github.cellul4r.max_flow_racer.account.framework.config;

import java.time.Clock;
import java.time.Duration;

import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.session.Session;
import org.springframework.session.SessionRepository;
import org.springframework.session.web.http.SessionRepositoryFilter;

import io.github.cellul4r.max_flow_racer.account.application.ChangePasswordUseCase;
import io.github.cellul4r.max_flow_racer.account.application.CheckLoginUseCase;
import io.github.cellul4r.max_flow_racer.account.application.GetAccountUseCase;
import io.github.cellul4r.max_flow_racer.account.application.LogInUseCase;
import io.github.cellul4r.max_flow_racer.account.application.PrepareDevelopmentHostUseCase;
import io.github.cellul4r.max_flow_racer.account.application.RegisterAccountUseCase;
import io.github.cellul4r.max_flow_racer.account.application.gateway.AccountRepository;
import io.github.cellul4r.max_flow_racer.account.application.gateway.ChangePasswordGateway;
import io.github.cellul4r.max_flow_racer.account.application.gateway.CreateAccountGateway;
import io.github.cellul4r.max_flow_racer.account.application.gateway.DevelopmentAccountGateway;
import io.github.cellul4r.max_flow_racer.account.application.gateway.FindAccountGateway;
import io.github.cellul4r.max_flow_racer.account.application.gateway.FindPasswordLoginGateway;
import io.github.cellul4r.max_flow_racer.account.application.gateway.LoginsGateway;
import io.github.cellul4r.max_flow_racer.account.application.gateway.PasswordHasher;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.JpaAccountPersistenceAdapter;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.JpaDevelopmentAccountAdapter;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.SpringSessionLoginsAdapter;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.repository.AccountJpaRepository;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.repository.PasswordCredentialJpaRepository;
import io.github.cellul4r.max_flow_racer.account.infrastructure.security.Argon2PasswordHasher;
import io.github.cellul4r.max_flow_racer.account.infrastructure.security.LimitedPasswordHasher;
import io.github.cellul4r.max_flow_racer.account.presentation.LoginSession;
import io.github.cellul4r.max_flow_racer.account.presentation.LoginTimeLimitFilter;
import io.github.cellul4r.max_flow_racer.account.presentation.NotLoggedInEntryPoint;
import tools.jackson.databind.json.JsonMapper;

@Configuration
public class AccountConfiguration {
    /** Each hash needs 19 MiB, so this many need about 76 MiB together. */
    private static final int HASHES_AT_ONCE = 4;
    /** About 60 people at the same moment all get their turn within this time. */
    private static final Duration LONGEST_WAIT = Duration.ofSeconds(2);

    @Bean
    public AccountRepository accountRepository(AccountJpaRepository accounts,
            PasswordCredentialJpaRepository passwords) {
        return new JpaAccountPersistenceAdapter(accounts, passwords);
    }

    @Bean
    public PasswordHasher passwordHasher() {
        return new LimitedPasswordHasher(new Argon2PasswordHasher(), HASHES_AT_ONCE, LONGEST_WAIT);
    }

    @Bean
    public RegisterAccountUseCase registerAccountUseCase(PasswordHasher hasher, CreateAccountGateway accounts,
            Clock clock) {
        return new RegisterAccountUseCase(hasher, accounts, clock);
    }

    @Bean
    public GetAccountUseCase getAccountUseCase(FindAccountGateway accounts) {
        return new GetAccountUseCase(accounts);
    }

    @Bean
    public LoginSession loginSession(Clock clock) {
        return new LoginSession(clock);
    }

    /** After Spring Session, which finds the login, and before Spring Security, which asks who it is. */
    @Bean
    public FilterRegistrationBean<LoginTimeLimitFilter> loginTimeLimit(LoginSession loginSession) {
        var filter = new FilterRegistrationBean<>(new LoginTimeLimitFilter(loginSession));
        filter.setOrder(SessionRepositoryFilter.DEFAULT_ORDER + 1);
        return filter;
    }

    @Bean
    public AuthenticationEntryPoint notLoggedInEntryPoint(JsonMapper json) {
        return new NotLoggedInEntryPoint(json);
    }

    @Bean
    public LogInUseCase logInUseCase(PasswordHasher hasher, FindPasswordLoginGateway logins) {
        return new LogInUseCase(hasher, logins);
    }

    @Bean
    public ChangePasswordUseCase changePasswordUseCase(PasswordHasher hasher, ChangePasswordGateway passwords) {
        return new ChangePasswordUseCase(hasher, passwords);
    }

    @Bean
    public LoginsGateway loginsGateway(SessionRepository<? extends Session> sessions) {
        return new SpringSessionLoginsAdapter<>(sessions);
    }

    @Bean
    public CheckLoginUseCase checkLoginUseCase(LoginsGateway logins, Clock clock) {
        return new CheckLoginUseCase(logins, clock);
    }

    /** Used only while the shortcut of a development backend is on. */
    @Bean
    public PrepareDevelopmentHostUseCase prepareDevelopmentHostUseCase(DevelopmentAccountGateway accounts) {
        return new PrepareDevelopmentHostUseCase(accounts);
    }

    @Bean
    public DevelopmentAccountGateway developmentAccountGateway(AccountJpaRepository accounts) {
        return new JpaDevelopmentAccountAdapter(accounts);
    }
}
