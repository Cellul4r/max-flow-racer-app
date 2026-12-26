package io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.repository;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import io.github.cellul4r.max_flow_racer.account.domain.LinkPurpose;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.entity.EmailLinkEntity;

/** Spring Data repository of the links in emails. */
public interface EmailLinkJpaRepository extends JpaRepository<EmailLinkEntity, Long> {

    /** The account whose link this is, or empty when it doesn't work for this purpose now. */
    @Query("""
            SELECT link.userId FROM EmailLinkEntity link
            WHERE link.tokenDigest = :digest AND link.purpose = :purpose AND NOT link.ended AND link.expiresAt > :now
            """)
    Optional<Long> findAccountOfWorkingLink(String digest, LinkPurpose purpose, Instant now);

    int countByUserIdAndPurposeAndCreatedAtAfter(long userId, LinkPurpose purpose, Instant time);

    @Modifying
    @Query("DELETE FROM EmailLinkEntity link WHERE link.userId = :userId AND link.purpose = :purpose "
            + "AND link.createdAt <= :time")
    void deleteMadeUntil(long userId, LinkPurpose purpose, Instant time);

    @Modifying
    @Query("UPDATE EmailLinkEntity link SET link.ended = TRUE "
            + "WHERE link.userId = :userId AND link.purpose = :purpose AND NOT link.ended")
    void endOpenLink(long userId, LinkPurpose purpose);

    /** Of every purpose. */
    @Modifying
    @Query("UPDATE EmailLinkEntity link SET link.ended = TRUE WHERE link.userId = :userId AND NOT link.ended")
    void endOpenLinks(long userId);
}
