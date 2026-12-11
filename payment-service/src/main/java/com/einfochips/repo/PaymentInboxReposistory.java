package com.einfochips.repo;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.einfochips.entity.PaymentInbox;

public interface PaymentInboxReposistory extends JpaRepository<PaymentInbox, Long> {

	/** Finds the record of a Kafka event handled by eventid. */
	Optional<PaymentInbox> findByEventId(String eventId);

}
