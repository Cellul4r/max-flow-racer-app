package io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.entity;

import java.time.Instant;

import io.github.cellul4r.max_flow_racer.account.domain.LinkPurpose;
import io.github.cellul4r.max_flow_racer.account.domain.NewEmailLink;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A link that was sent by email. Only {@code ended} changes, and only in {@code EmailLinkJpaRepository}. */
@Entity
@Table(name = "email_links")
public class EmailLinkEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long id;
    @Column(nullable = false, updatable = false)
    private long userId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private LinkPurpose purpose;
    @Column(nullable = false, updatable = false)
    private String tokenDigest;
    @Column(nullable = false, updatable = false)
    private Instant createdAt;
    @Column(nullable = false, updatable = false)
    private Instant expiresAt;
    /** Used up, replaced by a newer one, or worthless after a change. */
    @Column(nullable = false)
    private boolean ended;

    protected EmailLinkEntity() {
    }

    public EmailLinkEntity(NewEmailLink link) {
        this.userId = link.accountId();
        this.purpose = link.purpose();
        this.tokenDigest = link.digest().value();
        this.createdAt = link.createdAt();
        this.expiresAt = link.expiresAt();
    }
}
