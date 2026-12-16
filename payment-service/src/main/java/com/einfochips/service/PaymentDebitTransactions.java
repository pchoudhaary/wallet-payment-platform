package com.einfochips.service;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.einfochips.audit.AuditLog;
import com.einfochips.dto.CreditCommand;
import com.einfochips.dto.DebitRequest;
import com.einfochips.dto.DebitWork;
import com.einfochips.dto.Outcome;
import com.einfochips.entity.Payment;
import com.einfochips.entity.PaymentOutbox;
import com.einfochips.entity.PaymentSagaStep;
import com.einfochips.enums.PaymentStatus;
import com.einfochips.enums.PaymentStepName;
import com.einfochips.enums.PaymentStepState;
import com.einfochips.repo.PaymentOutboxRepository;
import com.einfochips.repo.PaymentRepository;
import com.einfochips.repo.PaymentSagaStepRepository;
import tools.jackson.databind.ObjectMapper;

@Service
public class PaymentDebitTransactions {

	private final PaymentRepository payments;
	private final PaymentSagaStepRepository steps;
	private final PaymentOutboxRepository outbox;
	private final ObjectMapper json;
	private final String creditTopic;

	public PaymentDebitTransactions(PaymentRepository payments, PaymentSagaStepRepository steps,
			PaymentOutboxRepository outbox, ObjectMapper json,
			@Value("${payment.kafka.topics.credit-requested}") String creditTopic) {
		this.payments = payments;
		this.steps = steps;
		this.outbox = outbox;
		this.json = json;
		this.creditTopic = creditTopic;
	}

	/** Locks the payment and claims the debit if it is still due. */
	@Transactional(isolation = Isolation.READ_COMMITTED)
	public Optional<DebitWork> claim(Long paymentId, Long stepId) {
		Payment payment = payments.findOneById(paymentId).orElseThrow();
		PaymentSagaStep step = steps.findOneById(stepId).orElseThrow();
		LocalDateTime now = LocalDateTime.now();

		if (!paymentId.equals(step.getPaymentId()) || step.getStepName() != PaymentStepName.DEBIT
				|| step.getState() != PaymentStepState.PENDING || step.getNextAttemptAt() == null
				|| step.getNextAttemptAt().isAfter(now)
				|| (step.getLeaseUntil() != null && step.getLeaseUntil().isAfter(now))) {
			return Optional.empty();
		}

		String owner = UUID.randomUUID().toString();
		step.claim(owner, now.plusSeconds(30), now);

		if (payment.getStatus() == PaymentStatus.INITIATED) {
			payment.updateStatus(PaymentStatus.DEBIT_PENDING, null, now);
		}

		DebitRequest request = new DebitRequest(step.getOperationId(), payment.getAmount().toPlainString(),
				payment.getCurrency(),payment.getRequestHash());

		String correlationId = payment.getCorrelationId() == null ? "payment-" + paymentId : payment.getCorrelationId();

		return Optional.of(new DebitWork(paymentId, stepId, payment.getSourceWalletId(), request, correlationId, owner,
				step.getAttempts()));
	}

	/** Records the outcome while the caller still owns the debit step. */
	@Transactional(isolation = Isolation.READ_COMMITTED)
	@AuditLog("PAYMENT_DEBIT_RESULT")
	public void complete(DebitWork work, Optional<Outcome> result) {
		Payment payment = payments.findOneById(work.paymentId()).orElseThrow();
		PaymentSagaStep debit = steps.findOneById(work.stepId()).orElseThrow();
		LocalDateTime now = LocalDateTime.now();

		// If this worker no longer owns the step, let the current worker finish it.
		if (debit.getState() != PaymentStepState.PENDING || !work.leaseOwner().equals(debit.getLeaseOwner())
				|| debit.getLeaseUntil() == null || !debit.getLeaseUntil().isAfter(now)) {
			return;
		}

		// If Wallet gave no result, keep the debit pending.
		if (result.isEmpty()) {
			scheduleRetry(payment, debit, now);
			return;
		}

		Outcome outcome = result.get();
		switch (outcome.state()) {
		case SUCCEEDED -> queueCredit(payment, debit, work.correlationId(), now);
		case REJECTED -> recordRejection(payment, debit, outcome.reason(), now);
		case NOT_FOUND -> scheduleRetry(payment, debit, now);
		}
	}

	/** Saves debit confirmation and the destination credit command together. */
	private void queueCredit(Payment payment, PaymentSagaStep debit, String correlationId, LocalDateTime now) {
		debit.finish(PaymentStepState.SUCCEEDED, now);
		payment.updateStatus(PaymentStatus.CREDIT_PENDING, null, now);

		PaymentSagaStep credit = steps
				.save(new PaymentSagaStep(payment.getId(), PaymentStepName.CREDIT, now.plusSeconds(60), now));

		String eventId = UUID.randomUUID().toString();
		CreditCommand command = new CreditCommand(eventId, 1, payment.getId(), credit.getOperationId(),
				payment.getSourceWalletId(), payment.getDestinationWalletId(), payment.getAmount().toPlainString(),
				payment.getCurrency(), Instant.now().toString(), correlationId,payment.getRequestHash());

		// Save the credit command and debit result together so the credit can still run after a restart.
		outbox.save(new PaymentOutbox(eventId, payment.getId(), creditTopic,
				payment.getDestinationWalletId().toString(), json.writeValueAsString(command), now));
	}

	/** Saves a definitive Wallet rejection in the payment and debit rows. */
	private void recordRejection(Payment payment, PaymentSagaStep debit, String reason, LocalDateTime now) {
		String failureCode = reason == null || reason.isBlank() || reason.length() > 60 ? "DEBIT_REJECTED" : reason;

		debit.finish(PaymentStepState.REJECTED, now);
		payment.updateStatus(PaymentStatus.FAILED, failureCode, now);
	}

	/**
	 * Keeps the debit pending and caps the delay between attempts at 60 seconds.
	 */
	private void scheduleRetry(Payment payment, PaymentSagaStep debit, LocalDateTime now) {
		long delaySeconds = Math.min(60L, 1L << Math.min(debit.getAttempts(), 6));

		debit.retryAt(now.plusSeconds(delaySeconds), now);
		payment.updateStatus(PaymentStatus.DEBIT_RECONCILING, null, now);
	}

}
