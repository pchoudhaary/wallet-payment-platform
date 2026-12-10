package com.einfochips.repository;

import java.time.LocalDateTime;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

import com.einfochips.entity.WalletOutboxEntity;

public interface WalletOutboxRepository extends JpaRepository<WalletOutboxEntity, Long> {

	// Finds one pending result whose retry time has arrived.
	@Transactional(readOnly = true)
	Optional<WalletOutboxEntity> findFirstByStatusAndNextAttemptAtLessThanEqualOrderByNextAttemptAtAscIdAsc(
			String status, LocalDateTime now);

}
