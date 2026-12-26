package io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.entity.GoogleLoginEntity;

/** Spring Data repository of the Google logins, by account ID. */
public interface GoogleLoginJpaRepository extends JpaRepository<GoogleLoginEntity, Long> {

    Optional<GoogleLoginEntity> findByGoogleId(String googleId);
}
