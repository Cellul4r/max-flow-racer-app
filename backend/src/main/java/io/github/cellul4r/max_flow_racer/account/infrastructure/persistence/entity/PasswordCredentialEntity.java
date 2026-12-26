package io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** An account's password hash. An account that only uses Google has no such row. */
@Entity
@Table(name = "password_credentials")
public class PasswordCredentialEntity {
    /** The account's ID, so an account has at most one password. */
    @Id
    private long userId;
    @Column(nullable = false)
    private String passwordHash;

    protected PasswordCredentialEntity() {
    }

    public PasswordCredentialEntity(long userId, String passwordHash) {
        this.userId = userId;
        this.passwordHash = passwordHash;
    }

    public String getPasswordHash() {
        return passwordHash;
    }
}
