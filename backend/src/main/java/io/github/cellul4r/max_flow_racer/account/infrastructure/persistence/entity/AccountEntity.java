package io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * An account. Its password hash is a row of its own, {@link PasswordCredentialEntity}.
 * There is no public constructor: only {@code AccountJpaRepository.insertIfEmailFree}
 * adds accounts, so the email is always checked.
 */
@Entity
@Table(name = "app_users")
public class AccountEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long id;
    @Column(nullable = false)
    private String email;
    @Column(nullable = false, updatable = false)
    private Instant createdAt;
    /** Null until its owner opened a link that was sent to the email. */
    private Instant emailConfirmedAt;

    protected AccountEntity() {
    }

    public long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public boolean isEmailConfirmed() {
        return emailConfirmedAt != null;
    }

    /** The first time counts. */
    public void confirmEmail(Instant now) {
        if (emailConfirmedAt == null) {
            emailConfirmedAt = now;
        }
    }

    public void correctEmail(String corrected) {
        email = corrected;
    }
}
