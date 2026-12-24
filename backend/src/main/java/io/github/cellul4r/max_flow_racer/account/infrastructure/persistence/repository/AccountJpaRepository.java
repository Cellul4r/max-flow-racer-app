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
}
