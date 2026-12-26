package io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.entity.PasswordCredentialEntity;

/** Spring Data repository of the password hashes, by account ID. */
public interface PasswordCredentialJpaRepository extends JpaRepository<PasswordCredentialEntity, Long> {

    /**
     * Replaces the hash; returns 1, or 0 when the saved one is no longer the
     * current one. Of two changes at the same moment, the second waits for the
     * first to finish and then gets 0.
     */
    @Modifying
    @Query("""
            UPDATE PasswordCredentialEntity password SET password.passwordHash = :next
            WHERE password.userId = :userId AND password.passwordHash = :current
            """)
    int replaceHash(long userId, String current, String next);

    /** Saves the hash whatever the current one is; returns 0 when the account has no password. */
    @Modifying
    @Query("UPDATE PasswordCredentialEntity password SET password.passwordHash = :next WHERE password.userId = :userId")
    int setHash(long userId, String next);
}
