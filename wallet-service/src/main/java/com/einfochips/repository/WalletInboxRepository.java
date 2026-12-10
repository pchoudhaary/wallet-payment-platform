package com.einfochips.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.einfochips.entity.WalletInboxEntity;

public interface WalletInboxRepository extends JpaRepository<WalletInboxEntity, Long> {

	// Finds a previously handled Kafka event.
	Optional<WalletInboxEntity> findByEventId(String eventId);

}
