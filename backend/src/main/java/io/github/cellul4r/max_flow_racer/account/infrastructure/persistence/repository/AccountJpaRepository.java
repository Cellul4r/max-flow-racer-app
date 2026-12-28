package io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.repository;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.entity.AccountEntity;
import jakarta.persistence.LockModeType;

/** Spring Data repository of the accounts. */
public interface AccountJpaRepository extends JpaRepository<AccountEntity, Long> {

    Optional<AccountEntity> findByEmail(String email);

    /** Finds the account and makes others who want to lock or change it wait until this transaction ends. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT account FROM AccountEntity account WHERE account.id = :id")
    Optional<AccountEntity> lockById(long id);

    /** The same by email. Someone may change the email while this waits, and then it finds nothing. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT account FROM AccountEntity account WHERE account.email = :email")
    Optional<AccountEntity> lockByEmail(String email);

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
     * Saves account 1 with a confirmed email in development when {@code DEV_HOST_EMAIL}
     * and {@code DEV_HOST_PASSWORD} are set and no account 1 exists yet.
     */
    @Modifying
    @Query(nativeQuery = true, value = """
            INSERT INTO app_users (id, email, created_at, email_confirmed_at) OVERRIDING SYSTEM VALUE
            VALUES (:id, :email, :now, :now) ON CONFLICT DO NOTHING
            """)
    void insertConfirmedAccount(long id, String email, Instant now);

    /** The next registration gets an ID above this one. The counter never goes back. */
    @Query(nativeQuery = true, value = """
            SELECT setval(pg_get_serial_sequence('app_users', 'id'), :id)
            FROM app_users_id_seq WHERE last_value <= :id
            """)
    Optional<Long> continueAfter(long id);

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
