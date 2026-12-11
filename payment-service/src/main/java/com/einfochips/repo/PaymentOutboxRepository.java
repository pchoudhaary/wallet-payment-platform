package com.einfochips.repo;

import java.time.LocalDateTime;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import com.einfochips.entity.PaymentOutbox;
import com.einfochips.enums.PaymentOutboxStatus;

import jakarta.persistence.LockModeType;

public interface PaymentOutboxRepository extends JpaRepository<PaymentOutbox, String> {

	/** Finds the next pending event whose retry time has arrived. */
	Optional<PaymentOutbox> findFirstByStatusAndNextAttemptAtLessThanEqualOrderByNextAttemptAtAscEventIdAsc(
			PaymentOutboxStatus status, LocalDateTime now);

	/** Locks an event while a transaction claims it or records the send result. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	Optional<PaymentOutbox> findOneByEventId(String eventId);
	
	/** Counts events still waiting for Kafka acknowledgment. */
	long countByStatus(PaymentOutboxStatus status);

	/** Finds the oldest event that is still pending. */
	Optional<PaymentOutbox> findFirstByStatusOrderByCreatedAtAscEventIdAsc(
	        PaymentOutboxStatus status);

}
