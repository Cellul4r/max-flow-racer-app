package io.github.cellul4r.max_flow_racer.account.framework.config;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;

import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.session.Session;
import org.springframework.session.SessionRepository;
import org.springframework.session.web.http.SessionRepositoryFilter;
import org.springframework.transaction.PlatformTransactionManager;

import io.github.cellul4r.max_flow_racer.account.application.ChangePasswordUseCase;
import io.github.cellul4r.max_flow_racer.account.application.CheckLoginUseCase;
import io.github.cellul4r.max_flow_racer.account.application.ChooseNewPasswordUseCase;
import io.github.cellul4r.max_flow_racer.account.application.ConfirmEmailUseCase;
import io.github.cellul4r.max_flow_racer.account.application.CorrectEmailUseCase;
import io.github.cellul4r.max_flow_racer.account.application.EmailLinks;
import io.github.cellul4r.max_flow_racer.account.application.GetAccountUseCase;
import io.github.cellul4r.max_flow_racer.account.application.LogInUseCase;
import io.github.cellul4r.max_flow_racer.account.application.LogInWithGoogleUseCase;
import io.github.cellul4r.max_flow_racer.account.application.PrepareDevelopmentHostUseCase;
import io.github.cellul4r.max_flow_racer.account.application.RegisterAccountUseCase;
import io.github.cellul4r.max_flow_racer.account.application.RequestNewPasswordUseCase;
import io.github.cellul4r.max_flow_racer.account.application.SendConfirmationUseCase;
import io.github.cellul4r.max_flow_racer.account.application.gateway.AccountEmailsGateway;
import io.github.cellul4r.max_flow_racer.account.application.gateway.AccountRepository;
import io.github.cellul4r.max_flow_racer.account.application.gateway.BackgroundWork;
import io.github.cellul4r.max_flow_racer.account.application.gateway.ChangePasswordGateway;
import io.github.cellul4r.max_flow_racer.account.application.gateway.ChooseNewPasswordGateway;
import io.github.cellul4r.max_flow_racer.account.application.gateway.ConfirmEmailGateway;
import io.github.cellul4r.max_flow_racer.account.application.gateway.CorrectEmailGateway;
import io.github.cellul4r.max_flow_racer.account.application.gateway.CreateAccountGateway;
import io.github.cellul4r.max_flow_racer.account.application.gateway.CreateEmailLinkGateway;
import io.github.cellul4r.max_flow_racer.account.application.gateway.DevelopmentAccountGateway;
import io.github.cellul4r.max_flow_racer.account.application.gateway.EmailLinkRepository;
import io.github.cellul4r.max_flow_racer.account.application.gateway.FindAccountByEmailGateway;
import io.github.cellul4r.max_flow_racer.account.application.gateway.FindAccountDetailsGateway;
import io.github.cellul4r.max_flow_racer.account.application.gateway.FindAccountGateway;
import io.github.cellul4r.max_flow_racer.account.application.gateway.FindPasswordLoginGateway;
import io.github.cellul4r.max_flow_racer.account.application.gateway.GoogleLoginGateway;
import io.github.cellul4r.max_flow_racer.account.application.gateway.LoginsGateway;
import io.github.cellul4r.max_flow_racer.account.application.gateway.PasswordHasher;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.JpaAccountPersistenceAdapter;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.JpaDevelopmentAccountAdapter;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.JpaEmailLinkAdapter;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.JpaGoogleLoginAdapter;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.SpringSessionLoginsAdapter;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.repository.AccountJpaRepository;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.repository.EmailLinkJpaRepository;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.repository.GoogleLoginJpaRepository;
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
            PasswordCredentialJpaRepository passwords, EmailLinkJpaRepository links) {
        return new JpaAccountPersistenceAdapter(accounts, passwords, links);
    }

    @Bean
    public PasswordHasher passwordHasher() {
        return new LimitedPasswordHasher(new Argon2PasswordHasher(), HASHES_AT_ONCE, LONGEST_WAIT);
    }

    @Bean
    public EmailLinkRepository emailLinkRepository(AccountJpaRepository accounts,
            PasswordCredentialJpaRepository passwords, EmailLinkJpaRepository links,
            PlatformTransactionManager transactions) {
        return new JpaEmailLinkAdapter(accounts, passwords, links, transactions);
    }

    @Bean
    public EmailLinks emailLinks(CreateEmailLinkGateway links, Clock clock) {
        return new EmailLinks(links, new SecureRandom(), clock);
    }

    @Bean
    public RegisterAccountUseCase registerAccountUseCase(PasswordHasher hasher, CreateAccountGateway accounts,
            Clock clock, EmailLinks links, BackgroundWork background, AccountEmailsGateway emails) {
        return new RegisterAccountUseCase(hasher, accounts, clock, links, background, emails);
    }

    @Bean
    public RequestNewPasswordUseCase requestNewPasswordUseCase(FindAccountByEmailGateway accounts, EmailLinks links,
            BackgroundWork background, AccountEmailsGateway emails) {
        return new RequestNewPasswordUseCase(accounts, links, background, emails);
    }

    @Bean
    public ChooseNewPasswordUseCase chooseNewPasswordUseCase(PasswordHasher hasher, ChooseNewPasswordGateway links,
            Clock clock, BackgroundWork background, AccountEmailsGateway emails) {
        return new ChooseNewPasswordUseCase(hasher, links, clock, background, emails);
    }

    @Bean
    public ConfirmEmailUseCase confirmEmailUseCase(ConfirmEmailGateway links, Clock clock) {
        return new ConfirmEmailUseCase(links, clock);
    }

    @Bean
    public SendConfirmationUseCase sendConfirmationUseCase(FindAccountGateway accounts, EmailLinks links,
            BackgroundWork background, AccountEmailsGateway emails) {
        return new SendConfirmationUseCase(accounts, links, background, emails);
    }

    @Bean
    public CorrectEmailUseCase correctEmailUseCase(PasswordHasher hasher, CorrectEmailGateway accounts, Clock clock,
            BackgroundWork background, AccountEmailsGateway emails) {
        return new CorrectEmailUseCase(hasher, accounts, new SecureRandom(), clock, background, emails);
    }

    @Bean
    public GetAccountUseCase getAccountUseCase(FindAccountDetailsGateway accounts) {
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
    public GoogleLoginGateway googleLoginGateway(AccountJpaRepository accounts, GoogleLoginJpaRepository googleLogins,
            PasswordCredentialJpaRepository passwords, EmailLinkJpaRepository links) {
        return new JpaGoogleLoginAdapter(accounts, googleLogins, passwords, links);
    }

    @Bean
    public LogInWithGoogleUseCase logInWithGoogleUseCase(GoogleLoginGateway logins, Clock clock,
            BackgroundWork background, AccountEmailsGateway emails) {
        return new LogInWithGoogleUseCase(logins, clock, background, emails);
    }

    @Bean
    public ChangePasswordUseCase changePasswordUseCase(PasswordHasher hasher, ChangePasswordGateway passwords,
            BackgroundWork background, AccountEmailsGateway emails) {
        return new ChangePasswordUseCase(hasher, passwords, background, emails);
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
