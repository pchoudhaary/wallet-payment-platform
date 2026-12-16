package com.einfochips.repo;

import java.time.LocalDateTime;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import com.einfochips.entity.PaymentSagaStep;
import com.einfochips.enums.PaymentStepName;
import com.einfochips.enums.PaymentStepState;

import jakarta.persistence.LockModeType;

public interface PaymentSagaStepRepository extends JpaRepository<PaymentSagaStep, Long> {

	/** Finds one due step. The claim transaction rechecks it after locking. */
	Optional<PaymentSagaStep> findFirstByStepNameAndStateAndNextAttemptAtLessThanEqualOrderByNextAttemptAtAscIdAsc(
			PaymentStepName stepName, PaymentStepState state, LocalDateTime now);

	/** Locks one step while a transaction claims it or records its result. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	Optional<PaymentSagaStep> findOneById(Long id);

	/** Locks the exact credit or compensation step reported by Wallet. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	Optional<PaymentSagaStep> findByPaymentIdAndOperationId(Long paymentId, String operationId);
}
