package io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Which person at Google opens an account. An account that only uses a password has no such row. */
@Entity
@Table(name = "google_logins")
public class GoogleLoginEntity {
    /** The account's ID, so an account has at most one Google login. */
    @Id
    private long userId;
    @Column(nullable = false)
    private String googleId;

    protected GoogleLoginEntity() {
    }

    public GoogleLoginEntity(long userId, String googleId) {
        this.userId = userId;
        this.googleId = googleId;
    }

    public long getUserId() {
        return userId;
    }
}
