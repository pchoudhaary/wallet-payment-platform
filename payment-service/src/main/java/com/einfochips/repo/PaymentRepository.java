package com.einfochips.repo;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import com.einfochips.entity.Payment;
import com.einfochips.enums.PaymentStatus;

import jakarta.persistence.LockModeType;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

	/** Finds the payment already created for this idempotency key. */
	Optional<Payment> findByIdempotencyKey(String idempotencyKey);

	/** Locks the payment row while the Saga transaction updates its status. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	Optional<Payment> findOneById(Long id);
	
	/** Counts payments currently in the given status. */
	long countByStatus(PaymentStatus status);

}
