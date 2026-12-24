package io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.entity.PasswordCredentialEntity;

/** Spring Data repository of the password hashes, by account ID. */
public interface PasswordCredentialJpaRepository extends JpaRepository<PasswordCredentialEntity, Long> {
}
