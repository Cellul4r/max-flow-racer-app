package io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.repository;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.entity.AccountEntity;

/** Spring Data repository of the accounts. */
public interface AccountJpaRepository extends JpaRepository<AccountEntity, Long> {

    Optional<AccountEntity> findByEmail(String email);

    /**
     * Inserts an account; returns 1, or 0 when the email already has one. If
     * another registration of the same email is still being saved, this waits
     * for it to finish, so of two at the same moment only one gets 1.
     */
    @Modifying
    @Query(nativeQuery = true, value = """
            INSERT INTO app_users (email, created_at) VALUES (:email, :createdAt)
            ON CONFLICT (email) DO NOTHING
            """)
    int insertIfEmailFree(String email, Instant createdAt);

    /**
     * Ends every login of an account by deleting Spring Session's rows, which
     * are saved under the account's ID (V9). Spring Session's own delete always
     * runs in a transaction of its own, so it can't be undone together with the
     * caller's work.
     */
    @Modifying
    @Query(nativeQuery = true, value = "DELETE FROM spring_session WHERE principal_name = :accountId")
    void endLogins(String accountId);
}
